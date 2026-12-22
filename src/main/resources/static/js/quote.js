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
        row.querySelector('output').textContent=active?money(price)+' × '+qty.value+' = '+money(amount):'';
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

for(const button of document.querySelectorAll('[data-route-time]')){
  const select=button.form.elements.time;
  button.hidden=false;
  button.addEventListener('click',()=>{
    select.value=button.dataset.routeTime;
    select.dispatchEvent(new Event('change',{bubbles:true}));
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
