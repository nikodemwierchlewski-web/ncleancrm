"""Google loads only after consent. Disposable local CMS and CRM only, Google is replaced by a stub."""
import os
from playwright.sync_api import sync_playwright

base = 'http://127.0.0.1:19004'
STUB = "document.cookie='_gcl_au=test; path=/';window.stub=(window.stub||0)+1"


def visit(browser, width=390):
    c = browser.new_context(viewport=dict(width=width, height=844), service_workers='block')
    outside = []

    def route(r):
        if r.request.url.startswith(base + '/'):
            return r.continue_()
        outside.append(r.request.url)
        if 'googletagmanager.com/gtm.js' in r.request.url:
            return r.fulfill(content_type='text/javascript', body=STUB)
        r.abort()

    c.route('**/*', route)
    c.set_default_timeout(10000)
    p = c.new_page()
    p.on('pageerror', lambda e: errors.append(str(e)))
    return c, p, outside


def events(p):
    return p.evaluate("(window.dataLayer||[]).map(x=>x.event||x[0])")


errors = []
with sync_playwright() as pw:
    b = pw.chromium.launch(executable_path=os.getenv('CHROMIUM', '/usr/bin/chromium'), args=['--no-sandbox'])

    # No answer and refusal: nothing outside, no cookies, asked once.
    c, p, outside = visit(b)
    p.goto(base + '/?gclid=test')
    p.wait_for_timeout(4000)
    assert p.locator('#zgoda').is_visible() and not outside, outside
    yes, no = (p.locator(f'#zgoda [data-zgoda={x}]') for x in ('tak', 'nie'))
    look = "e=>{const s=getComputedStyle(e);return [s.backgroundColor,s.color,s.fontSize,s.fontWeight,e.offsetWidth,e.offsetHeight]}"
    assert yes.evaluate(look) == no.evaluate(look)
    no.click()
    p.mouse.wheel(0, 20000)
    p.goto(base + '/blog')
    p.wait_for_timeout(3500)
    assert p.locator('#zgoda').is_hidden() and not outside, outside
    assert not [x for x in c.cookies() if x['name'].startswith('_g')]
    print('PASS refusal keeps Google away')

    # A changed mind from the footer, then withdrawal.
    settings = p.locator('footer [data-zgoda-ustawienia]')
    settings.click()
    assert p.locator('#zgoda').is_visible() and p.evaluate("document.activeElement.dataset.zgoda") == 'nie'
    yes.click()
    p.wait_for_function('window.stub===1')
    assert events(p)[:2] == ['consent', 'gtm.js'], events(p)
    assert [x for x in c.cookies() if x['name'] == '_gcl_au']
    settings.click()
    with p.expect_navigation():
        no.click()
    p.wait_for_timeout(3500)
    assert p.evaluate('window.stub') is None and not [x for x in c.cookies() if x['name'].startswith('_g')]
    c.close()
    print('PASS consent can be given and withdrawn in the footer')

    # Consent is remembered and a sent form is reported at once.
    c, p, outside = visit(b)
    p.goto(base + '/')
    p.locator('#zgoda [data-zgoda=tak]').click()
    p.wait_for_function('window.stub===1')
    for name, value in dict(telephone='600 000 303', name='Test Zgoda').items():
        p.fill(f'form.contactForm [name={name}]', value)
    p.click('form.contactForm button[type=submit]')
    p.locator('#Kontakt [role=status]').wait_for()
    assert events(p) == ['consent', 'gtm.js', 'nclean_lejek_kontakt', 'nclean_zapytanie'], events(p)
    # The next page waits for nobody's answer and Google starts after the page itself.
    p.goto(base + '/blog')
    assert p.locator('#zgoda').is_hidden() and p.evaluate('window.stub') is None
    p.wait_for_function('window.stub===1')
    p.goto(base + '/')
    # An old answer expires.
    p.evaluate("localStorage.setItem('nclean_zgoda_1','tak:'+(Date.now()-181*864e5))")
    p.reload()
    p.wait_for_timeout(3500)
    assert p.locator('#zgoda').is_visible() and p.evaluate('window.stub') is None
    print('PASS consent is remembered, reported at once and expires')

    # The map is a separate choice.
    p.locator('#zgoda [data-zgoda=nie]').click()
    outside.clear()
    p.locator('[data-mapa]').click()
    p.wait_for_timeout(500)
    assert [x for x in outside if x.startswith('https://www.google.com/maps/embed')], outside
    p.goto(base + '/')
    p.locator('.formNote a').first.click()
    p.wait_for_url('**/polityka-prywatnosci')
    p.locator('main [data-zgoda-ustawienia]').click()
    assert p.locator('#zgoda').is_visible()
    c.close()
    print('PASS map after a click and the policy page')
    b.close()
assert not errors, errors
