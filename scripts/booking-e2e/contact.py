"""Use only the disposable local Stage7hIT CMS and demo7h CRM."""
import os
import sys
from playwright.sync_api import sync_playwright

base = 'http://127.0.0.1:19004'
message = 'Ile kosztuje pranie 2 foteli? <b>Wrocław</b>'


def submit(page, offline=False):
    page.goto(base + '/')
    page.click('#zgoda [data-zgoda=nie]')
    form = page.locator('form[action="/send-email"]')
    form.locator('[name=name]').fill('Biuro 2')
    form.locator('.moreFields > summary').click()
    form.locator('[name=email]').fill('biuro@example.invalid')
    form.locator('[name=telephone]').fill('+48 600 000 111')
    form.locator('[name=message]').fill(message)
    form.locator('button[type=submit]').click()
    if offline:
        page.locator('#Kontakt [role=alert]').wait_for()
        assert form.locator('[name=message]').input_value() == message
    else:
        page.locator('#Kontakt [role=status]').wait_for()
    data = dict(name='Test API', email='api@example.invalid', telephone='600000222',
                offer='Inne zapytanie', message='Kanapa 3-osobowa.')
    assert page.request.post(base+'/mail/api/nclean-send-email', data=data).status == (503 if offline else 200)
    print('PASS storage failure, draft retained and API unavailable' if offline else 'PASS contact form and JSON accepted without SMTP or CRM')


def verify(page):
    page.goto(base+'/crm/login')
    page.fill('[name=username]', os.environ.get('TEST_LOGIN', 'podglad'))
    page.fill('[name=password]', os.environ['TEST_PASSWORD'])
    page.click('form button')
    page.wait_for_url('**/crm/today')
    page.goto(base+'/crm/online')
    cards = page.locator('.inquiry')
    assert cards.count() == 2, cards.count()
    card = cards.filter(has_text='Biuro 2')
    assert card.locator('.inquiry-body').inner_text() == message
    assert card.locator('.inquiry-body b').count() == 0
    assert card.locator('[href="tel:+48600000111"]').count() == 1
    assert card.locator('[href="mailto:biuro@example.invalid"]').count() == 1
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    menu = card.locator('summary', has_text='zmiana statusu')
    menu.click()
    card.locator('[value=AWAITING_REPLY]').click()
    card.locator('.inquiry-meta', has_text='Czekam na odpowiedź').wait_for()
    menu.click()
    card.locator('[value=CLOSED]').click()
    page.get_by_text('Zapytanie przeniesiono do archiwum.',exact=True).wait_for()
    assert cards.count() == 1
    page.get_by_text('Archiwum', exact=True).click()
    card.locator('[value=WAITING]').click()
    card.locator('.inquiry-meta', has_text='Nowe').wait_for()
    assert cards.count() == 2
    print('PASS private inbox, escaping, links, mobile width, waiting, archive and reopen')


with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'), args=['--no-sandbox'])
    p = browser.new_page(viewport=dict(width=390, height=850), service_workers='block')
    p.route('**/*', lambda route: route.continue_() if route.request.url.startswith(base+'/') else route.abort())
    p.set_default_timeout(8000)
    {'submit': submit, 'verify': verify, 'offline': lambda page: submit(page, True)}[sys.argv[1]](p)
    browser.close()
