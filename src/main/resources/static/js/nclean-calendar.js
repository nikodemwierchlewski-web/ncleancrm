(() => {
  'use strict';
  function locationHint(area){
    if(!area || area.form.querySelector('[data-location-hint]'))return;
    const hint=document.createElement('details');
    hint.dataset.locationHint='';
    hint.innerHTML=`<summary>Nie znasz dzielnicy?</summary>
      <label>Wpisz osiedle, np. Jagodno<input type="text" maxlength="120" autocomplete="off"></label>
      <p role="status"></p>`;
    area.closest('div').after(hint);
    const input=hint.querySelector('input'), note=hint.querySelector('p');
    // No name on the input: only the confirmed district ID is included in the URL.
    let automatic=false;
    area.addEventListener('change',()=>{
      automatic=false;
      input.value='';
      note.textContent='';
    });
    input.addEventListener('input',()=>{
      const key=input.value.toLowerCase().normalize('NFD').replace(/ł/g,'l')
        .replace(/\p{M}/gu,'').replace(/[^a-z0-9]+/g,' ').trim();
      const matches=Array.from(area.options).filter(option=>option.dataset.names?.split('|')
        .some(name=>name && (' '+key+' ').includes(' '+name+' ')));
      if(automatic)area.value='';
      automatic=false;
      note.textContent=key?'Wybierz dzielnicę ręcznie lub doprecyzuj nazwę osiedla.':'';
      if(matches.length===1){
        const option=matches[0];
        if(!area.value){
          area.value=option.value;
          automatic=true;
        }
        note.textContent=area.value===option.value?'Sprawdź wybraną dzielnicę · '+option.text:
          'Osiedle sugeruje obszar '+option.text+'. Sprawdź swój wybór powyżej.';
      }
    });
  }
  locationHint(document.querySelector('body.public-form form[method=get] select[name=area]'));
  const hero=document.querySelector('main #Home');
  if(location.pathname!=='/' || !hero || document.getElementById('nc-termin'))return;
  const phone=hero.querySelector('a[href^="tel:"]');
  const booking='/crm/rezerwacja';
  const css=document.createElement('link');
  css.rel='stylesheet';
  css.href='/crm/css/nclean-calendar.css?v=2'; // Starsze wydania kazały przeglądarce trzymać ten plik przez rok.
  document.head.append(css);
  const section=document.createElement('section');
  section.id='nc-termin';
  section.setAttribute('aria-labelledby','nc-heading');
  section.innerHTML=`
    <h2 id="nc-heading">Sprawdź termin we Wrocławiu</h2>
    <p>Wybierz usługę i dzielnicę. Termin potwierdzimy po sprawdzeniu zgłoszenia i zdjęcia.</p>
    <button type="button" data-load aria-expanded="false" aria-controls="nc-picker">Pokaż kalendarz</button>
    <p role="status"></p>
    <form hidden id="nc-picker">
      <div class="nc-fields">
        <label>Usługa<select name="service" required></select></label>
        <label>Ilość<input type="number" inputmode="decimal" step="0.01" min="0.01" max="9999" name="qty" value="1" required></label>
        <label>Dzielnica<select name="area" required></select></label>
      </div>
      <details data-extras>
        <summary>Dodaj kolejną usługę</summary>
        <p>Wpisz ilość tylko przy dodatkowych usługach. Sprawdzimy termin dla całego zlecenia.</p>
        <div data-items></div>
      </details>
      <button type="submit">Sprawdź dostępność</button>
    </form>
    <div hidden data-results>
      <label>Dzień<select data-day></select></label>
      <div data-times></div>
      <a data-ask>Zapytaj o inny termin</a>
    </div>
    <p><a href="#Kontakt">Poproś o wycenę przez formularz kontaktowy</a></p>`;
  // The site keeps room for both parts, so nothing below them moves.
  const slot=document.querySelector('[data-calendar-slot]');
  if(slot)slot.append(section);else hero.after(section);
  const one=selector=>section.querySelector(selector);
  const form=one('form'),load=one('[data-load]'),status=one('[role=status]');
  const day=one('[data-day]'),results=one('[data-results]'),times=one('[data-times]');
  let controller,days,selection,options;
  async function get(query=''){
    controller?.abort();
    const current=controller=new AbortController();
    const timeout=setTimeout(()=>current.abort(),10000);
    try{
      const response=await fetch(booking+'/kalendarz'+query,{signal:current.signal,cache:'no-store',redirect:'error'});
      if(response.status===400){
        const error=await response.json();
        if(controller===current)status.textContent=error.message||'Sprawdź usługę i ilość.';
        return null;
      }
      if(!response.ok)throw Error();
      const data=await response.json();
      return current===controller?data:null;
    }catch{
      if(controller===current)status.textContent='Kalendarz jest chwilowo niedostępny. Zadzwoń lub skorzystaj z formularza kontaktowego.';
      return null;
    }finally{clearTimeout(timeout);}
  }
  async function open(){
    if(!form.hidden || load.disabled)return;
    load.disabled=true;
    status.textContent='Pobieranie usług…';
    const catalog=await get();
    load.disabled=false;
    if(!catalog)return;
    if(!catalog.services?.length || !catalog.areas?.length){
      status.textContent='Zapytaj o wycenę przez formularz kontaktowy.';
      return;
    }
    for(const [key,items] of [['service',catalog.services],['area',catalog.areas]]){
      const field=form.elements[key];
      field.replaceChildren(new Option('Wybierz',''));
      for(const row of items){
        const option=new Option(row.label,String(row.id));
        if(row.names)option.dataset.names=row.names.join('|');
        field.add(option);
      }
    }
    locationHint(form.elements.area);
    const items=one('[data-items]');
    one('[data-extras]').hidden=catalog.services.length<2;
    for(const service of catalog.services){
      const label=document.createElement('label');
      label.textContent=service.label;
      const qty=document.createElement('input');
      Object.assign(qty,{type:'number',inputMode:'decimal',step:'0.01',min:'0.01',max:'9999',placeholder:'Ilość',name:'extra_'+service.id});
      label.append(qty);
      items.append(label);
    }
    const primary=form.elements.service;
    primary.addEventListener('change',()=>{
      for(const field of items.querySelectorAll('input')){
        field.disabled=field.name==='extra_'+primary.value;
        field.parentElement.hidden=field.disabled;
        if(field.disabled)field.value='';
      }
    });
    if(catalog.demo){
      const demo=document.createElement('p');
      demo.textContent='Tryb testowy. Używaj tylko fikcyjnych danych i zdjęć.';
      form.prepend(demo);
    }
    load.hidden=true;
    load.setAttribute('aria-expanded','true');
    form.hidden=false;
    status.textContent='';
    form.elements.service.focus({preventScroll:true});
  }
  if(phone){
    const cta=document.createElement('a');
    cta.className='nc-calendar-link';
    cta.href='#nc-termin';
    cta.textContent='Sprawdź termin';
    cta.addEventListener('click',open);
    const place=hero.querySelector('[data-calendar-button]');
    if(place)place.append(cta);else phone.after(cta);
  }
  load.addEventListener('click',open);
  function url(slot){
    const query=new URLSearchParams(selection);
    query.set('preferred',slot);
    return booking+'?'+query+'#terminy';
  }
  function showDay(){
    times.replaceChildren();
    for(const slot of days.get(day.value)||[]){
      const button=document.createElement(slot.free?'a':'span');
      button.textContent=slot.time.slice(11,16)+(slot.free?'':' zajęte');
      if(slot.free)button.href=url(slot.time);
      if(slot.time===options.suggested)button.textContent+=' · proponujemy';
      times.append(button);
    }
  }
  day.addEventListener('change',showDay);
  form.addEventListener('input',()=>{
    controller?.abort();
    controller=null;
    results.hidden=true;
    status.textContent='';
  });
  form.addEventListener('submit',async event=>{
    event.preventDefault();
    results.hidden=true;
    status.textContent='Sprawdzanie terminów…';
    selection=new URLSearchParams();
    for(const [key,value] of new FormData(form))if(value!=='')selection.set(key,value);
    const data=await get('?'+selection);
    if(!data || !Array.isArray(data.slots))return;
    options=data;
    days=new Map();
    for(const slot of options.slots){
      const key=slot.time.slice(0,10);
      if(!days.has(key))days.set(key,[]);
      days.get(key).push(slot);
    }
    day.replaceChildren();
    for(const [key,slots] of days){
      const label=key.split('-').reverse().join('.')+' · wolne godziny: '+slots.filter(s=>s.free).length;
      day.add(new Option(label,key));
    }
    day.parentElement.hidden=!days.size;
    if(options.suggested)day.value=options.suggested.slice(0,10);
    status.textContent=options.suggested?'Czas usługi ok. '+options.minutes+' min. Wybierz godzinę, aby przejść do zgłoszenia.':'Brak wolnych godzin. Możesz wysłać zapytanie o termin.';
    one('[data-ask]').href=url('ask');
    showDay();
    results.hidden=false;
  });
})();
