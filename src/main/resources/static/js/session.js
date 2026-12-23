/* Refresh CSRF before a deliberate write; never replay a mutation automatically.
   Only a request refused for its key, before any change, is sent once more with a new one. */
(() => {
 const original=window.fetch.bind(window);
 addEventListener('beforeunload',e=>{if(window.NcleanDrafts?.hasDirty()){e.preventDefault();e.returnValue='';}});
 const hold=(form,button)=>{form.dataset.saving='true';form.setAttribute('aria-busy','true');if(button)button.disabled=true;};
 const release=(form,button)=>{delete form.dataset.saving;delete form.dataset.motionNativePending;form.removeAttribute('aria-busy');if(button)button.disabled=false;};
 const errorPlace=form=>{
  let notice=form.querySelector('.session-form-error,.form-error');
  if(!notice){notice=document.createElement('p');notice.className='session-form-error form-error';form.prepend(notice);}
  notice.classList.add('session-form-error');notice.setAttribute('role','alert');return notice;
 };
 const explain=(form,message)=>{
  const notice=errorPlace(form);notice.textContent=message;
  for(let p=notice.parentElement;p&&p!==form;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;
  notice.scrollIntoView({block:'nearest'});
 };
 // The browser itself sends these forms and shows an error page when the key is old, so the key is renewed first.
 async function freshLogin(form){
  try{
   const page=await original(Nclean.url('/login'),{cache:'no-store'});
   if(page.redirected&&Nclean.path(page.url)!=='/login'){location.assign(page.url);return false;}
   const key=new DOMParser().parseFromString(await page.text(),'text/html').querySelector('input[name="_csrf"]')?.value;
   const field=form.querySelector('input[name="_csrf"]');if(key&&field)field.value=key;
  }catch{/* Without a connection the browser shows its own page. */}
  return true;
 }
 async function freshKey(form,path){
  const checked=await fetch(Nclean.url('/session'),{method:'POST',body:new FormData()});
  if(checked.ok)return true;
  if(path==='/logout'&&checked.status===401){location.assign(Nclean.url('/login'));return false;}
  explain(form,(await checked.json().catch(()=>null))?.message||'Nie udało się sprawdzić zalogowania. Ponów zapis.');return false;
 }
 async function sendByBrowser(form,button,path){
  hold(form,button);let ready=false;
  try{ready=await(path==='/login'?freshLogin(form):freshKey(form,path));}finally{release(form,button);}
  if(!ready)return;
  window.NcleanDrafts?.saved(form);form.dataset.ready='true';form.requestSubmit(button);
 }
 // One native-form transport; feature-owned async forms preventDefault before this handler.
 addEventListener('submit',async event=>{
  const form=event.target;if(event.defaultPrevented)return;const target=Nclean.formTarget(form);
  if(target.method!=='POST')return;
  const path=Nclean.path(target.url);
  // A contact action uses a single browser redirect.
  // Fetch followed by a second navigation would consume the one-time status message.
  if(form.hasAttribute('data-contact-action')||form.hasAttribute('data-native-post')||['/login','/logout'].includes(path)){
   if(form.dataset.ready){delete form.dataset.ready;return;}
   event.preventDefault();if(!form.dataset.saving)sendByBrowser(form,event.submitter,path);
   return;
  }
  event.preventDefault();if(form.dataset.saving)return;
  const body=new FormData(form);if(event.submitter?.name)body.append(event.submitter.name,event.submitter.value);
  errorPlace(form);
  const button=event.submitter||form.querySelector('button[type=submit],button:not([type])');hold(form,button);
  try{
   const quote=form.hasAttribute('data-quote')||form.hasAttribute('data-located');
   const response=await fetch(target.url,quote
     ? {method:'POST',body:new URLSearchParams(body),headers:{'X-Nclean-Quote':'1'}}
     : {method:'POST',body});
   if(!response.ok){const json=response.headers.get('content-type')?.includes('application/json');let message;
    if(json){const result=await response.json();message=result?.message||result?.error;}else{const parsed=new DOMParser().parseFromString(await response.text(),'text/html');message=parsed.querySelector('[role=alert]')?.textContent;}
    throw Error(message||'Zapis nie powiódł się. Sprawdź dane lub sesję. Wpisane pola pozostają w tej karcie.');}
   window.NcleanDrafts?.saved(form);
   const destination=quote && response.status===204
     ? new URL(response.headers.get('Location'),location.origin)
     : new URL(response.redirected?response.url:location.href);
   if(target.id==='fuel-purchase-form')destination.hash='purchases';
   if(destination.href===location.href)location.reload();else location.assign(destination.href);
  }catch(e){explain(form,e.message);}finally{release(form,button);}
 });

 window.fetch=async(input,options={})=>{
  input=Nclean.url(input);
  const method=(options.method||'GET').toUpperCase(),url=new URL(typeof input==='string'?input:input.url,location.href),body=options.body;
  if(url.origin!==location.origin||['GET','HEAD','OPTIONS'].includes(method)||!(body instanceof FormData||body instanceof URLSearchParams))return original(input,options);
  let response;
  // On a remembered device several requests after a break open several sessions; the first key may belong to another one.
  for(const last of [false,true]){
   try{
    const session=await original(Nclean.url('/session'),{cache:'no-store',headers:{Accept:'application/json'}});
    if(!session.ok||session.redirected||!session.headers.get('content-type')?.includes('application/json')){
     let banner=document.querySelector('#session-recovery');if(!banner){banner=document.createElement('aside');banner.id='session-recovery';banner.setAttribute('role','alert');banner.className='notice';const text=document.createElement('p');text.textContent='Sesja wygasła. Szkic pozostaje w tej karcie. Po zalogowaniu ponów zapis.';const link=document.createElement('a');link.href=Nclean.url('/login');link.target='_blank';link.rel='noopener';link.textContent='Zaloguj się w nowej karcie';banner.append(text,link);(document.querySelector('dialog[open]')||document.body).prepend(banner);}
     return new Response(JSON.stringify({message:'Zaloguj się w nowej karcie, a następnie ponów zapis. Szkic zachowano.',error:'Sesja wygasła.'}),{status:401,headers:{'content-type':'application/json'}});
    }
    const csrf=await session.json();if(typeof csrf.token!=='string'||csrf.parameter!=='_csrf')throw Error('Sesja wymaga odnowienia.');document.querySelectorAll('input[name="_csrf"]').forEach(n=>n.value=csrf.token);body.set(csrf.parameter,csrf.token);document.querySelector('#session-recovery')?.remove();
   }catch{return new Response(JSON.stringify({message:'Brak połączenia. Zachowano pola — ponów zapis.',error:'Brak połączenia.'}),{status:503,headers:{'content-type':'application/json'}});}
   response=await original(input,options);
   if(last||response.headers.get('X-Nclean-Csrf')!=='renew')break;
  }
  if(response.status===403||response.redirected&&Nclean.path(response.url)==='/login'){
   // A logout racing the preflight still requires a deliberate retry.
   return new Response(JSON.stringify({message:'Sesja lub CSRF zmieniły się. Zaloguj się w nowej karcie i ponów zapis. Pola zachowano.',error:'Sprawdź sesję i ponów zapis.'}),{status:403,headers:{'content-type':'application/json'}});
  }
  const replay=response.headers.get('X-Nclean-Replay');
  if(response.status===409&&replay&&/^\/(work\/\d+|notes\?entry=\d+|costs\/editor\?id=\d+|fuel\?purchase=\d+)$/.test(replay)){
   document.querySelector('#replay-recovery')?.remove();
   const notice=document.createElement('aside');notice.id='replay-recovery';notice.className='notice';notice.setAttribute('role','alert');
   const text=document.createElement('p');text.textContent='Wcześniejszy zapis już istnieje. Twoje zmienione pola pozostają w formularzu.';
   const link=document.createElement('a');link.href=Nclean.url(replay);link.target='_blank';link.rel='noopener';link.textContent='Otwórz zapisany wpis w nowej karcie';
   notice.append(text,link);(document.querySelector('dialog[open]')||document.querySelector('main')||document.body).prepend(notice);
  }else if(response.ok)document.querySelector('#replay-recovery')?.remove();
  return response;
 };
})();
