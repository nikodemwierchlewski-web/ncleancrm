// Test event handlers in isolation, without starting the CRM or a browser.
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const script=name=>fs.readFileSync(__dirname+'/../src/main/resources/static/js/'+name+'.js','utf8');
function testFuel(){
  const listeners={},ui={};
  const form={
    elements:{litres:{value:'32,5',addEventListener(){}},amount:{value:'',addEventListener(){},focus(){},dispatchEvent(){}}},
    querySelector:key=>ui[key],
    addEventListener:(key,handler)=>listeners[key]=handler
  };
  ui['[data-apply-price]']={addEventListener:(key,handler)=>listeners[key]=handler};
  ui['[data-price-per-litre]']={value:'6,49',closest:()=>({}),addEventListener(){}};
  ui['#fuel-total']={};ui['#full-unit-price']={};
  vm.runInNewContext(script('full-tank'),{Event,document:{
    querySelectorAll:()=>[],addEventListener(){},
    querySelector:key=>key.startsWith('#fuel-purchase-form')?form:ui[key]
  }});
  assert.equal(form.elements.amount.value,'');
  listeners.click();
  assert.equal(form.elements.amount.value,'210,93');
  form.elements.litres.value='0';
  listeners.input();
  assert.ok(ui['[data-apply-price]'].disabled);
  listeners.click();
  assert.equal(form.elements.amount.value,'210,93');
}
function testExpenses(){
  const handlers={},out={};
  const fields={
    category:{value:'CHEMISTRY'},amount:{value:'120',validity:{valid:true}},
    covered:{disabled:true,checked:false},quantity:{value:'3',validity:{valid:true}},
    id:{value:''},title:{value:'',dataset:{},maxLength:160},
    chemical_id:{value:'1',selectedOptions:[{textContent:'Szampon'}]},asset_id:{value:''}
  };
  const form={elements:fields,querySelector:()=>out};
  const event={target:{closest:()=>form,matches:()=>true}};
  const document={documentElement:{style:{setProperty(){}}},querySelector:()=>null,
    addEventListener:(k,fn)=>(handlers[k]??=[]).push(fn)};
  vm.runInNewContext(script('costs'),{document,window:{},innerHeight:800});
  handlers.change[0](event);
  assert.equal(fields.title.value,'Szampon');
  fields.title.value='Własny opis';
  handlers.change[0](event);
  assert.equal(fields.title.value,'Własny opis');
  handlers.input[0](event);
  assert.match(out.textContent,/· 0,00.*40,00/);
  fields.category.value='OTHER';
  handlers.input[0](event);
  assert.match(out.textContent,/-120,00/);
  fields.covered={disabled:false,checked:true};
  handlers.input[0](event);
  assert.match(out.textContent,/· 0,00/);
  fields.category.value='EQUIPMENT_PURCHASE';
  fields.covered.checked=false;
  handlers.input[0](event);
  assert.match(out.textContent,/· 0,00.*40,00/);
}
testFuel();testExpenses();
console.log('PASS fuel rounding, manual override, expense impact, unit price and title preservation');
function testCloseout(){
  const click={}, note={}, none={};
  const zero={addEventListener:(k,fn)=>click[k]=fn};
  const fields={querySelectorAll:()=>[]};
  const modes=['KEEP','KEEP','MEASURED','KEEP'].map(value=>({
    value,focus(){},dispatchEvent(){},closest:()=>({querySelector:k=>k==='.remember-standard'?null:fields})
  }));
  const selectors={
    '[data-zero-missing]':zero,'[name=outcome]:checked':{value:'DONE'},
    '[data-reason]':{querySelector:()=>({})},'[name=final_total]':{},'[type=submit]':{},
    '.review-error':{replaceChildren(){}}
  };
  const form={dataset:{},addEventListener(){},elements:{
    note:{value:'',addEventListener:(k,fn)=>note[k]=fn,focus(){}},
    no_notes:{checked:true,addEventListener:(k,fn)=>none[k]=fn}
  },querySelector:k=>selectors[k], querySelectorAll:k=>k.includes('data-unset')?modes.slice(0,3):k==='[data-chem-mode]'?modes:[]};
  const document={querySelector:()=>form,addEventListener(){}};
  vm.runInNewContext(script('closeout'),{document,Event});
  assert.equal(zero.hidden,false);
  click.click();
  assert.deepEqual(modes.map(m=>m.value),['ZERO','ZERO','MEASURED','KEEP']);
  form.elements.note.value='Uwagi klienta';
  note.input();
  assert.equal(form.elements.no_notes.checked,false);
  form.elements.no_notes.checked=true;
  none.change();
  assert.equal(form.elements.no_notes.checked,false);
  assert.equal(form.elements.note.value,'Uwagi klienta');
}
testCloseout();
console.log('PASS explicit batch zero excludes measurements and standards, preserves notes');
