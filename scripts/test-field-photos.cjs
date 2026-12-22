const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
async function exercise(){
  const handlers={},sent=[],status={scrollIntoView(){}},clear={},panel={},fields={stage:{value:'BEFORE'},version:{value:'1'}};
  const form={id:'service-photo-form',elements:fields,getAttribute:()=>'/work/7/photos',
    querySelector:k=>k==='.photo-status'?status:{value:'csrf'}};
  const selectors={'#service-photo-form':form,'#service-photo-form .photo-status':status,'[data-clear-photos]':clear,'#photos':panel};
  const document={querySelector:k=>selectors[k],querySelectorAll:()=>[],
    addEventListener:(key,fn,capture)=>handlers[capture?'capture':key]=fn};
  let index=0;
  const fetch=async(url,{body})=>{
    sent.push([body.get('stage'),body.get('version'),body.get('token')]);
    return {ok:sent.length===1,headers:{get:()=>'application/json'},json:async()=>({version:2,error:'Błąd połączenia'})};
  };
  vm.runInNewContext(fs.readFileSync(__dirname+'/../src/main/resources/static/js/photos.js','utf8'),
    {document,window:{addEventListener(){}},location:{search:''},crypto:{randomUUID:()=>String(++index)},FormData:Map,fetch});
  for(const stage of ['BEFORE','AFTER']){
    fields.stage.value=stage;
    handlers.change({target:{matches:()=>true,files:[{name:'test.png'}]}});
  }
  assert.match(status.textContent,/przed 1 · po 1/);
  let stopped=false;
  handlers.capture({target:{id:'complete-form'},preventDefault(){},stopImmediatePropagation(){stopped=true;}});
  assert.ok(stopped);
  const event={target:form,preventDefault(){},submitter:{}};
  await handlers.submit(event);
  assert.match(status.textContent,/Pozostało zdjęć: 1/);
  await handlers.submit(event);
  assert.deepEqual(sent,[['BEFORE','1','1'],['AFTER','2','2'],['AFTER','2','2']]);
  console.log('PASS photo stages, pending guard, upload version and retry token');
}
exercise().catch(error=>{console.error(error);process.exitCode=1;});
