(() => {
  const queue=[];
  let busy=false,unrefreshed=null;
  const one=selector=>document.querySelector(selector);
  const photoForm=()=>one('#service-photo-form');
  const status=()=>one('#service-photo-form .photo-status');
  const stageLabel=stage=>stage==='AFTER'?'po':'przed';
  function clock(){
    const node=one('[data-visit-clock]');
    if(!node)return;
    const since=Date.now();
    const tick=()=>{
      if(!node.isConnected)return;
      const seconds=Number(node.dataset.seconds)+Math.max(0,Math.floor((Date.now()-since)/1000));
      node.textContent=[Math.floor(seconds/3600),Math.floor(seconds/60)%60,seconds%60]
        .map(n=>String(n).padStart(2,'0')).join(':');
      setTimeout(tick,1000);
    };
    tick();
  }
  clock();
  if(location.search.includes('camera=') && one('#photos')?.open && !location.hash){
    one('#photos').scrollIntoView({block:'start'});
  }
  function showQueue(){
    const before=queue.filter(entry=>entry.stage==='BEFORE').length;
    one('[data-clear-photos]').hidden=!queue.length;
    status().textContent=queue.length?'Do dodania · przed '+before+' · po '+(queue.length-before):'Wyczyszczono wybór.';
  }
  document.addEventListener('change',event=>{
    const input=event.target;
    if(!input.matches('[data-service-files]') || busy || !input.files.length)return;
    const stage=photoForm().elements.stage.value;
    for(const file of input.files){
      queue.push({file,stage,token:crypto.randomUUID()});
    }
    input.value='';
    showQueue();
  });
  function pending(){
    if(!busy && !queue.length)return false;
    one('#photos').open=true;
    status().textContent=busy?'Poczekaj na zapis zdjęć.':'Dodaj wybrane zdjęcia lub wyczyść wybór.';
    status().scrollIntoView({block:'center'});
    return true;
  }
  document.addEventListener('click',async event=>{
    if(event.target.closest('[data-clear-photos]') && !busy){
      queue.length=0;
      showQueue();
      if(unrefreshed!==null){
        busy=true;
        try{await refresh(unrefreshed);}
        catch(error){status().textContent=error.message;}
        finally{busy=false;}
      }
      return;
    }
    if(!event.target.closest('[data-open-finish]') || pending())return;
    const done=one('#complete-form [name=outcome][value=DONE]');
    if(!done)return;
    done.checked=true;
    done.dispatchEvent(new Event('change',{bubbles:true}));
    one('#complete-form').scrollIntoView({block:'start'});
    one('#complete-form [name=final_total]').focus({preventScroll:true});
  });
  // Stop navigation while files await explicit confirmation or are still uploading.
  document.addEventListener('submit',event=>{
    if(event.target.id!=='service-photo-form' && pending()){
      event.preventDefault();
      event.stopImmediatePropagation();
    }
  },true);
  window.addEventListener('beforeunload',event=>{
    if(queue.length || busy){event.preventDefault();event.returnValue='';}
  });
  async function refresh(version,lastStage){
    const response=await fetch(location.pathname+location.search);
    if(!response.ok)throw Error('Zapisano. Zachowaj wpisane dane i odśwież widok.');
    const parsed=new DOMParser().parseFromString(await response.text(),'text/html');
    const fresh=parsed.querySelector('#service-photo-form');
    if(Number(fresh?.elements.version.value)!==version)
      throw Error('Zapisano, ale zlecenie zmieniło się w innym oknie. Zachowaj dane i odśwież.');
    const complete=one('#complete-form'),next=parsed.querySelector('#complete-form');
    if(complete && next){
      complete.elements.version.value=next.elements.version.value;
      const minutes=complete.elements.minutes;
      if(minutes.value===(complete.dataset.serverMinutes||'')){
        minutes.value=next.elements.minutes.value;
        complete.dataset.serverMinutes=minutes.value;
      }
      complete.dataset.timeSource=next.dataset.timeSource;
      for(const selector of ['#work-time-source','[data-photo-summary]']){
        const current=complete.querySelector(selector),updated=next.querySelector(selector);
        if(current && updated)current.textContent=updated.textContent;
      }
      const reasons=complete.querySelector('.photo-exceptions');
      if(reasons && ![...reasons.querySelectorAll('input')].some(n=>n.value!==n.defaultValue)){
        reasons.open=next.querySelector('.photo-exceptions').open;
      }
    }
    for(const form of document.forms){
      const path=Nclean.path(Nclean.formTarget(form).url);
      if(path.startsWith('/orders/') || path.endsWith('/timer') || path.endsWith('/address')){
        const field=form.querySelector('[name=version]');
        if(field)field.value=String(version);
      }
    }
    const timer=one('.timer-disclosure'),freshTimer=parsed.querySelector('.timer-disclosure');
    if(timer && freshTimer){freshTimer.open=timer.open;timer.replaceWith(freshTimer);clock();}
    const current=one('#photos'),replacement=parsed.querySelector('#photos');
    replacement.open=current.open;
    current.replaceWith(replacement);
    const counter=one('[data-visit-photo-total]');
    if(counter)counter.textContent=parsed.querySelector('[data-visit-photo-total]').textContent;
    if(lastStage)photoForm().elements.stage.value='AFTER';
    unrefreshed=null;
    status().textContent=lastStage==='BEFORE'?'Zapisano zdjęcia. Teraz wybrano etap „Po”.':'Zapisano. Pozostałe wpisane pola zachowane.';
  }
  document.addEventListener('submit',async event=>{
    const form=event.target;
    const deleting=/\/photos\/.*\/delete$/.test(form.getAttribute('action')||'');
    if(!deleting && !['service-photo-form','photo-time-form'].includes(form.id))return;
    event.preventDefault();
    if(busy)return;
    const message=form.querySelector('.photo-status')||status();
    if(form.id==='service-photo-form' && !queue.length){message.textContent='Najpierw wybierz zdjęcia.';return;}
    busy=true;
    const controls=document.querySelectorAll('#photos input[type=file],#service-photo-form [name=stage],[data-clear-photos]');
    controls.forEach(input=>input.disabled=true);
    const button=event.submitter||form.querySelector('button[type=submit],button:not([type])');
    if(button)button.disabled=true;
    let version=Number(photoForm().elements.version.value),lastStage;
    try{
      if(deleting || form.id==='photo-time-form'){
        const response=await fetch(form.getAttribute('action'),{method:'POST',body:new URLSearchParams(new FormData(form))});
        if(deleting){
          if(!response.ok)throw Error('Nie udało się usunąć zdjęcia.');
          version++;
        }else{
          const data=await response.json();
          if(!response.ok)throw Error(data.error||'Błąd zapisu godzin.');
          version=data.version;
        }
      }else while(queue.length){
        const entry=queue[0],body=new FormData();
        body.set('image',entry.file);
        body.set('stage',entry.stage);
        body.set('token',entry.token);
        body.set('version',String(version));
        body.set('_csrf',form.querySelector('[name=_csrf]').value);
        message.textContent='Przesyłanie · '+stageLabel(entry.stage)+' · '+entry.file.name;
        const response=await fetch(form.getAttribute('action'),{method:'POST',body});
        if(!response.headers.get('content-type')?.includes('application/json'))throw Error('Sprawdź połączenie lub sesję.');
        const data=await response.json();
        if(!response.ok)throw Error(data.error||'Nie udało się dodać zdjęcia.');
        version=data.version;
        form.elements.version.value=String(version);
        unrefreshed=version;
        lastStage=entry.stage;
        queue.shift();
      }
      window.NcleanDrafts?.saved(form);
      await refresh(version,lastStage);
    }catch(error){
      message.textContent=error.message+(queue.length?' Pozostało zdjęć: '+queue.length+'. Możesz ponowić zapis.':'');
    }finally{
      busy=false;
      if(button)button.disabled=false;
      controls.forEach(input=>input.disabled=false);
    }
  });
})();
