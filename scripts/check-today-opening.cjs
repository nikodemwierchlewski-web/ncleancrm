const assert=require('node:assert/strict');
const fs=require('node:fs');
const {JSDOM}=require('jsdom');
const script=fs.readFileSync(__dirname+'/../src/main/resources/static/js/daily.js','utf8');
const ids='day-agenda agenda-sheet edit-day-areas jump-month clear-areas open-day agenda-title selected-date-label agenda-areas agenda-orders area-date area-until restore-weekly-date area-source area-editor-date calendar-status';
for(const [start,expected] of [['13:30','13:30'],['25:70','09:00'],['','09:00']]){
  const {window}=new JSDOM(`
    <main class="daily" data-selected="2028-04-04">
      <div data-calendar-day="2028-04-04"><button class="day-select"></button><span class="day-areas"></span></div>
      ${ids.split(' ').map(id=>'<div id="'+id+'"></div>').join('')}
      <dialog id="booking-editor"><form id="booking-form">
        <input type="date" name="day"><input type="time" name="starts" value="09:00">
      </form></dialog>
    </main>`,{url:'https://demo.invalid/crm/calendar?day=2028-04-04&add=true&origin=today&start='+encodeURIComponent(start),runScripts:'outside-only'});
  window.matchMedia=()=>({matches:false,addEventListener(){}});
  window.Nclean={url:x=>'/crm'+x};
  const dialog=window.document.querySelector('dialog');
  dialog.showModal=()=>dialog.open=true;
  window.eval(script);
  assert.ok(dialog.open);
  assert.equal(dialog.querySelector('[name=day]').value,'2028-04-04');
  assert.equal(dialog.querySelector('[name=starts]').value,expected);
  assert.equal(window.location.search,'?day=2028-04-04&origin=today');
}
console.log('PASS selected opening, invalid time fallback and clean calendar history');
