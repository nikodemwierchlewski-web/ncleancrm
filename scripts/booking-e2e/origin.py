"""Source of an inquiry, from the first page to the CRM report. Disposable local Stage7hIT CMS and demo7h CRM only."""
import os
import re
from playwright.sync_api import sync_playwright

base = 'http://127.0.0.1:19004'
field = 'form.contactForm [name=origin]'


def context(browser):
    c = browser.new_context(viewport=dict(width=390, height=850), service_workers='block')
    c.route('**/*', lambda r: r.continue_() if r.request.url.startswith(base + '/') else r.abort())
    c.set_default_timeout(15000)
    return c


def origin(browser, path, referer=None):
    c = context(browser)
    p = c.new_page()
    p.goto(base + path, referer=referer)
    value = p.locator(field).input_value()
    c.close()
    return value


def website(browser):
    google = 'https://www.google.com/'
    for path, referer, expected in [
        ('/', google, 'GOOGLE_SEO~/'),
        ('/?gclid=test', google, 'GOOGLE_ADS~/'),
        ('/?utm_source=google&utm_medium=cpc', None, 'GOOGLE_ADS~/'),
        ('/?utm_source=google&utm_medium=mapy', google, 'GOOGLE_MAPS~/'),
        ('/', 'https://maps.google.com/', 'GOOGLE_MAPS~/'),
        ('/', 'https://www.bing.com/', 'SEARCH~/'),
        ('/', 'https://l.facebook.com/', 'META~/'),
        ('/?fbclid=test', None, 'META~/'),
        ('/', 'https://mail.google.com/', 'WEBSITE~/'),
        ('/', 'https://google.example.invalid/', 'WEBSITE~/'),
        ('/', None, 'DIRECT~/'),
        ('/?_z=%3Cscript%3E', None, 'DIRECT~/'),
    ]:
        found = origin(browser, path, referer)
        assert found == expected, (path, referer, found, expected)
    print('PASS website recognises 12 kinds of entry')


def contact(browser):
    c = context(browser)
    p = c.new_page()
    p.goto(base + '/blog', referer='https://www.google.com/')
    p.click('.menuButton')
    link = p.locator('#menu').get_by_role('link', name='Kontakt')
    href = link.get_attribute('href')
    link.click()
    p.wait_for_url(base + '/#Kontakt')
    assert p.locator(field).input_value() == 'GOOGLE_SEO~/blog'
    p.reload()
    assert p.locator(field).input_value() == 'GOOGLE_SEO~/blog'
    p.go_back()
    assert p.locator('#menu a', has_text='Kontakt').get_attribute('href') == href
    # The quote window opens on the same page and the browser's back button closes it.
    sheet = p.locator('dialog.sheet')
    p.click('.bar .btn')
    sheet.locator('[name=telephone]').wait_for()
    p.go_back()
    sheet.wait_for(state='hidden')
    assert p.url == base + '/blog', p.url
    p.click('.bar .btn')
    assert p.evaluate('localStorage.length + sessionStorage.length') == 0
    assert not [x for x in c.cookies() if 'GOOGLE' in x['value']]
    sheet.locator('[name=telephone]').fill('600000301')
    sheet.locator('[name=name]').fill('Ola Blog')
    sheet.locator('button[type=submit]').click()
    sheet.locator('[role=status]', has_text='Zapytanie wysłane').wait_for()
    assert p.url == base + '/blog', p.url
    c.close()
    print('PASS source survives links, reload and the quote window without cookies or browser storage')


def phone(browser):
    c = context(browser)
    p = c.new_page()
    sent = []
    p.on('request', lambda r: sent.append(r.post_data) if r.url.endswith('/rezerwacja/telefon') else None)
    p.goto(base + '/blog?gclid=test')
    p.locator('.navPhone').first.click()
    p.locator('.navPhone').first.click()
    p.wait_for_timeout(300)
    p.reload()
    p.locator('.navPhone').first.click()
    p.wait_for_timeout(300)
    assert sent == ['_z=GOOGLE_ADS%7E%2Fblog'], sent
    c.close()
    print('PASS phone click counts once per page')


