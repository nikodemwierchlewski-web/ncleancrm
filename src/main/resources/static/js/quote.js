(() => {
  const form=document.querySelector('[data-quote]');
  if(form){
    const money=cents=>(Number(cents)/100).toLocaleString('pl-PL',{minimumFractionDigits:2,maximumFractionDigits:2})+' zł';
    function update(){
      let total=0n;
      for(const row of form.querySelectorAll('.quote-line')){
        const [qty,change]=row.querySelectorAll('input');
        const cents=n=>BigInt(Math.round(Number(n)*100));
        const active=qty.value && qty.validity.valid && change.validity.valid;
        const price=active?cents(row.dataset.base)+cents(change.value):0n;
        const amount=active?(price*cents(qty.value)+50n)/100n:0n;
        row.querySelector('output').textContent=active?money(price)+' × '+Number(qty.value).toLocaleString('pl-PL')+' = '+money(amount):'';
        total+=amount;
      }
      form.querySelector('.quote-summary output').textContent='Razem '+money(total);
    }
    form.addEventListener('input',update);
    update();
  }
  for(const button of document.querySelectorAll('[data-copy-quote]')){
    button.addEventListener('click',async()=>{
      const text=button.parentElement.querySelector('textarea');
      const status=button.nextElementSibling;
      try{
        await navigator.clipboard.writeText(text.value);
        status.textContent=button.dataset?.copyLabel||'Skopiowano wycenę.';
      }catch{
        text.select();
        status.textContent='Zaznaczono wiadomość. Wybierz Kopiuj.';
      }
    });
  }
})();

// Without JS the server-rendered select still contains the full three weeks.
const chooseVisitTime=new WeakMap();
for(const select of document.querySelectorAll('article[id^="request-"] select[name=time]')){
  const initial=select.value;
  const byDate=new Map();
  for(const option of Array.from(select.options).filter(o=>o.value).sort((a,b)=>a.value.localeCompare(b.value))){
    const date=option.value.slice(0,10);
    if(!byDate.has(date))byDate.set(date,[]);
    byDate.get(date).push(option);
  }
  if(!byDate.size)continue;
  const day=document.createElement('select');
  const label=document.createElement('label');
  label.append('Dzień wizyty',day);
  for(const date of byDate.keys())day.add(new Option(date.split('-').reverse().join('.'),date));
  select.closest('label').before(label);
  const show=time=>{
    if(time)day.value=time.slice(0,10);
    select.replaceChildren(new Option('Uzgodnij godzinę',''),...byDate.get(day.value));
    select.value=time;
    select.dispatchEvent(new Event('change',{bubbles:true}));
  };
  day.addEventListener('change',()=>show(''));
  chooseVisitTime.set(select,show);
  show(initial);
}

for(const button of document.querySelectorAll('[data-route-time]')){
  const select=button.form.elements.time;
  button.hidden=false;
  button.addEventListener('click',()=>{
    const choose=chooseVisitTime.get(select);
    if(choose)choose(button.dataset.routeTime);
    else {
      select.value=button.dataset.routeTime;
      select.dispatchEvent(new Event('change',{bubbles:true}));
    }
    select.focus();
  });
}

for(const button of document.querySelectorAll('[data-use-address]')){
  button.addEventListener('click',()=>{
    const address=button.form.elements.address;
    address.value=button.dataset.useAddress;
    address.dispatchEvent(new Event('input',{bubbles:true}));
    address.focus();
  });
}

for(const panel of document.querySelectorAll('[data-proposal]')){
  const select=panel.closest('article').querySelector('select[name=time]');
  if(!select)continue;
  const text=panel.querySelector('textarea');
  const update=()=>{
    text.value=select.value
      ? text.dataset.summary+'\nProponowany termin · '+select.options[select.selectedIndex].textContent+
        '. Czy odpowiadają Państwu cena i termin? Wizytę potwierdzimy osobno.'
      : text.defaultValue;
    panel.querySelector('[role=status]').textContent='';
  };
  select.addEventListener('change',update);
  update();
}

// Keep priced rows visible while narrowing the remaining catalogue.
for(const editor of document.querySelectorAll('form[data-quote]')){
  const rows=Array.from(editor.querySelectorAll('.quote-line'));
  if(rows.length<6)continue;
  const label=document.createElement('label');
  label.className='quote-search';
  const search=document.createElement('input');
  search.type='search';
  search.placeholder='Np. narożnik';
  const status=document.createElement('small');
  status.setAttribute('role','status');
  label.append('Szukaj usługi',search,status);
  rows[0].before(label);
  const normalize=s=>s.toLocaleLowerCase('pl').replaceAll('ł','l').normalize('NFD').replace(/[\u0300-\u036f]/g,'');
  search.addEventListener('keydown',e=>{if(e.key==='Enter')e.preventDefault();});
  search.addEventListener('input',()=>{
    const query=normalize(search.value.trim());
    let count=0;
    for(const row of rows){
      const match=normalize(row.querySelector('strong').textContent).includes(query);
      if(match)count++;
      row.hidden=!match && !row.querySelector('input[type=number]').value;
    }
    const rest=editor.querySelector('.quote-rest');
    if(rest)rest.hidden=!!query;
    status.textContent=query?'Dopasowania · '+count+'. Wybrane usługi pozostają widoczne.':'';
  });
}
