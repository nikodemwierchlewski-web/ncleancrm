"""Run after contact.py verify against disposable data only."""
import os
from playwright.sync_api import sync_playwright, expect

base = 'http://127.0.0.1:19004'


def hours(p):
    for end, message in [('08:00', 'Sprawdź godziny'), ('17:00', 'Zapisano godziny')]:
        form = p.locator('form[action$="/hours"]')
        form.locator('xpath=..').locator('summary').first.click()
        form.locator('[name=to1]').fill(end)
        form.locator('button').click()
        expect(p.locator('.inbox-notice p').filter(has_text=message)).to_be_visible()
        expect(form.locator('[name=to1]')).to_have_value('17:00')
    print('PASS invalid and valid hours, feedback and persisted value')


def save(p, qty):
    form = p.locator('form[data-quote]')
    form.locator('[name=amount_3]').fill(qty)
    count = form.locator('.quote-line').count()
    assert count >= 17, count
    search = form.locator('.quote-search input')
    search.fill('zzz-no-match')
    expect(form.locator('.quote-line:visible')).to_have_count(1)
    expect(form.locator('[name=amount_3]')).to_be_visible()
    search.fill('')
    expect(form.locator('.quote-line:visible')).to_have_count(count)
    assert form.locator('.quote-summary button').evaluate('''button=>{
        const r=button.getBoundingClientRect();
        return button.contains(document.elementFromPoint(r.x+r.width/2,r.y+r.height/2));
    }''')
    with p.expect_response(lambda r:r.request.method=='POST' and r.url.endswith('/quote')) as result:
        form.locator('.quote-summary button').click()
    response = result.value
    assert response.status == 204, response.status
    assert response.request.headers['content-type'].startswith('application/x-www-form-urlencoded')
    p.wait_for_url(base + response.headers['location'])
    expect(p.locator('article:target .inbox-notice')).to_contain_text('Zapisano wycenę')
    print('PASS saved', count, 'services, returned to',p.url.split('#')[-1])


def quotes(p):
    p.locator('.inquiry a[href$="/quote"]').first.click()
    p.select_option('[name=area]', '1')
    save(p, '2')
    card = p.locator('article:target')
    # Only the district was known. The address comes before the hour and keeps the quote.
    expect(card.locator('form.accept')).to_have_count(0)
    place = card.locator('form[data-located]')
    place.locator('[name=address]').fill('Testowa 11')
    place.get_by_role('button', name='Zapisz miejsce').click()
    expect(card.locator('.inbox-notice')).to_contain_text('Zapisano miejsce wizyty')
    expect(card.locator('form.accept')).to_be_visible()
    edit = card.locator('a[href$="/quote"]')
    edit.click()
    stale = p.context.new_page()
    stale.goto(p.url)
    save(p, '3')
    stale.locator('[name=amount_3]').fill('4')
    stale.locator('.quote-summary button').click()
    expect(stale.locator('.session-form-error')).to_contain_text('zmieniło')
    expect(stale.locator('[name=amount_3]')).to_have_value('4')
    stale.close()
    day = card.locator('select:not([name])')
    day.select_option(index=day.locator('option').count()-1)
    time = card.locator('[name=time]')
    expect(time).to_have_value('')
    time.select_option(index=1)
    assert time.input_value().startswith(day.input_value())
    pick = card.locator('[data-route-time]').first
    pick.click()
    expect(time).to_have_value(pick.get_attribute('data-route-time'))
    assert day.input_value()==time.input_value()[:10]
    edit.click()
    assert float(p.input_value('[name=amount_3]'))==3
    print('PASS stale quote rejected, draft retained, final day and suggested slot')


with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'), args=['--no-sandbox'])
    context = browser.new_context(viewport=dict(width=390,height=850), service_workers='block')
    context.route('**/*',lambda route:route.continue_() if route.request.url.startswith(base+'/') else route.abort())
    context.set_default_timeout(15000)
    expect.set_options(timeout=12000)
    p = context.new_page()
    p.goto(base+'/crm/login')
    p.fill('[name=username]',os.getenv('TEST_LOGIN','podglad'))
    p.fill('[name=password]',os.environ['TEST_PASSWORD'])
    p.click('form button')
    p.wait_for_url('**/crm/today')
    p.goto(base+'/crm/online')
    hours(p)
    quotes(p)
    browser.close()
