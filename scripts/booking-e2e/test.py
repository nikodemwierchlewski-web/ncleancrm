from playwright.sync_api import sync_playwright
from pathlib import Path
import os
base='http://127.0.0.1:19004'
def page(w):
 c=b.new_context(viewport=dict(width=w,height=850),service_workers="block")
 c.route('**/*',lambda r:r.continue_() if r.request.url.startswith(base+'/') else r.abort())
 p=c.new_page()
 p.set_default_timeout(15000)
 p.on('response',lambda r:print('ERROR',r.status,r.url[:85]) if r.status>=500 else None)
 return p
def visit(p,path):
 r=p.goto(base+path)
 assert r.ok,(r.status,p.url)
def login(p):
 visit(p,'/crm/login')
 p.fill('[name=username]',os.getenv('TEST_LOGIN','podglad'))
 p.fill('[name=password]',os.environ['TEST_PASSWORD'])
 p.click('form button')
 p.wait_for_url('**/crm/today')
def blog(p):
 visit(p,'/crm/more')
 p.click('a[href="/panel-blog"]')
 p.wait_for_selector('a[href="/posts/new"]',state='attached')
 assert '/panel-blog' in p.url
 for path in ['/manage/nclean','/manage/narco-clients','/manage/nclean/sites']:
  visit(p,'/panel-blog')
  p.locator('nav[aria-label="Panel strony"] a[href="'+path+'"]').click()
  assert p.url==base+path,p.url
 # Fixture-only operation. No real CMS data is connected.
 row=p.locator('details:has(form[action="/manage/nclean/sites/delete/9"])')
 assert not row.locator('button').is_visible()
 row.locator('summary').click()
 with p.expect_response(lambda r:r.request.method=='POST' and r.url.endswith('/manage/nclean/sites/delete/9')) as result:
  row.locator('button').click()
 assert result.value.status==302 and result.value.headers['location'].endswith('/manage/nclean/sites')
 visit(p,'/posts/new')
 assert p.locator('form[data-panel]').count()
 visit(p,'/crm/more')
 p.click('form[action="/crm/logout"] button')
 p.wait_for_url('**/crm/login?logout')
 r=p.request.get(base+'/panel-blog',max_redirects=0)
 assert r.status==302,r.status
 for path in ['/manage/nclean','/manage/nclean/sites','/manage/nclean/homepage/sections','/manage/narco-clients','/narko-mailing','/export-to-excel-polo']:
  assert p.request.get(base+path,max_redirects=0).status==302
 print('PASS CMS navigation, local confirmation, owner blog, editor and session revocation')
def booking(p,o,last=False):
 visit(p,'/')
 p.click('#zgoda [data-zgoda=nie]')
 p.locator('#nc-termin').scroll_into_view_if_needed()
 p.wait_for_selector('#nc-picker:not([hidden])')
 p.select_option('#nc-picker [name=service]','3')
 p.click('.nc-areas [data-area="1"]')
 p.get_by_text('godziny, w których zdążymy').wait_for()
 if last:p.locator('.nc-grid button:enabled').last.click()
 links=p.locator('[data-times] button')
 link=links.last if last else links.first
 link.wait_for()
 link.click()
 url=p.locator('[data-go]').get_attribute('href')
 ask=p.locator('[data-ask]').get_attribute('href')
 p.click('[data-go]')
 p.wait_for_selector('#terminy')
 slot=p.locator('input[name=slot]:checked').input_value()
 assert slot!='ask'
 print('PASS mobile choice',slot)
 for field,val in [('name','Test H'),('phone','600000002' if last else '600000001'),('address','Testowa 1')]:
  p.fill('#terminy input[name='+field+']',val)
 photo=p.locator('#terminy input[name=photo]')
 assert photo.evaluate('e=>e.required && !e.checkValidity()')
 submit=p.locator('#terminy button').last
 submit.click()
 assert p.locator('#terminy').count()
 photo.set_input_files('cms/target/classes/static/image/Logo.png')
 submit.click()

 p.wait_for_url('**/rezerwacja?sent=1')
 assert 'Dziękujemy' in p.locator('h1').inner_text()
 print('PASS required photo and submission')
 visit(o,'/crm/online')
 phone='600000002' if last else '600000001'
 card=o.locator(f'article:has(a[href$="{phone}"])').first
 assert card.locator('form').count()==0
 card.get_by_role('link',name='Zatwierdź termin').click()
 form=card.locator('form:has(input[value=accept])')
 form.wait_for()
 action=form.get_attribute('action')
 assert o.request.get(base+action+'/photo').headers['content-type']=='image/jpeg'
 assert p.request.get(base+action+'/photo',max_redirects=0).status==302
 print('PASS private photo')
 form.locator('select[name=time]').select_option(slot)
 if form.locator('input[name=price]').count():form.locator('input[name=price]').fill('190')
 api=base+'/crm/rezerwacja/kalendarz?service=3&area=1&qty=1'
 before=p.request.get(api).json()
 form.get_by_role('button',name='Akceptuj i wpisz do kalendarza').click()
 o.wait_for_url('**/crm/work/*')
 print('PASS approval',o.url)
 rows=p.request.get(api).json()['slots']
 from datetime import datetime,timedelta
 start=datetime.fromisoformat(slot)
 duration=timedelta(minutes=before['minutes'])
 overlaps={x['time'] for x in before['slots'] if x['free']
           and abs(datetime.fromisoformat(x['time'])-start)<duration}
 assert slot in overlaps
 assert not overlaps.intersection(x['time'] for x in rows if x['free'])
 print('PASS calendar blocked',rows[:3])
 p.goto(url if url.startswith('http') else base+url)
 assert p.locator('input[name=slot]:checked').input_value()=='ask'
 p.goto(ask if ask.startswith('http') else base+ask)
 assert not p.locator('input[name=photo]').evaluate('e=>e.required')
 print('PASS stale reservation and inquiry')
