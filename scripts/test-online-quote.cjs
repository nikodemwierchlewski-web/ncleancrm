const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
const input=value=>({value,validity:{valid:true}});
function line(amount,change){
  const fields=[input(amount),input(change)];
  const output={};
  return {fields,output,dataset:{base:'100.00'},querySelectorAll:()=>fields,querySelector:()=>output};
}
async function check(){
  const rows=[line('2.50','-10.01'),line('1','10')];
  let recalc,click,clipboard;
  const total={};
  const form={querySelectorAll:()=>rows,querySelector:()=>total,addEventListener:(type,fn)=>recalc=fn};
  const text={value:'Test',select(){this.selected=true}};
  const button={parentElement:{querySelector:()=>text},nextElementSibling:{},addEventListener:(type,fn)=>click=fn};
  let pick;
  const time={value:'',focus(){this.focused=true},dispatchEvent(e){assert.equal(e.type,'change')}};
  const route={form:{elements:{time}},dataset:{routeTime:'2028-04-01T13:30'},addEventListener:(type,fn)=>pick=fn};
  const document={querySelector:()=>form,querySelectorAll:q=>q==='[data-route-time]'?[route]:q==='[data-copy-quote]'?[button]:[]};
  const navigator={clipboard:{writeText:async value=>clipboard=value}};
  vm.runInNewContext(fs.readFileSync(__dirname+'/../src/main/resources/static/js/quote.js','utf8'),{document,navigator,Event});
  assert.equal(time.value,'');
  pick();
  assert.equal(time.value,route.dataset.routeTime);
  assert.equal(time.focused,true);
  assert.equal(total.textContent,'Razem 334,98\u00a0zł');
  rows[0].fields[0].value='';
  recalc();
  assert.equal(total.textContent,'Razem 110,00\u00a0zł');
  await click();
  assert.equal(clipboard,'Test');
  delete navigator.clipboard;
  await click();
  assert.equal(text.selected,true);
  console.log('PASS quote totals, removal, clipboard and manual fallback');
}
check().catch(error=>{console.error(error);process.exitCode=1;});
