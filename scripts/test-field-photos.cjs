const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const settle=()=>new Promise(done=>setTimeout(done,0));
function page(answers){
  const handlers={},sent=[],status={scrollIntoView(){}},retry={hidden:true},panel={},fields={version:{value:'1'}};
  const form={id:'service-photo-form',elements:fields,getAttribute:()=>'/work/7/photos',querySelector:()=>({value:'csrf'})};
  const selectors={'#service-photo-form':form,'#service-photo-form .photo-status':status,'#service-photo-form .photo-retry':retry,'#photos':panel};
  const document={querySelector:key=>selectors[key]||{replaceWith(){},textContent:''},querySelectorAll:()=>[],forms:[],
    addEventListener:(key,fn,capture)=>handlers[capture?'capture':key]=fn};
  let index=0;
  class Body extends Map{set(key,value,name){super.set(key,value);if(name)super.set(key+'.name',name);return this;}}
  const fetch=async(url,options)=>{
    if(!options)return {ok:true,text:async()=>''};
    const body=options.body;
    sent.push(['stage','version','token','image.name'].map(key=>body.get(key)));
    return answers[sent.length-1]();
  };
  class DOMParser{parseFromString(){return {querySelectorAll:()=>[],querySelector:key=>
    key==='#service-photo-form'?{elements:{version:{value:fields.version.value}}}:key.startsWith('#photos ')||key==='[data-visit-photo-total]'?{textContent:'1'}:null};}}
  vm.runInNewContext(fs.readFileSync(__dirname+'/../src/main/resources/static/js/photos.js','utf8'),
    {document,window:{addEventListener(){}},location:{pathname:'/work/7',search:''},crypto:{randomUUID:()=>String(++index)},FormData:Body,fetch,DOMParser,Date,TypeError,Nclean:{lighterPhoto:async file=>file}});
  const pick=(stage,camera,...names)=>handlers.change({target:{matches:()=>true,dataset:{serviceFiles:stage},hasAttribute:()=>camera,
    files:names.map(name=>({name,size:10,lastModified:new Date(2026,10,11,10,30,25).getTime()}))}});
  return {handlers,sent,status,retry,panel,form,fields,pick};
}
const saved=version=>()=>({ok:true,headers:{get:()=>'application/json'},json:async()=>({version})});
const failed=()=>({ok:false,headers:{get:()=>'application/json'},json:async()=>({error:'Błąd próbny.'})});
async function exercise(){
  // One tap: the photo goes out by itself, with the stage of the tapped button and the time it was taken.
  let release;
  let view=page([()=>new Promise(done=>release=()=>done(saved(2)())),failed,saved(3)]);
  view.pick('BEFORE',true,'image.jpg');
  await settle();
  assert.match(view.status.textContent,/Wysyłam zdjęcie przed/);
  // A second photo taken during the first upload waits and uses the version the first one left.
  view.pick('AFTER',false,'zdjecie.png');
  release();
  await settle();
  assert.match(view.status.textContent,/Błąd próbny\. Niezapisane zdjęcia: 1/);
  assert.equal(view.retry.hidden,false);
  let stopped=false;
  view.handlers.capture({target:{id:'complete-form'},preventDefault(){},stopImmediatePropagation(){stopped=true;}});
  assert.ok(stopped);
  assert.match(view.status.textContent,/Wyślij je ponownie lub pomiń/);
  view.handlers.submit({target:view.form,preventDefault(){}});
  await settle();
  assert.deepEqual(view.sent,[['BEFORE','1','1','IMG_20261111_103025.jpg'],['AFTER','2','2','zdjecie.png'],['AFTER','2','2','zdjecie.png']]);
  assert.match(view.status.textContent,/Zapisano zdjęcie po/);
  assert.equal(view.retry.hidden,true);
  // Without a connection the owner reads Polish, and a skipped photo no longer blocks the visit.
  view=page([()=>{throw new TypeError('Failed to fetch');}]);
  view.pick('BEFORE',true,'IMG_20261111_090000.jpg');
  await settle();
  assert.match(view.status.textContent,/^Brak połączenia\. Niezapisane zdjęcia: 1\.$/);
  view.handlers.click({target:{closest:key=>key==='[data-clear-photos]'}});
  stopped=false;
  view.handlers.capture({target:{id:'complete-form'},preventDefault(){},stopImmediatePropagation(){stopped=true;}});
  assert.equal(stopped,false);
  assert.equal(view.sent[0][3],'IMG_20261111_090000.jpg');
  console.log('PASS photo sent on one tap, photo taken during upload, pending guard, retry token and lost connection');
}
exercise().catch(error=>{console.error(error);process.exitCode=1;});
