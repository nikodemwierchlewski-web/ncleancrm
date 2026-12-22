/* Results while typing. The plain GET form stays the source of truth and works without this file. */
(() => {
 'use strict';
 const form=document.querySelector('form[data-live-results]'),results=document.querySelector('#live-results');
 if(!form||!results)return;
 const input=form.querySelector('input[type=search]');let timer,active,shown=input.value.trim();
 const load=async()=>{
  const value=input.value.trim();if(value===shown)return;
  active?.abort();
  // Too short to ask the server: keep the page honest instead of showing results for another query.
  if(value&&value.length<input.minLength||!value&&input.required){shown=value;results.replaceChildren();return;}
  const request=active=new AbortController(),url=new URL(form.action);url.search=new URLSearchParams({[input.name]:value});url.hash='';
  try{
   const response=await fetch(url.href,{signal:request.signal,cache:'no-store'});
   if(!response.ok||response.redirected)throw Error('refresh');
   const page=new DOMParser().parseFromString(await response.text(),'text/html').querySelector('#live-results');
   if(!page||request!==active||input.value.trim()!==value)return;
   results.replaceChildren(...[...page.childNodes].map(node=>document.importNode(node,true)));shown=value;history.replaceState(history.state,'',url.href);
  }catch{
   if(request!==active||request.signal.aborted)return;
   // Old rows must not pass for the new query.
   const note=document.createElement('p');note.setAttribute('role','status');note.textContent='Nie udało się odświeżyć wyników. Naciśnij Szukaj.';results.replaceChildren(note);shown=null;
  }
 };
 input.addEventListener('input',()=>{clearTimeout(timer);timer=setTimeout(load,250);});
})();
