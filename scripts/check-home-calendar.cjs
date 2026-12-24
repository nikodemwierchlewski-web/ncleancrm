// Test an offline homepage copy. Never run CMS scripts or issue requests.
const fs=require('node:fs');
const assert=require('node:assert/strict');
const {JSDOM}=require('jsdom');
const script=fs.readFileSync(__dirname+'/../src/main/resources/static/js/nclean-calendar.js','utf8');
const source=fs.readFileSync(process.argv[2],'utf8');
const page=new JSDOM(source,{url:'https://nclean.pl/',runScripts:'outside-only'});
const {window}=page;
const doc=window.document;
const one=s=>doc.querySelector(s);
const calls=[];
let fail=false;
window.fetch=async url=>{
  calls.push(url);
  if(fail)throw Error('offline');
  return {ok:true,json:async()=>url.includes('?')?{
    slots:[{time:'2027-01-03T08:00',free:false},{time:'2027-01-03T09:00',free:true}],
    minutes:45,suggested:'2027-01-03T09:00'
  }:{services:[{id:1,label:'Sofa'},{id:3,label:'Fotel'},{id:4,label:'Pufa'}],areas:[{id:2,label:'Krzyki',names:['krzyki','oltaszyn','jagodno']}]}};
};
const tick=()=>new Promise(resolve=>setImmediate(resolve));
async function run(){
  const contact=one('form[action="/send-email"]').outerHTML;
  const seo=()=>[doc.title,...Array.from(doc.querySelectorAll('h1,link[rel=canonical]'),n=>n.outerHTML)];
  const original=seo();
  assert.ok(one('script[src^="/crm/js/nclean-calendar.js"]'));
  window.eval(script);
  window.eval(script);
  assert.equal(doc.querySelectorAll('#nc-termin').length,1);
  assert.equal(calls.length,0);
  one('#nc-termin [data-load]').click();
  await tick();
  const form=one('#nc-picker');
  form.elements.service.value='1';
  form.elements.service.dispatchEvent(new window.Event('change',{bubbles:true}));
  assert.equal(form.elements.extra_1.disabled,true);
  const hint=form.querySelector('[data-location-hint] input');
  const lookup=value=>{hint.value=value;hint.dispatchEvent(new window.Event('input',{bubbles:true}));};
  lookup('OŁTASZYN');
  assert.equal(form.elements.area.value,'2');
  lookup('Jagodnowa 5');
  assert.equal(form.elements.area.value,'');
  lookup('Wrocław, Jagodno');
  assert.equal(form.elements.area.value,'2');
  form.querySelector('button').click();
  await tick();
  assert.equal(calls[1],'/crm/rezerwacja/kalendarz?service=1&qty=1&area=2');
  form.elements.extra_3.value='2';
  form.elements.extra_3.dispatchEvent(new window.Event('input',{bubbles:true}));
  assert.ok(one('[data-results]').hidden);
  form.querySelector('button').click();
  await tick();
  assert.equal(calls[2],'/crm/rezerwacja/kalendarz?service=1&qty=1&area=2&extra_3=2');
  assert.match(one('[data-times] span').textContent,/zajęte/);
  const target=new URL(one('[data-times] a').href);
  assert.equal(target.searchParams.get('extra_3'),'2');
  assert.equal(new URL(one('[data-ask]').href).searchParams.get('extra_3'),'2');
  assert.equal(target.pathname,'/crm/rezerwacja');
  assert.equal(target.searchParams.get('preferred'),'2027-01-03T09:00');
  assert.equal(new URL(one('[data-ask]').href).searchParams.get('preferred'),'ask');
  fail=true;
  form.querySelector('button').click();
  await tick();
  assert.ok(one('[data-results]').hidden);
  assert.match(one('#nc-termin > [role=status]').textContent,/niedostępny/);
  assert.equal(one('form[action="/send-email"]').outerHTML,contact);
  assert.ok(one('#Home a[href="tel:+48696857244"]'));
  assert.ok(one('#Home a[href="#nc-termin"]'));
  assert.deepEqual(seo(),original);
  window.close();
  console.log('PASS homepage, SEO, phone, contact form, availability, handoff and offline fallback');
}
run().catch(e=>{console.error(e);process.exitCode=1;});
