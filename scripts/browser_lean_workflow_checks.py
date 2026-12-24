"""Lean workflow regression on the disposable real CRM, never the owner's installation."""
import re
from datetime import date,datetime,timedelta,timezone
from email.utils import format_datetime
from time import sleep
from urllib.parse import parse_qs,urlparse
from uuid import uuid4
from playwright.sync_api import Error,expect


def verify_lean_workflow(page,base,output):
    def post(path,fields):
        token=page.locator('input[name=_csrf]').first.input_value()
        r=page.request.post(base+path,form={'_csrf':token,**fields})
        assert r.ok,(path,r.status,r.text()[:220]);return r
    def fit(name):
        for width in (360,390,768,1440):
            page.set_viewport_size({'width':width,'height':844})
            assert page.evaluate('document.documentElement.scrollWidth<=innerWidth'),(name,width)
            if width in (390,1440):page.screenshot(path=str(output/f'lean-{name}-{width}.png'),full_page=True)
        page.set_viewport_size({'width':390,'height':844})

    page.set_viewport_size({'width':390,'height':844})
    page.goto(base+'/settings/services');service=page.locator('.service-card').first
    sid=service.get_attribute('data-service-id');version=service.locator('.service-recipe [name=version]').input_value()
    post('/settings/services/'+sid+'/chemistry',{'version':version,'defined':'on'})
    page.goto(base+'/orders');day=page.locator('#booking-form [name=day]').input_value();ids=[]
    for i in range(8):
        ids.append(str(post('/orders',{'calendar':'1','token':str(uuid4()),'day':day,'starts':f'{8+i:02d}:00','name':f'Klient Lean QA {i+1}','phone':f'50000510{i}','address':f'Adres Lean QA {i+1}','customer_type':'PRIVATE','source':'GOOGLE','note':'Ustalenia testowej wizyty','qty_'+sid:'1','price_'+sid:'150'}).json()['id']))
    person=post('/customers/lookup',{'query':'500005100'}).json()[0]
    post('/customers',{'id':str(person['id']),'version':str(person['version']),'name':person['name'],'phone':person['phone'],'address':person['address'],'notes':'Kod bramy uzgodnić telefonicznie.','active':'on','customer_type':'PRIVATE','source':'GOOGLE'})
    for bid in ids[:2]:
        page.goto(base+'/work/'+bid);f=page.locator('#complete-form')
        post('/day-closeout/'+bid,{'date':day,'version':f.locator('[name=version]').input_value(),'outcome':'DONE','final_total':'150','note':'Wykonanie QA','before_exception':'Brak zgody na zdjęcie','after_exception':'Brak zgody na zdjęcie'})
    page.goto(base+'/today');expect(page.locator('.today-order')).to_have_count(8)
    next_visit=page.locator('.next-visit');expect(next_visit).to_have_attribute('data-today-order',ids[2])
    expect(next_visit.get_by_role('link',name='Zadzwoń',exact=True)).to_have_attribute('href','tel:+48500005102')
    expect(next_visit.locator('.next-note')).to_contain_text('Ustalenia testowej wizyty');expect(page.locator('.next-note')).to_have_count(1)
    assert not page.locator('.finished-visits').evaluate('e=>e.open')
    assert not page.locator('.lean-next-action').count()
    fit('today')
    next_visit.locator('.visit-start button').click();page.wait_for_url('**/work/'+ids[2]+'?return_to=today&camera=BEFORE**');page.goto(base+'/today');expect(page.locator('main .notice',has_text='Trwa pomiar czasu')).to_be_visible()
    next_visit=page.locator('.next-visit');expect(next_visit).to_have_attribute('data-today-order',ids[2]);expect(next_visit.locator('.visit-start')).to_have_count(0);expect(next_visit.get_by_role('link',name='Zdjęcie przed',exact=True)).to_be_visible()
    next_visit.get_by_role('link',name='Zakończ',exact=True).click()
    f=page.locator('#complete-form');expect(f.locator('[name=outcome][value=DONE]')).to_be_checked()
    expect(f.locator('[name=final_total]')).to_have_value('150.00')
    f.locator('[name=before_exception]').fill('Własny powód QA');quick=f.locator('[data-finish-plain]');expect(quick).to_have_attribute('aria-pressed','false');quick.click();expect(quick).to_have_attribute('aria-pressed','true')
    f.locator('[name=no_notes]').uncheck();expect(quick).to_have_attribute('aria-pressed','false');quick.click()
    expect(f.locator('[name=no_notes]')).to_be_checked();expect(f.locator('[name=before_exception]')).to_have_value('Własny powód QA');expect(f.locator('[name=after_exception]')).to_have_value('Nie zrobiono zdjęć')
    f.locator('[name=final_total]').fill('175');fit('finish')
    f.get_by_role('button',name='Potwierdź wykonanie i kwotę',exact=True).click();page.wait_for_url('**/today?date=**')
    expect(page.locator('.next-visit')).to_have_attribute('data-today-order',ids[3])
    expect(page.locator('[data-today-revenue]')).to_contain_text('475,00')
    # Add from Today, reuse a client's permanent notes only after an explicit click.
    page.get_by_role('link',name='+ Zlecenie',exact=True).click();f=page.locator('#booking-form')
    cat=f.locator('.service-line:has([name=qty_'+sid+'])').get_attribute('data-category')
    expect(f.locator('[data-category-choice=frequent]')).to_have_attribute('aria-pressed','true');expect(f.locator('.service-line:visible').first.locator('input')).to_have_attribute('name','qty_'+sid)
    f.locator('.service-line:visible').first.get_by_role('button').last.click();expect(f.locator('[name=qty_'+sid+']')).to_have_value('1')
    expect(f.locator('#booking-hours')).to_contain_text('08:00 Klient Lean QA 1');expect(f.locator('[data-hour="08"]')).to_have_class('is-busy')
    f.locator('[data-hour="08"]').click();expect(f.locator('#booking-hours p')).to_contain_text('masz już wizytę')
    f.locator('[data-hour="18"]').click();expect(f.locator('[name=starts]')).to_have_value('18:00');expect(f.locator('[data-hour="18"]')).to_have_attribute('aria-pressed','true')
    f.locator('#customer-search').fill('500005100');f.locator('#customer-results button').first.click()
    expect(f.locator('[name=customer_type][value=PRIVATE]')).to_be_checked()
    expect(f.locator('#booking-customer-notes')).to_contain_text('Kod bramy')
    expect(f.locator('[name=note]')).to_have_value('')
    f.locator('[data-copy-customer-note]').click();f.locator('[data-note-insert="Parter"]').click()
    expect(f.locator('#booking-last-visit')).to_contain_text('Ustalenia testowej wizyty');expect(f.locator('#booking-last-visit')).to_contain_text('Adres Lean QA 1')
    f.locator('[data-copy-last-visit]').click();assert 'Ustalenia testowej wizyty' in f.locator('[name=note]').input_value()
    f.locator('#change-customer').click();expect(f.locator('#booking-last-visit')).to_be_hidden()
    f.locator('#customer-search').fill('500005100');f.locator('#customer-results button').first.click();expect(f.locator('#booking-last-visit')).to_be_visible()
    f.locator('[data-note-insert="Piętro: "]').click();page.keyboard.type('3')
    assert f.locator('[name=note]').input_value().endswith('Piętro: 3')
    assert 'Kod bramy' in f.locator('[name=note]').input_value();assert 'Parter' in f.locator('[name=note]').input_value()
    f.locator('[name=starts]').fill('17:00');fit('booking')
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    assert urlparse(page.url).path.endswith('/today');assert parse_qs(urlparse(page.url).query)['date']==[day]
    expect(page.locator('.today-order')).to_have_count(9)
    # A typed phone that already exists asks first; picking reuses the card, "another person" keeps the choice explicit.
    def people(number):return post('/customers/same-phone',{'phone':number}).json()
    def fill_new(number,hour):
        page.goto(base+'/calendar?day='+day+'&add=true&origin=today');form=page.locator('#booking-form')
        form.locator('[data-category-choice="'+cat+'"]').click();form.locator('[name=qty_'+sid+']').fill('1')
        form.locator('[name=phone]').fill(number);form.locator('[name=address]').fill('Adres nowy QA');form.locator('[name=note]').fill('Ustalenia nowej wizyty QA');form.locator('[name=starts]').fill(hour)
        return form
    posts=[];page.on('request',lambda r:posts.append(r.url) if r.method=='POST' and r.url.split('?')[0]==base+'/orders' else None)
    f=fill_new('500 005 101','18:00');expect(f.locator('[data-same-phone]')).to_contain_text('Klient Lean QA 2');fit('same-phone')
    f.get_by_role('button',name='Zapisz zlecenie',exact=True).click();expect(page.locator('#customer-search-status')).to_contain_text('To inna osoba');assert not posts
    f.locator('[data-same-phone] li button').first.click();expect(f.locator('[data-same-phone]')).to_be_hidden();expect(f.locator('#selected-customer-label')).to_contain_text('Klient Lean QA 2')
    expect(f.locator('[name=address]')).to_have_value('Adres nowy QA');expect(f.locator('[name=note]')).to_have_value('Ustalenia nowej wizyty QA')
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    assert len(people('500005101'))==1
    f=fill_new('500005101','19:00');f.get_by_role('button',name='Zapisz zlecenie',exact=True).click();expect(f.locator('[data-same-phone]')).to_be_visible()
    f.locator('[data-other-person]').click();expect(f.locator('[data-same-phone]')).to_be_hidden()
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    assert len(people('500005101'))==2
    # A lost response must not turn the retry into a warning about the customer it has just created.
    f=fill_new('500005188','20:00');committed=[]
    def lost_new(route):committed.append(route.fetch().status);route.abort()
    page.route('**/orders',lost_new,times=1);f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    expect(page.locator('#customer-search-status')).not_to_contain_text('Zapisywanie');assert committed==[200]
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    assert len(people('500005188'))==1
    page.goto(base+'/customers');page.locator('summary',has_text='Dodaj klienta').click();f=page.locator('#add-customer')
    f.locator('[name=phone]').fill('500005188');f.get_by_role('button',name='Dodaj klienta',exact=True).click();expect(f.locator('[data-same-phone] a')).to_be_visible();assert len(people('500005188'))==1
    f.locator('[data-other-person]').click()
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Dodaj klienta',exact=True).click()
    assert len(people('500005188'))==2
    # Open the chosen profile directly, preserve rejected input, then save back to it.
    page.goto(base+'/customers?query='+person['phone'][-9:]);row=page.locator('.customer-row').first;expect(row.get_by_role('link',name='Zadzwoń')).to_have_attribute('href','tel:'+person['phone']);fit('customers')
    # Results follow typing, a stale answer never wins and a lost connection is said aloud.
    field=page.locator('#customer-query');field.fill('');field.press_sequentially('nie ma takiej osoby',delay=5);expect(page.locator('#live-results')).to_contain_text('Brak klientów na tej liście.')
    page.route('**/customers?query=**',lambda r:r.abort(),times=1);field.fill('zerwane połączenie');expect(page.locator('#live-results')).to_contain_text('Nie udało się odświeżyć wyników.')
    field.fill(person['phone'][-9:]);row=page.locator('.customer-row').first;digits=person['phone'][-9:];expect(row).to_contain_text(f'{digits[:3]} {digits[3:6]} {digits[6:]}');assert page.url.endswith('query='+person['phone'][-9:])
    page.goto(base+'/search');field=page.locator('#crm-search');field.press_sequentially(person['phone'][-9:],delay=5);expect(page.locator('.context-result').first).to_be_visible();fit('search')
    field.fill('5');expect(page.locator('.context-result')).to_have_count(0);page.goto(base+'/customers?query='+person['phone'][-9:]);row=page.locator('.customer-row').first
    row.locator('.customer-open').click();expect(page).to_have_url(base+'/customers/'+str(person['id']));page.get_by_role('link',name='Edytuj kartotekę',exact=True).click()
    page.wait_for_url('**/customers/'+str(person['id'])+'/edit*')
    f=page.locator('main form');f.locator('[name=phone]').fill('błędny numer');f.locator('[name=notes]').fill('Moje aktualne stałe ustalenia QA')
    f.get_by_role('button',name='Zapisz klienta',exact=True).click()
    expect(page.locator('[role=alert]').filter(has_text='telefon')).to_be_visible();expect(f.locator('[name=notes]')).to_have_value('Moje aktualne stałe ustalenia QA')
    f=page.locator('main form');f.locator('[name=phone]').fill('500005100')
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz klienta',exact=True).click()
    assert urlparse(page.url).path.endswith('/customers/'+str(person['id']))
    expect(page.locator('main')).to_contain_text('Moje aktualne stałe ustalenia QA');fit('customer')
    # Repeat returns to the profile, with a new note and current price acknowledgement.
    page.get_by_role('link',name='Umów ponownie',exact=True).first.click();f=page.locator('#booking-form')
    expect(f.locator('[name=customer_type][value=PRIVATE]')).to_be_checked();expect(f.locator('[name=note]')).to_have_value('')
    expect(f.locator('#booking-last-visit')).to_contain_text('Piętro: 3')
    f.locator('[name=day]').fill((date.fromisoformat(day)+timedelta(days=1)).isoformat());f.locator('[name=starts]').fill('12:30');f.locator('[name=note]').fill('Aktualne ustalenia kolejnej wizyty QA');f.locator('input[type=checkbox][required]').check()
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    assert urlparse(page.url).path.endswith('/customers/'+str(person['id']))
    # Historical series: lost committed response, edited retry rejected, exact retry once, date retained.
    page.goto(base+'/orders');f=page.locator('#booking-form');f.locator('[name=historical]').check()
    past=(date.fromisoformat(day)-timedelta(days=90)).isoformat();f.locator('[name=day]').fill(past);f.locator('[name=starts]').fill('10:00')
    cat=f.locator('.service-line:has([name=qty_'+sid+'])').get_attribute('data-category');f.locator('[data-category-choice="'+cat+'"]').click();f.locator('[name=qty_'+sid+']').fill('1')
    f.locator('[name=note]').fill('Dawne zlecenie QA — znane ustalenia');f.locator('[name=history_final_total]').fill('80');token=f.locator('[name=token]').input_value()
    committed=[]
    def lost(route):committed.append(route.fetch().status);route.abort()
    page.route('**/orders',lost,times=1);f.get_by_role('button',name='Zapisz i dodaj kolejne',exact=True).click()
    expect(page.locator('#customer-search-status')).not_to_contain_text('Zapisywanie');assert committed==[200]
    f.locator('[name=history_final_total]').fill('90')
    with page.expect_response(lambda r:r.request.method=='POST' and r.url.split('?')[0]==base+'/orders') as rejected:f.get_by_role('button',name='Zapisz i dodaj kolejne',exact=True).click()
    assert rejected.value.status==409;expect(f.locator('[name=note]')).to_have_value('Dawne zlecenie QA — znane ustalenia');expect(f.locator('[name=token]')).to_have_value(token)
    f.locator('[name=history_final_total]').fill('80')
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz i dodaj kolejne',exact=True).click()
    f=page.locator('#booking-form');expect(f.locator('[name=historical]')).to_be_checked();expect(f.locator('[name=day]')).to_have_value(past)
    expect(f.locator('[name=note]')).to_have_value('');expect(f.locator('[name=phone]')).to_have_value('');assert f.locator('[name=token]').input_value()!=token
    expect(f.locator('.history-mode')).to_be_visible();fit('history')
    saved=parse_qs(urlparse(page.url).query)['saved'][0];page.goto(base+'/work/'+saved)
    expect(page.locator('main')).to_contain_text('Zapłacono · 80,00 zł')
    expect(page.locator('#complete-form [name=minutes]')).to_have_value('')
    # Context-sensitive save language, including the undecided case.
    page.goto(base+'/work/'+ids[4]);f=page.locator('#complete-form');expect(f.locator('[type=submit]')).to_be_hidden();expect(f.locator('[data-skip]')).to_be_visible()
    f.locator('[name=outcome][value=MOVED]').check();expect(f.get_by_role('button',name='Przełóż zlecenie',exact=True)).to_be_visible()
    f.locator('[name=outcome][value=CANCELLED]').check();expect(f.get_by_role('button',name='Zapisz anulowanie',exact=True)).to_be_visible()
    assert page.request.post(base+'/orders',form={'historical':'true'}).status==403
    # Measured chemistry becomes the missing standard only when asked; the next visit then needs no chemistry decision.
    post('/settings/services/chemicals',{'name':'Środek Lean QA','packageUnit':'l','packageQuantity':'1','packagePrice':'20'})
    page.goto(base+'/settings/services');other=page.locator('.service-card').nth(1).get_attribute('data-service-id');chemical=page.locator('.chemical-card',has_text='Środek Lean QA').get_attribute('data-chemical-id')
    def visit(phone,starts,on=day):return str(post('/orders',{'calendar':'1','token':str(uuid4()),'day':on,'starts':starts,'name':'Chemia QA '+phone,'phone':phone,'address':'Adres QA','customer_type':'PRIVATE','source':'GOOGLE','note':'Ustalenia chemii','qty_'+other:'2','price_'+other:'100'}).json()['id'])
    tomorrow=visit('500005195','18:30',(date.fromisoformat(day)+timedelta(days=1)).isoformat());stale=visit('500005190','18:30');page.goto(base+'/work/'+stale);old=page.locator('#complete-form [name=version]').input_value()
    first=visit('500005191','20:10');page.goto(base+'/work/'+first+'?finish=true');f=page.locator('#complete-form');keep=f.locator('.remember-standard');expect(keep).not_to_be_visible()
    f.locator('[name=chem_0]').select_option('ZERO');expect(keep).to_be_visible()
    f.locator('[name=chem_0]').select_option('MEASURED');f.locator('[name=usage_0_'+chemical+']').fill('50');keep.locator('input').check();fit('chemistry')
    f.get_by_role('button',name='Bez uwag i bez zdjęć',exact=True).click()
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Potwierdź wykonanie i kwotę',exact=True).click()
    # A screen opened before that must not replace the standard, and nothing of its completion may be saved.
    token=page.locator('input[name=_csrf]').first.input_value();r=page.request.post(base+'/day-closeout/'+stale,form={'_csrf':token,'date':day,'version':old,'outcome':'DONE','final_total':'100','note':'Stary ekran QA','chem_0':'MEASURED','actualVersion_0':'0','usage_0_'+chemical:'999','remember_0':'1'})
    assert r.status==400 and 'ma już standard' in r.text(),(r.status,r.text()[:200])
    page.goto(base+'/work/'+stale);expect(page.locator('.visit-meta')).to_contain_text('Zaplanowane');assert page.locator('#complete-form [name=version]').input_value()==old
    page.goto(base+'/work/'+visit('500005192','21:50')+'?finish=true');f=page.locator('#complete-form');expect(f.locator('.remember-standard')).to_have_count(0);expect(f.locator('[name=chem_0] option').first).to_have_text('Automatycznie: standard ze zlecenia')
    # Komputer bez myszy: kursor stoi w polu klienta, szybki Enter czeka na podpowiedzi, Esc chowa tylko je, a nowy numer prowadzi do pustego pola.
    page.set_viewport_size({'width':1366,'height':768});page.goto(base+'/calendar?add=true');f=page.locator('#booking-form');search=f.locator('#customer-search');picks=f.locator('#customer-results button')
    expect(search).to_be_focused();page.keyboard.type('50000519');page.keyboard.press('Enter');expect(picks.first).to_be_focused()
    page.keyboard.press('ArrowDown');expect(picks.nth(1)).to_be_focused();page.keyboard.press('ArrowUp');page.keyboard.press('ArrowUp');expect(search).to_be_focused()
    page.keyboard.press('Escape');expect(f.locator('#customer-results')).to_be_hidden();expect(page.locator('#booking-editor')).to_have_js_property('open',True)
    search.fill('799000111');page.keyboard.press('Enter');expect(f.locator('[name=name]')).to_be_focused();expect(f.locator('[name=phone]')).to_have_value('799000111')
    search.fill('500005190');page.keyboard.press('Enter');expect(picks.first).to_be_focused();page.keyboard.press('Enter');expect(f.locator('[name=note]')).to_be_focused();expect(f.locator('#selected-customer')).to_be_visible()
    # Usługi: nazwa, Enter, ilość, Enter. Enter nie wysyła zlecenia, nawet gdy reszta jest już wypełniona.
    page.keyboard.type('Ustalenia z klawiatury');assert f.evaluate('e=>[...e.elements].filter(x=>!x.validity.valid).length')==0
    pick=f.locator('.service-search input');wanted=f.locator('.service-line strong').first.text_content();pick.fill(wanted);page.keyboard.press('Enter');amount=f.locator('.service-line:not([hidden]) input').first
    expect(amount).to_be_focused();expect(amount).to_have_value('1');page.keyboard.type('3');expect(amount).to_have_value('3');page.keyboard.press('Enter');expect(pick).to_be_focused();expect(pick).to_have_value('')
    expect(f.locator('#booking-selected-count')).to_have_text('1');page.keyboard.press('Enter');page.wait_for_timeout(300);expect(page.locator('#booking-editor')).to_have_js_property('open',True);assert '/calendar' in page.url
    # Kwota z przecinkiem zostaje kwotą także w przeglądarce po angielsku, a kółko myszy przewija stronę i niczego nie zmienia.
    price=f.locator('.agreed-price').first;price.click();page.keyboard.press('Control+a');page.keyboard.type('49,90');expect(price).to_have_value('49.90');page.keyboard.press('ArrowDown');expect(price).to_have_value('49.90')
    note=f.locator('[name=note]');note.fill('1.240,50 zł');page.keyboard.press('Control+a');page.keyboard.press('Control+x');price.focus();page.keyboard.press('Control+a');page.keyboard.press('Control+v');expect(price).to_have_value('1240.50')
    price.hover();top=price.bounding_box()['y']
    for _ in range(3):page.mouse.wheel(0,20);page.wait_for_timeout(150);expect(price).to_have_value('1240.50')
    assert price.bounding_box()['y']<top,'Kółko nad kwotą powinno przewijać okno'
    # Wyszukiwarka: strzałki chodzą po wynikach, Enter otwiera jedynego klienta, lista klientów na komputerze od razu przyjmuje pisanie.
    page.goto(base+'/search');field=page.locator('#crm-search');page.keyboard.type('50000519');found=page.locator('a.context-result');expect(found.nth(1)).to_be_visible()
    page.keyboard.press('ArrowDown');expect(found.first).to_be_focused();page.keyboard.press('ArrowDown');expect(found.nth(1)).to_be_focused();page.keyboard.press('ArrowUp');page.keyboard.press('ArrowUp');expect(field).to_be_focused()
    page.goto(base+'/customers');expect(page.locator('#customer-query')).to_be_focused();page.keyboard.type('500005190');expect(page.locator('a.customer-open')).to_have_count(1)
    page.keyboard.press('Enter');page.wait_for_url(re.compile(r'/customers/\d+$'))
    # „+ Klient” i „+ Tankowanie” na komputerze od razu przyjmują pisanie, na telefonie klawiatura się nie wysuwa.
    # Wolno wczytany skrypt: przeglądarka zdejmuje wtedy kursor dopiero po przeczytaniu całej strony.
    slow='**/js/tycoon*.js';page.route(slow,lambda route:(sleep(.2),route.continue_()))
    for width,places in ((1366,(('/customers#new-customer-card','[name=name]'),('/fuel#purchase-form','[name=meter]'),('/settings/services#new-chemical','[name=name]'),('/orders#new-order','#customer-search'))),(390,(('/customers#new-customer-card','summary'),('/fuel#purchase-form',None)))):
        page.set_viewport_size({'width':width,'height':844})
        for path,field in places:
            page.goto('about:blank');page.goto(base+path);box=page.locator('#'+path.split('#')[1]);expect(box.locator(field).first if field else box).to_be_focused();page.wait_for_timeout(150);expect(box.locator(field).first if field else box).to_be_focused()
    page.unroute(slow)
    # Święta: kalendarz pokazuje nazwę, formularz uprzedza, a dzień otwiera dopiero wybranie obszarów.
    page.set_viewport_size({'width':1366,'height':844});page.goto(base+'/calendar?month=2027-05');expect(page.locator('.calendar-day.is-holiday')).to_have_count(4)
    page.goto(base+'/calendar?day=2027-05-27');day=page.locator('[data-calendar-day="2027-05-27"]');expect(page.locator('#agenda-areas')).to_have_text('Boże Ciało')
    page.locator('#edit-day-areas').click();expect(page.locator('#area-source')).to_contain_text('Boże Ciało. W święta klienci nie widzą terminów online.')
    page.locator('.area-option:visible').first.click();page.locator('#save-areas').click();expect(day).to_have_attribute('data-schedule-source','Ustawiono indywidualnie');expect(day.locator('.area-chip')).to_have_count(2)
    page.goto(base+'/calendar?day=2027-05-27&add=true');hint=page.locator('#booking-hours p');expect(hint).to_have_text(re.compile(r'^Czwartek, 27 maja( 2027)?\. Boże Ciało, dzień ustawowo wolny od pracy\. Nie masz tego dnia wizyt\.$'))
    # Pomyłka w roku ma się rzucać w oczy, bo taka wizyta zniknęłaby z oczu na lata.
    for typed,shown in (('2062-06-15','Czwartek, 15 czerwca 2062. '),('2024-02-29','Czwartek, 29 lutego 2024, ten dzień już minął. ')):
        page.locator('[name=day]:visible').fill(typed);expect(hint).to_contain_text(shown)
    # Potwierdzenie wizyty: jeden przycisk na karcie i w oknie kalendarza, na telefonie SMS z tą samą treścią, który wysyła właściciel.
    page.goto(base+'/work/'+tomorrow);confirm=page.locator('.visit-message');expect(confirm.locator('a')).to_be_hidden();confirm.get_by_role('button',name='Kopiuj potwierdzenie').click()
    expect(confirm.locator('[role=status]')).to_contain_text('wizytę NClean.\nTermin: ');expect(confirm.locator('[role=status]')).to_contain_text(', godz. 18:30\n')
    assert confirm.locator('a').get_attribute('href').startswith('sms:+48500005195?&body=Dzie%C5%84%20dobry%21%20Potwierdzam%20')
    # Ten sam przycisk czeka przy zleceniu zaraz po zapisaniu.
    later=(date.today()+timedelta(days=45)).isoformat();page.goto(base+'/calendar?day='+later+'&add=true');f=page.locator('#booking-form');f.locator('[data-category-choice="1"]').click();f.locator('[name=qty_2]').fill('1')
    for field,value in (('name','Potwierdzenie QA'),('phone','500005193'),('address','Adres QA 5'),('starts','10:00'),('note','Ustalenia QA')):f.locator('[name='+field+']').fill(value)
    with page.expect_navigation(wait_until='load'):f.get_by_role('button',name='Zapisz zlecenie',exact=True).click()
    fresh=page.locator('#agenda-orders .visit-message');expect(fresh).to_have_count(1);fresh.get_by_role('button',name='Kopiuj potwierdzenie').click();expect(fresh.locator('[role=status]')).to_contain_text('Adres: Adres QA 5\n')
    # Plan przyszłego dnia ma przypomnienie przy każdej wizycie, bez otwierania zleceń.
    page.goto(base+'/today?date='+later);expect(page.locator('.today-order .visit-message')).to_have_count(1);fit('reminders');page.set_viewport_size({'width':1366,'height':844})
    # Urlop: jedno okno zamyka wszystkie dni do wybranej daty, a przywrócenie planu otwiera je z powrotem.
    page.goto(base+'/calendar?day=2027-08-02');page.locator('#edit-day-areas').click();page.locator('#clear-areas').click();page.locator('#area-until').fill('2027-08-13');expect(page.locator('#save-areas')).to_have_text('Zapisz dla 12 dni')
    page.locator('#save-areas').click();expect(page.locator('.calendar-day .closed-chip')).to_have_count(12)
    page.locator('#edit-day-areas').click();page.locator('#area-until').fill('2027-08-13');page.get_by_role('button',name='Przywróć plan dla 12 dni').click();expect(page.locator('.calendar-day .closed-chip')).to_have_count(0)
    # Klawisz Tab: to, na czym stoi kursor, nie chowa się pod przyklejonym paskiem z zapisem.
    covered="""()=>{const n=document.activeElement,bar=document.querySelector('main :is(.quick-fuel-footer,.review-save,.booking-submit)');if(!bar||bar.contains(n)||n===document.body)return '';
      const a=(['checkbox','radio','file'].includes(n.type)&&n.closest('label')||n).getBoundingClientRect(),b=bar.getBoundingClientRect();const low=n.tagName==='TEXTAREA'?a.top+40:a.bottom;return a.height&&low>b.top+3&&a.top<b.bottom&&a.left<b.right&&a.right>b.left?(n.name||n.innerText||n.tagName)+' '+Math.round(low-b.top)+' px':''}"""
    for width,height in ((1366,700),(390,664)):
        page.set_viewport_size({'width':width,'height':height})
        for path in ('/fuel#purchase-form','/orders#new-order','/work/'+stale):
            page.goto(base+path);page.wait_for_load_state('networkidle');page.evaluate("document.querySelectorAll('main details').forEach(d=>d.open=true)");hidden=set()
            for _ in range(45):
                page.keyboard.press('Tab')
                if page.evaluate(covered):page.wait_for_timeout(300)  # Safari przewija do pola chwilę później
                hidden.add(page.evaluate(covered))
            assert hidden=={''},(width,path,hidden)
    page.set_viewport_size({'width':390,'height':844})
    # Karta zostawiona na noc: rano pokazuje nowy dzień, ale nie rusza wpisanych pól. Zegar programu, który został w tyle, daje ostrzeżenie.
    night="(()=>{const real=Date.now;window.old=true;Date.now=()=>real()+864e5;document.dispatchEvent(new Event('visibilitychange'))})()"
    def renewed():
        for _ in range(50):
            try:
                if not page.evaluate('!!window.old'):return True
            except Error:pass  # strona właśnie się zmienia
            page.wait_for_timeout(100)
        return False
    for path in ('/today','/fuel','/calendar'):
        page.goto(base+path);page.wait_for_load_state('networkidle');page.evaluate(night);assert renewed(),path;page.wait_for_load_state('networkidle');expect(page.locator('#new-day')).to_have_count(0)
    page.goto(base+'/today');page.wait_for_load_state('networkidle');page.context.set_offline(True);page.evaluate(night);expect(page.locator('#new-day')).to_contain_text('poprzedniego dnia');assert page.evaluate('!!window.old')
    page.context.set_offline(False);page.evaluate("document.dispatchEvent(new Event('visibilitychange'))");assert renewed();page.wait_for_load_state('networkidle')
    page.goto(base+'/customers#new-customer-card');typed=page.locator('#new-customer-card [name=name]');typed.fill('Nocny szkic');page.evaluate(night);expect(page.locator('#new-day')).to_contain_text('nowy dzień');page.wait_for_timeout(300);expect(typed).to_have_value('Nocny szkic');typed.fill('');page.evaluate("NcleanDrafts.saved(document.querySelector('#new-customer-card form'))")
    def late(route):answer=route.fetch();route.fulfill(response=answer,headers={**answer.headers,'date':format_datetime(datetime.now(timezone.utc)-timedelta(hours=8),usegmt=True)})
    page.route('**/api/v1/notifications',late);page.goto(base+'/today');expect(page.locator('#clock-difference')).to_contain_text('8 godz.');page.unroute('**/api/v1/notifications')
    page.goto(base+'/today');assert 'Płatności rozliczysz osobno' not in page.locator('main').inner_text()
    print('PASS lean workflow: next visit/call/navigation, explicit finish and return, finished history, direct client edit with retained errors, customer notes and chosen snippets, repeat return, history series with preserved date/new token, lost-response conflict/exact retry, final price and unknown time, 20 responsive views, CSRF and contextual action labels.',flush=True)
