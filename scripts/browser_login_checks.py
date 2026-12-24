"""Logowanie na telefonie: zapamiętane urządzenie, zapis po przerwie i wylogowanie wszystkich urządzeń."""
import time
import uuid
from urllib.parse import urlsplit
from playwright.sync_api import expect


def verify_login(browser, base, owner, password, output):
    def fill(page):
        page.locator('[name=username]').fill(owner)
        page.locator('[name=password]').fill(password)

    def device(keep):
        context = browser.new_context(viewport={'width': 360, 'height': 780})
        page = context.new_page()
        page.goto(base + '/login')
        fill(page)
        box = page.get_by_role('checkbox', name='Nie wylogowuj mnie na tym urządzeniu przez 30 dni')
        expect(box).not_to_be_checked()
        if keep:
            box.check()
        peek = page.get_by_role('checkbox', name='Pokaż hasło')
        for shown, kind in ((True, 'text'), (False, 'password')):
            peek.set_checked(shown)
            expect(page.locator('[name=password]')).to_have_attribute('type', kind)
        peek.check()  # Wysłanie samo chowa hasło, żeby przeglądarka mogła je zapamiętać.
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        page.screenshot(path=str(output / 'login-360.png'))
        page.get_by_role('button', name='Zaloguj się', exact=True).click()
        page.wait_for_url('**/today')
        return context, page

    def names(context):
        return {cookie['name'] for cookie in context.cookies()}

    # Na własnym komputerze login wpisuje się sam, a po złym haśle widać drogę do nowego.
    context = browser.new_context(viewport={'width': 360, 'height': 780})
    page = context.new_page()
    page.goto(base + '/login')
    expect(page.locator('[name=username]')).to_have_value(owner)
    expect(page.locator('[name=password]')).to_be_focused()
    page.keyboard.type('zle-haslo-qa')
    page.keyboard.press('Enter')
    expect(page.locator('main [role=alert]')).to_contain_text('-Action Password')
    assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
    page.screenshot(path=str(output / 'login-error-360.png'))
    context.close()

    def long_break(context):
        """Na serwerze sesja kończy się po 30 minutach; tu znika samo jej ciasteczko."""
        context.clear_cookies(name='NCLEAN_CRM_SESSION')

    def closing_time(page, hour):
        """Zwykły formularz wysyłany przez samą przeglądarkę."""
        page.goto(base + '/online')
        page.locator('#online-hours').evaluate('details=>details.open=true')
        field = page.locator('#online-hours [name=to1]')
        field.fill(hour)
        return field, page.get_by_role('button', name='Zapisz godziny', exact=True)

    # Bez zaznaczenia pola wszystko działa jak dawniej: po przerwie trzeba podać hasło, a wpisane dane zostają.
    context, page = device(False)
    asked = []
    page.on('dialog', lambda dialog: (asked.append(dialog.type), dialog.dismiss()))
    assert 'NCLEAN_CRM_DEVICE' not in names(context)
    _, save = closing_time(page, '17:10')
    save.click()
    expect(page.get_by_role('status').filter(has_text='godziny')).to_be_visible()
    assert not asked, 'Zapis nie może pytać o opuszczenie strony: %s' % asked
    field, save = closing_time(page, '17:20')
    long_break(context)
    save.click()
    expect(page.locator('#session-recovery')).to_be_visible()
    expect(field).to_have_value('17:20')
    context.close()
    context, page = device(False)
    page.goto(base + '/logout')
    long_break(context)
    page.get_by_role('button', name='Wyloguj się', exact=True).click()
    expect(page).to_have_url(base + '/login')
    # Strona logowania zostawiona na dłużej niż sesja.
    context.clear_cookies()
    fill(page)
    page.locator('[name=password]').press('Enter')
    expect(page).to_have_url(base + '/today')
    context.close()

    phone, page = device(True)
    kept = next(cookie for cookie in phone.cookies() if cookie['name'] == 'NCLEAN_CRM_DEVICE')
    assert kept['httpOnly'] and kept['sameSite'] == 'Strict' and kept['path'] == (urlsplit(base).path or '/'), kept
    assert 29 * 86400 < kept['expires'] - time.time() <= 30 * 86400 + 60, kept
    title = 'Wpis po przerwie ' + uuid.uuid4().hex[:6]
    page.goto(base + '/notes')
    page.locator('[data-note-new]').click()
    form = page.locator('#note-form')
    form.locator('[name=title]').fill(title)
    long_break(phone)
    form.get_by_role('button', name='Zapisz', exact=True).click()
    expect(page.locator('#note-editor')).not_to_be_visible()
    expect(page.locator('.memo-card').filter(has_text=title)).to_have_count(1)
    expect(page.locator('#session-recovery')).to_have_count(0)
    _, save = closing_time(page, '17:30')
    long_break(phone)
    save.click()
    expect(page.get_by_role('status').filter(has_text='godziny')).to_be_visible()
    page.goto(base + '/online')
    expect(page.locator('#online-hours [name=to1]')).to_have_value('17:30')
    for shown, opened in (('/customers', '/customers'), ('/login', '/today')):
        long_break(phone)
        page.goto(base + shown)
        expect(page).to_have_url(base + opened)

    # Zgubiony telefon: jedno kliknięcie kończy pracę na wszystkich urządzeniach, także na otwartych stronach.
    other, second = device(True)
    page.goto(base + '/settings')
    page.get_by_text('Zalogowane urządzenia', exact=True).click()
    page.get_by_role('button', name='Wyloguj wszystkie urządzenia', exact=True).click()
    expect(page).to_have_url(base + '/login?logout')
    for context, shown in ((phone, page), (other, second)):
        shown.goto(base + '/today')
        expect(shown).to_have_url(base + '/login')
        context.close()

    # Wylogowanie po przerwie musi skasować także zapamiętanie.
    context, page = device(True)
    page.goto(base + '/logout')
    long_break(context)
    page.get_by_role('button', name='Wyloguj się', exact=True).click()
    expect(page).to_have_url(base + '/login?logout')
    assert 'NCLEAN_CRM_DEVICE' not in names(context)
    context.close()
    print('PASS login: optional 30-day device, saves after a break, old login page, logout here and everywhere.', flush=True)
