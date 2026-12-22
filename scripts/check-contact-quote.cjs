const assert=require('node:assert/strict');
const fs=require('node:fs');
const {JSDOM}=require('jsdom');
const {window}=new JSDOM(`
  <form><button type="button" data-use-address="Testowa 1">Adres</button><input name="address"></form>
  <article>
    <details data-proposal>
      <textarea data-summary="Razem 190,00 zł.">Termin potwierdzimy osobno.</textarea>
      <button data-copy-quote></button><span role="status"></span>
    </details>
    <form><button type="button" data-route-time="2028-04-01T10:00">10:00</button>
      <select name="time"><option value="">Wybierz</option>
      <option value="2028-04-01T10:00">01.04.2028 10:00</option>
      <option value="2028-04-02T14:30">02.04.2028 14:30</option></select>
    </form>
  </article>`,{runScripts:'outside-only'});
const one=q=>window.document.querySelector(q);
let submits=0;
window.document.addEventListener('submit',e=>{e.preventDefault();submits++;});
window.eval(fs.readFileSync(__dirname+'/../src/main/resources/static/js/quote.js','utf8'));
one('[data-use-address]').click();
assert.equal(one('[name=address]').value,'Testowa 1');
one('[data-route-time]').click();
assert.match(one('textarea').value,/190,00 zł.*\n.*01.04.2028 10:00/);
one('select').selectedIndex=2;
one('select').dispatchEvent(new window.Event('change'));
assert.match(one('textarea').value,/02.04.2028 14:30/);
assert.doesNotMatch(one('textarea').value,/10:00/);
one('select').selectedIndex=0;
one('select').dispatchEvent(new window.Event('change'));
assert.equal(one('textarea').value,'Termin potwierdzimy osobno.');
assert.equal(submits,0);
console.log('PASS saved address, suggested and manual date, reset, no automatic booking');
