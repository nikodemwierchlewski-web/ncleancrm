// Test an offline homepage copy. Never run CMS scripts or issue requests.
const fs=require('node:fs');
const assert=require('node:assert/strict');
const {JSDOM}=require('jsdom');
const script=fs.readFileSync(__dirname+'/../src/main/resources/static/js/nclean-calendar.js','utf8');
const source=fs.readFileSync(process.argv[2],'utf8');
const overview={discount:10,minimum:150,quoted:['Korekta lakieru'],services:[{id:1,label:'Sofa',unit:'szt.',group:'Meble',price:120},{id:3,label:'Fotel',unit:'szt.',group:'Meble',price:70.5},
    {id:4,label:'Dywan',unit:'m²',group:'Dywany',price:20},{id:6,label:'Pufa',unit:'szt.',group:'Dywany',price:0}],
  areas:[{id:2,label:'Krzyki',names:['krzyki','oltaszyn','jagodno']},{id:5,label:'Fabryczna',names:['fabryczna']}],
  days:[{date:'2027-01-04',near:[5],state:'open',hours:['08:00','09:00']},{date:'2027-01-05',near:[],state:'full',hours:[]},
    {date:'2027-01-06',near:[],state:'closed',hours:[]},{date:'2027-01-07',near:[2],state:'open',hours:['08:00','10:30']}]};