def race(o):
 clients=[page(390) for i in range(3)]
 path='/crm/rezerwacja?service=3&area=1&qty=1'
 for i,p in enumerate(clients):
  visit(p,path+('&preferred=ask' if i==2 else ''))
  for field,val in [('name','Klient '+str(i)),('phone','60000001'+str(i)),('address','' if i==2 else 'Testowa 2')]:
   p.fill('#terminy input[name='+field+']',val)
  if i==0:
   slot=p.locator('input[name=slot]:checked').input_value()
   for bad in [False,True]:
    result=p.evaluate("""async bad=>{let f=document.querySelector('#terminy'),data=new FormData(f);
    if(bad)data.set('photo',new File(['test'],'test.png',{type:'image/png'}));else data.delete('photo');
    let r=await fetch(f.getAttribute('action'),{method:'POST',body:data});
    return new DOMParser().parseFromString(await r.text(),'text/html').querySelector('[role=alert]')?.textContent}""",bad)
    assert result,result
    print('PASS server-side validation:',result)
  if i<2:
   assert p.locator('input[name=slot]:checked').input_value()==slot
   p.locator('#terminy input[name=photo]').set_input_files('cms/target/classes/static/image/Logo.png')
  p.locator('#terminy button').last.click()
  p.wait_for_url('**/rezerwacja?sent=1')
 print('PASS two pending requests at',slot,'and an inquiry without photo and address')
 visit(o,'/crm/online')
 result=o.evaluate("""async slot=>{
 let links=Array.from(document.querySelectorAll('article[id^=request-]')).filter(a=>a.querySelector('[href$="600000010"],[href$="600000011"]')).map(a=>a.querySelector('a.primary').href);
 let forms=await Promise.all(links.map(async href=>{
 let id=new URL(href).searchParams.get('open'),page=new DOMParser().parseFromString(await (await fetch(href)).text(),'text/html');
 let card=page.querySelector('#request-'+id);
 return card.querySelector('[href$="/photo"]')&&card.querySelector('form:has(input[value=accept])');
 }));
 if(forms.filter(Boolean).length!==2)return ['forms',forms.length];
 return Promise.all(forms.map(async f=>{
 let data=new FormData(f);data.set('time',slot);data.set('price','180');
 let r=await fetch(f.getAttribute('action'),{method:'POST',body:new URLSearchParams(data)});
 if(r.status===200&&!r.url.includes('/crm/work/'))return -1;
 if(r.status===422&&!(await r.text()).includes('Godzina niedostępna'))return -2;
 return r.status
 }))}""",slot)
 print('Concurrent responses',result)
 assert sorted(result)==[200,422]
 print('PASS exactly one simultaneous approval')
with sync_playwright() as pw:
 b=pw.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 o=page(1366)
 login(o)
 booking(page(390),o)
 race(o)
 booking(page(390),o,last=True)
 blog(o)
 b.close()
