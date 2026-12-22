"""Lean workflow regression on the disposable real CRM, never the owner's installation."""
from datetime import date,timedelta
from urllib.parse import parse_qs,urlparse
from uuid import uuid4
from playwright.sync_api import expect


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
    next_visit.get_by_role('link',name='Zakończ',exact=True).click()
    f=page.locator('#complete-form');expect(f.locator('[name=outcome][value=DONE]')).to_be_checked()
    expect(f.locator('[name=final_total]')).to_have_value('150.00')
    f.locator('[name=final_total]').fill('175');f.locator('[name=no_notes]').check();fit('finish')
    f.get_by_role('button',name='Potwierdź wykonanie i kwotę',exact=True).click();page.wait_for_url('**/today?date=**')
    expect(page.locator('.next-visit')).to_have_attribute('data-today-order',ids[3])
    expect(page.locator('[data-today-revenue]')).to_contain_text('475,00')
    # Add from Today, reuse a client's permanent notes only after an explicit click.
    page.get_by_role('link',name='+ Zlecenie',exact=True).click();f=page.locator('#booking-form')
    cat=f.locator('.service-line:has([name=qty_'+sid+'])').get_attribute('data-category');f.locator('[data-category-choice="'+cat+'"]').click();f.locator('[name=qty_'+sid+']').fill('1')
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
    # Open the chosen profile directly, preserve rejected input, then save back to it.
    page.goto(base+'/customers/'+str(person['id']));page.get_by_role('link',name='Edytuj kartotekę',exact=True).click()
    assert urlparse(page.url).path.endswith('/customers/'+str(person['id'])+'/edit')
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
    expect(page.locator('main')).to_contain_text('Zapłacono · 80.00 zł')
    expect(page.locator('#complete-form [name=minutes]')).to_have_value('')
    # Context-sensitive save language, including the undecided case.
    page.goto(base+'/work/'+ids[4]);f=page.locator('#complete-form');expect(f.get_by_role('button',name='Zapisz status',exact=True)).to_be_visible()
    f.locator('[name=outcome][value=MOVED]').check();expect(f.get_by_role('button',name='Przełóż zlecenie',exact=True)).to_be_visible()
    f.locator('[name=outcome][value=CANCELLED]').check();expect(f.get_by_role('button',name='Zapisz anulowanie',exact=True)).to_be_visible()
    assert page.request.post(base+'/orders',form={'historical':'true'}).status==403
    page.goto(base+'/today');assert 'Płatności rozliczysz osobno' not in page.locator('main').inner_text()
    print('PASS lean workflow: next visit/call/navigation, explicit finish and return, finished history, direct client edit with retained errors, customer notes and chosen snippets, repeat return, history series with preserved date/new token, lost-response conflict/exact retry, final price and unknown time, 20 responsive views, CSRF and contextual action labels.',flush=True)