def calendar(browser):
    c = context(browser)
    p = c.new_page()
    p.goto(base + '/?gclid=test')
    p.click('#zgoda [data-zgoda=nie]')
    p.locator('#nc-termin').scroll_into_view_if_needed()
    p.wait_for_selector('#nc-picker:not([hidden])')
    p.select_option('#nc-picker [name=service]', '3')
    p.click('.nc-areas [data-area="1"]')
    p.get_by_text('Wybierz godzinę rozpoczęcia').wait_for()
    p.locator('[data-times] a').first.wait_for()
    p.locator('[data-times] a').first.click()
    p.wait_for_selector('#terminy')
    # Checking hours again must keep the source. The chosen service is folded into one line.
    p.click('.choice > summary')
    p.click('form[method=get] button')
    p.wait_for_selector('#terminy')
    assert p.locator('#terminy [name=_z]').input_value() == 'GOOGLE_ADS~/'
    p.check('#terminy [value=ask]')
    for name, value in dict(name='Ewa Reklama', phone='600000302', address='Testowa 3').items():
        p.fill(f'#terminy [name={name}]', value)
    p.locator('#terminy button').last.click()
    p.wait_for_url('**/rezerwacja?sent=1')
    c.close()
    print('PASS calendar keeps the source')


def owner(browser):
    c = context(browser)
    p = c.new_page()
    p.goto(base + '/crm/login')
    p.fill('[name=username]', os.environ.get('TEST_LOGIN', 'podglad'))
    p.fill('[name=password]', os.environ['TEST_PASSWORD'])
    p.click('form button')
    p.wait_for_url('**/crm/today')
    for _ in range(10):
        p.goto(base + '/crm/online')
        if p.locator('.inquiry', has_text='Ola Blog').count():
            break
        p.wait_for_timeout(1000)
    assert 'Google, wyszukiwarka · wejście: /blog' in p.locator('.inquiry', has_text='Ola Blog').inner_text()
    p.locator('article.request', has_text='Ewa Reklama').get_by_role('link', name='Ustal termin').click()
    card = p.locator('article.request.is-open')
    assert 'Skąd przyszło · Reklama Google · wejście: Strona główna' in card.inner_text()
    form = card.locator('form.accept')
    assert form.locator('[name=source]').input_value() == 'GOOGLE_ADS'
    form.locator('[name=time]').select_option(index=1)
    form.locator('button.primary').click()
    p.wait_for_url('**/crm/work/*')
    p.goto(base + '/crm/online/results')
    first = p.locator('details.sales-ranking').first
    assert first.get_attribute('open') is not None
    row = first.locator('li', has_text='Reklama Google').inner_text()
    assert re.search(r'Zgłoszenia · 1 · Przyjęte · 1 \(100,0%\)', row), row
    p.locator('details.sales-ranking summary', has_text='Strona wejścia').click()
    assert p.locator('details.sales-ranking li', has_text='/blog').first.is_visible()
    assert p.evaluate('document.documentElement.scrollWidth <= innerWidth')
    assert 'Kliknięcia numeru · 1' in p.locator('main').inner_text()
    if os.getenv('SHOT'):
        p.screenshot(path=os.environ['SHOT'], full_page=True)
    p.goto(base + '/crm/customers')
    p.get_by_text('Ewa Reklama').first.click()
    p.wait_for_load_state()
    assert 'Reklama Google' in p.locator('main').inner_text()
    c.close()
    print('PASS source in the inbox, the new customer card and the sales report')


with sync_playwright() as pw:
    b = pw.chromium.launch(executable_path=os.getenv('CHROMIUM', '/usr/bin/chromium'), args=['--no-sandbox'])
    website(b)
    contact(b)
    phone(b)
    calendar(b)
    owner(b)
    b.close()
