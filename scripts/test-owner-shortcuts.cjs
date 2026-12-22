/* Exercise the event handlers offline without launching a CRM or browser. */
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const script=name=>fs.readFileSync(__dirname+'/../src/main/resources/static/js/'+name+'.js','utf8');
function events(){
  const handlers={};
  return {addEventListener:(name,fn)=>{handlers[name]=fn},emit:(name,event)=>handlers[name](event)};
}
function testShortcuts(){
  const query={focus(){this.focused=true},select(){}};
  const link={href:'https://demo.invalid/crm/calendar?add=true',matches:s=>s==='[data-quick-book]'};
  const trigger={...events(),setAttribute(){}};
  const close=events();
  const menu={...events(),cloneNode(){return this},showModal(){this.open=true},close(){this.open=false},
    querySelector:key=>({'#quick-query':query,'[data-quick-close]':close,'[data-quick-book]':link})[key]};
  const add={click(){this.clicked=true}};
  const selectors={'.app-header .global-search':trigger,'#quick-template':{content:{querySelector:()=>menu}},
    '.date-switch [name=date]':{value:'2027-01-03'},'.daily .add-booking':add};
  const document={...events(),body:{append(){}},querySelector:k=>selectors[k]};
  vm.runInNewContext(script('shortcuts'),{document,URL,HTMLDialogElement:{prototype:{showModal(){}}}});
  trigger.emit('click',{button:0,ctrlKey:true});
  assert.ok(!menu.open);
  document.emit('keydown',{key:'k',ctrlKey:true,preventDefault(){}});
  assert.ok(query.focused && menu.open);
  assert.equal(new URL(link.href).searchParams.get('day'),'2027-01-03');
  close.emit('click');
  assert.equal(menu.open,false);
  trigger.emit('click',{button:0,preventDefault(){}});
  menu.emit('click',{target:{closest:()=>link},preventDefault(){}});
  assert.ok(add.clicked && !menu.open);
}
function testCatalog(){
  const input={...events(),value:'naroznik'}, count={};
  const group=(title,open,service)=>({open,querySelector:()=>({textContent:title}),
    cards:[{querySelector:()=>({textContent:service})}],querySelectorAll(){return this.cards}});
  const sofa=group('Meble',false,'Narożnik'),auto=group('Wnętrza aut',true,'Fotel');
  const document={querySelector:k=>({'#catalog-search':input,'#catalog-count':count})[k],
    querySelectorAll:()=>[sofa,auto]};
  const context=vm.createContext({document,window:{}});
  vm.runInContext(script('routes'),context);
  assert.equal(context.window.Nclean.searchText('ŁÓDŹ Śląsk'), 'lodz slask');
  vm.runInContext(script('shortcuts'),context);
  assert.ok(sofa.open && auto.hidden);
  input.value='wnetrza';input.emit('input');
  assert.ok(sofa.hidden && auto.open);
  input.value='xyz';input.emit('input');
  assert.match(count.textContent,/Brak/);
  input.emit('keydown',{key:'Escape',preventDefault(){}});
  assert.ok(!sofa.hidden && !sofa.open && auto.open && count.hidden);
}
testShortcuts();testCatalog();
console.log('PASS shortcuts, date, editing in calendar, catalog search and disclosure recovery');