const tick=(ms=0)=>new Promise(resolve=>setTimeout(resolve,ms));
function open(){
  const {window}=new JSDOM(source,{url:'https://nclean.pl/',runScripts:'outside-only'});
  const calls=[],net={fail:false};
  window.matchMedia=()=>({matches:true});
  window.fetch=async url=>{
    calls.push(url);
    if(net.fail)throw Error('offline');
    return {ok:true,json:async()=>url.includes('?')?{minutes:45,slots:[{time:'2027-01-04T08:00',free:false},
      {time:'2027-01-04T09:00',free:true},{time:'2027-01-07T10:30',free:true}]}:structuredClone(overview)};
  };
  return {window,doc:window.document,one:s=>window.document.querySelector(s),calls,net};
}
async function run(){
  const {window,doc,one,calls,net}=open();
  const contact=one('form[action="/send-email"]').outerHTML;
  const seo=()=>[doc.title,...Array.from(doc.querySelectorAll('h1,link[rel=canonical]'),n=>n.outerHTML)];
  const original=seo();
  assert.ok(one('script[src^="/crm/js/nclean-calendar.js"]'));
  window.eval(script);
  window.eval(script);
  await tick();
  // Widoczny od razu, bez klikania.
  assert.equal(doc.querySelectorAll('#nc-termin').length,1);
  assert.deepEqual(calls,['/crm/rezerwacja/kalendarz']);
  const form=one('#nc-picker'),cell=date=>one(`[data-date="${date}"]`);
  const hours=()=>Array.from(doc.querySelectorAll('[data-times] button'),a=>a.textContent);
  const press=start=>Array.from(doc.querySelectorAll('[data-times] button')).find(b=>b.textContent===start).click();
  assert.equal(form.hidden,false);
  assert.match(cell('2027-01-07').textContent,/Krzyki/);
  assert.ok(cell('2027-01-05').disabled && cell('2027-01-06').disabled);
  assert.deepEqual(hours(),['08:00','09:00']);
  // Dzielnica z podpowiedzi osiedla.
  const hint=form.querySelector('[data-location-hint] input');
  const lookup=value=>{hint.value=value;hint.dispatchEvent(new window.Event('input',{bubbles:true}));};
  lookup('OŁTASZYN');
  assert.equal(form.elements.area.value,'2');
  lookup('Jagodnowa 5');
  assert.equal(form.elements.area.value,'');
  one('.nc-areas [data-area="2"]').click();
  assert.equal(cell('2027-01-07').className,'nc-near');
  assert.match(cell('2027-01-07').textContent,/−10%/);
  assert.equal(cell('2027-01-07').getAttribute('aria-pressed'),'true');
  assert.match(cell('2027-01-04').getAttribute('aria-label'),/zwykła cena/);
  assert.match(one('[data-deal]').textContent,/10% mniej/);
  // Ceny „od” i kolejność takie, jak podaje CRM.
  const said=node=>node.textContent.replace(/\s/g,' ');
  assert.deepEqual(Array.from(form.elements.service.querySelectorAll('optgroup'),g=>g.label+': '+Array.from(g.children,said).join(', ')),
    ['Meble: Sofa · od 120 zł, Fotel · od 70,50 zł','Dywany: Dywan · od 20 zł/m², Pufa']);
  assert.ok(one('[data-price]').hidden);
  // Dzień, godzina, usługa. Przycisk prowadzi do tego, czego brakuje.
  one('[data-go]').click();
  assert.match(one('[data-hint]').textContent,/godzinę/);
  press('08:00');
  assert.match(one('[data-go]').textContent,/7 stycznia, 08:00/);
  one('[data-go]').click();
  assert.match(one('[data-hint]').textContent,/co czyścimy/);
  form.elements.service.value='1';
  form.elements.service.dispatchEvent(new window.Event('change',{bubbles:true}));
  await tick();
  assert.equal(form.elements.extra_1.disabled,true);
  assert.equal(calls[1],'/crm/rezerwacja/kalendarz?area=2&service=1&qty=1');
  assert.deepEqual(hours(),['10:30']);
  assert.match(one('[data-hint]').textContent,/O 08:00 nie zdążymy/);
  assert.match(said(one('[data-price]')),/^Cena od 150 zł\. To minimalne zamówienie, .* Dokładną kwotę podamy/);
  assert.match(one('[data-deal]').textContent,/powyżej 150 zł/);
  form.elements.extra_3.value='2';
  form.elements.extra_3.dispatchEvent(new window.Event('input',{bubbles:true}));
  await tick(500);
  assert.equal(calls[2],'/crm/rezerwacja/kalendarz?area=2&service=1&qty=1&extra_3=2');
  assert.match(said(one('[data-price]')),/od 234,90 zł zamiast 261 zł\. Dokładną/);
  assert.match(one('[data-deal]').textContent,/10% mniej/);
  cell('2027-01-04').click();
  assert.ok(one('[data-deal]').hidden);
  assert.match(said(one('[data-price]')),/^Cena od 261 zł\./);
  assert.deepEqual(hours(),['09:00']);
  press('09:00');
  const target=new URL(one('[data-go]').href),ask=new URL(one('[data-ask]').href);
  assert.equal(target.pathname,'/crm/rezerwacja');
  assert.equal(target.searchParams.get('extra_3'),'2');
  assert.equal(target.searchParams.get('preferred'),'2027-01-04T09:00');
  assert.equal(ask.searchParams.get('extra_3'),'2');
  assert.equal(ask.searchParams.get('preferred'),'ask');
  // Zmiana dzielnicy zmienia tylko cenę, bez nowego pytania.
  one('.nc-areas [data-area="5"]').click();
  assert.equal(calls.length,3);
  press('09:00');
  assert.equal(new URL(one('[data-go]').href).searchParams.get('area'),'5');
  net.fail=true;
  form.elements.service.dispatchEvent(new window.Event('change',{bubbles:true}));
  await tick();
  assert.match(one('[data-hint]').textContent,/niedostępny/);
  assert.equal(one('form[action="/send-email"]').outerHTML,contact);
  assert.ok(one('#Home a[href="tel:+48696857244"]'));
  assert.ok(one('#Home a[href="#nc-termin"]'));
  assert.deepEqual(seo(),original);
  window.close();
  // CRM nie działa od początku: zostaje przycisk, a po powrocie CRM kalendarz się otwiera.
  const off=open();
  off.net.fail=true;
  off.window.eval(script);
  await tick();
  assert.ok(off.one('#nc-picker').hidden);
  assert.match(off.one('[data-status]').textContent,/niedostępny/);
  off.net.fail=false;
  off.one('[data-load]').click();
  await tick();
  assert.equal(off.one('#nc-picker').hidden,false);
  off.window.close();
  // Dodatek, którego kalendarz nie liczy, jest nazwany przy cenie.
  const extra=open();
  overview.services[0].site={'Pranie kanapy':1};
  extra.window.ncleanWybrane=[['Pranie kanapy',1],['Suszenie dmuchawą',1],['Korekta lakieru',1]];
  extra.window.eval(script);
  await tick();
  assert.equal(extra.one('#nc-picker').elements.service.value,'1');
  assert.match(extra.one('[data-note]').textContent,/nie obejmuje: Suszenie dmuchawą\..*„Korekta lakieru”: najpierw podamy cenę/);
  extra.window.close();
  delete overview.services[0].site;
  console.log('PASS homepage, SEO, phone, contact form, visible days, discount, handoff and offline fallback');
}
run().catch(e=>{console.error(e);process.exitCode=1;});
