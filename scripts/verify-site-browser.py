#!/usr/bin/env python3
"""Strona w przeglądarce: droga klienta do zapytania o wycenę na telefonie i na komputerze.

verify-site-browser.py ADRES [--silnik chromium|webkit] [--serwer ws://127.0.0.1:4477/] [--chromium PLIK]

Strona ma działać lokalnie i mieć wgraną treść (deploy/ops/cms_content.py apply). Test niczego nie zapisuje:
odpowiedź na wysłane zapytanie podstawia sam, a jedyne prawdziwe wysłanie ma zły numer i strona je odrzuca.
Ruch poza lokalny adres jest zablokowany.
"""
import argparse
import json
import re
import sys
import urllib.request

from playwright.sync_api import Error, sync_playwright

parser = argparse.ArgumentParser()
parser.add_argument('adres')
parser.add_argument('--silnik', choices=['chromium', 'webkit'], default='chromium')
parser.add_argument('--serwer')
parser.add_argument('--chromium')
options = parser.parse_args()
BASE = options.adres.rstrip('/')
if not re.fullmatch(r'http://127\.0\.0\.1:\d+', BASE):
    sys.exit('Tylko strona testowa na tym komputerze')

MISSING = '/nie-ma-takiej-strony'
NO_COOKIES = "try { localStorage.setItem('nclean_zgoda_1', 'nie:' + Date.now()); } catch {}"
# Co strona wysyła. Treść formularza z załącznikiem nie w każdej przeglądarce widać z zewnątrz.
WATCH = """window.sentForms = []; { const real = window.fetch; window.fetch = (url, settings) => {
  if (settings?.body instanceof FormData) window.sentForms.push(Object.fromEntries(settings.body));
  return real(url, settings); }; }"""
problems, done = [], 0


def check(ok, text):
    global done
    done += 1
    if not ok:
        problems.append(text)
        print('BŁĄD', text, flush=True)


def pages():
    """Wszystkie adresy z mapy strony, bo to je zna Google."""
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    found = re.findall(r'<loc>https://nclean\.pl([^<]*)</loc>', opener.open(BASE + '/sitemap.xml', timeout=20).read().decode())
    return [path or '/' for path in found] + ['/polityka-prywatnosci', MISSING]


class Screen:
    """Jedno okno przeglądarki: telefon albo komputer."""

    def __init__(self, browser, width, height, consent=False, script=True):
        self.phone, self.width, self.height = width < 700, width, height
        self.name = f'{options.silnik} {width}'
        self.context = browser.new_context(viewport={'width': width, 'height': height}, locale='pl-PL', is_mobile=self.phone,
                                           has_touch=self.phone, java_script_enabled=script, service_workers='block')
        if not consent:
            self.context.add_init_script(NO_COOKIES)
        self.context.add_init_script(WATCH)
        self.outside = []
        self.context.route(lambda url: not url.startswith((BASE, 'data:', 'blob:')), self.block)
        self.page = self.context.new_page()
        self.page.set_default_timeout(10000)
        # Silnik Safari tak opisuje pobieranie przerwane przejściem na inną stronę. To nie jest błąd.
        self.page.on('pageerror', lambda error: 'due to access control checks' in str(error)
                     or check(False, f'{self.name}: błąd skryptu na {self.page.url}: {error}'))

    def block(self, route):
        self.outside.append(route.request.url)
        route.abort()

    def open(self, path):
        return self.page.goto(BASE + path, wait_until='load')

    def check(self, ok, text):
        check(ok, f'{self.name}: {text}')

    def answers(self, *replies):
        """Kolejne odpowiedzi na wysłane zapytanie: (kod, treść)."""
        queue = list(replies)
        self.page.unroute('**/send-email')
        self.page.route('**/send-email', lambda route: (lambda reply: route.fulfill(
            status=reply[0], content_type='application/json', body=json.dumps(reply[1])))(queue.pop(0)))


def every_page(screen, paths):
    for path in paths:
        answer = screen.open(path)
        page = screen.page
        screen.check(answer.status == (404 if path == MISSING else 200), f'{path}: kod {answer.status}')
        state = page.evaluate("""() => ({
            h1: [...document.querySelectorAll('h1')].filter(h => h.checkVisibility()).length,
            phone: Boolean(document.querySelector('a[href="tel:+48696857244"]')),
            quote: [...document.querySelectorAll('a[href*="#Kontakt"]')].some(a => a.textContent.includes('Poproś o wycenę')) })""")
        screen.check(state['h1'] == 1, f'{path}: widocznych nagłówków H1: {state["h1"]}')
        screen.check(state['phone'] and state['quote'], f'{path}: brak telefonu albo prośby o wycenę')
        # Szerokość z rozwiniętymi pytaniami, także na najwęższych telefonach. Telefon pomniejsza za szeroką stronę,
        # więc liczy się szerokość ekranu, a nie innerWidth.
        page.evaluate("document.querySelectorAll('details').forEach(part => { part.open = true; })")
        for width in (320, screen.width) if screen.phone else (screen.width,):
            page.set_viewport_size({'width': width, 'height': screen.height})
            wide = page.evaluate('document.documentElement.scrollWidth')
            screen.check(wide <= width, f'{path}: przy {width} px strona przewija się w bok o {wide - width} px')
        # Ostatnia linijka stopki nie może zostać na stałe pod dolnym paskiem.
        page.evaluate("scrollTo({ top: document.body.scrollHeight, behavior: 'instant' })")
        covered = page.evaluate("""() => { const bar = document.querySelector('.bar'), last = [...document.querySelectorAll('footer a')].at(-1);
            return Boolean(bar?.checkVisibility() && last.getBoundingClientRect().bottom > innerHeight - bar.offsetHeight); }""")
        screen.check(not covered, f'{path}: dolny pasek zasłania koniec stopki')


def quote_window(screen):
    page = screen.page
    screen.open('/')
    tile = page.locator('.tile').first
    price = re.search(r'\d+', tile.inner_text()).group()
    tile.click()
    sheet = page.locator('dialog.sheet')
    sheet.locator('.priceRow.picked').first.wait_for()
    total = sheet.locator('[data-suma] output')
    # Jedna rzecz bywa tańsza niż minimalne zamówienie.
    screen.check(str(max(int(price), 150)) in total.inner_text(), f'okno: suma „{total.inner_text()}” zamiast ceny z kafelka {price}')
    # Druga rzecz z cennika dolicza się do sumy.
    sheet.locator('.groups > summary').click()
    sheet.locator('.groups details > summary').first.click()
    second = sheet.locator('.groups details .priceRow[data-od]').first
    name, more = second.get_attribute('data-nazwa'), second.get_attribute('data-od')
    second.locator('[data-zmiana="1"]').click()
    screen.check(re.sub(r'\D', '', total.inner_text()) == str(int(price) + int(float(more))), f'okno: suma po dodaniu „{name}”: {total.inner_text()}')
    # Pusty numer: nic nie wychodzi, kursor staje w polu.
    send = sheet.locator('[type=submit]')
    send.click()
    screen.check(page.evaluate('document.activeElement.name') == 'telephone' and not page.evaluate('sentForms.length'), 'okno: puste zapytanie ma się zatrzymać na numerze telefonu')
    sheet.locator('[name=name]').fill('Próba')
    if screen.phone:
        # Prawdziwa odpowiedź strony na zły numer, raz na przebieg, bo strona ogranicza liczbę prób. Ani poczta, ani CRM go nie dostają.
        sheet.locator('[name=telephone]').fill('123')
        page.evaluate("document.querySelector('dialog form.contactForm').noValidate = true")
        send.click()
        page.wait_for_function("document.querySelector('#w-telephone-error').textContent")
        screen.check(page.evaluate('document.activeElement.name') == 'telephone', 'okno: błąd ze strony ma prowadzić do numeru telefonu')
    # Awaria: wpisane dane i zaznaczone rzeczy zostają, klient widzi numer telefonu.
    screen.answers((503, {}), (200, {'ok': True}))
    sheet.locator('[name=telephone]').fill('600 700 800')
    send.click()
    page.wait_for_function("document.querySelector('dialog [data-blad]').textContent.includes('696 857 244')")
    screen.check(sheet.locator('[name=telephone]').input_value() == '600 700 800' and sheet.locator('.priceRow.picked').count() == 2,
                 'okno: po awarii wpisane dane mają zostać')
    send.click()
    sheet.locator('.contactSent').wait_for()
    message = page.evaluate('sentForms.at(-1).message')
    lines = re.findall(r'^• (.+) × 1$', message, re.M)
    screen.check(len(lines) == 2 and lines[1] == name, f'okno: treść dla CRM: {message!r}')
    events = page.evaluate('(window.dataLayer || []).map(entry => entry.event)')
    screen.check(events.count('nclean_lejek_start') == events.count('nclean_lejek_kontakt') == events.count('nclean_zapytanie') == 1, f'okno: zdarzenia lejka {events}')
    # „Wstecz” zamyka okno, a nie stronę.
    page.go_back()
    page.wait_for_function("!document.querySelector('dialog.sheet[open]')")
    screen.check(page.url.split('#')[0] == BASE + '/', f'okno: „Wstecz” wyszło ze strony na {page.url}')


def quote_buttons(screen):
    """Każda droga „Poproś o wycenę” otwiera okno: nagłówek albo dolny pasek, pozycja z cennika usługi."""
    page = screen.page
    for path in ('/', '/blog', '/wroclaw/pranie-tapicerki-krzyki', '/wroclaw/pranie-tapicerki-meblowej-wroclaw'):
        screen.open(path)
        if screen.phone:
            page.evaluate('scrollTo(0, document.body.scrollHeight / 2)')
            page.wait_for_function("!document.querySelector('.bar').classList.contains('bar--off')")
        page.locator('.bar .btn' if screen.phone else '.navQuote').click()
        page.locator('dialog.sheet[open] [name=telephone]').wait_for()
        page.keyboard.press('Escape')
        # Zamknięte okno cofa swój wpis w historii. Dopiero potem można iść dalej.
        page.wait_for_function("!document.querySelector('dialog.sheet[open]') && !history.state?.ncleanOkno")
    # „Dodaj” zaznacza tylko tę jedną pozycję, więc suma jest prawdziwa.
    for path in [path for path in paths if path.endswith(('/pranie-tapicerki-meblowej-wroclaw', '/pranie-kanapy-i-naroznika-wroclaw'))]:
        screen.open(path)
        add = page.locator('.priceAdd').nth(2)
        wanted = add.get_attribute('data-pozycja')
        add.click()
        page.locator('dialog .priceRow.picked').first.wait_for()
        names = page.locator('dialog .priceRow.picked').evaluate_all('rows => rows.map(row => row.dataset.nazwa)')
        screen.check(names == [wanted], f'{path}: po „Dodaj” przy „{wanted}” w oknie są {names}')


def price_list(screen):
    page = screen.page
    screen.open('/cennik')
    rows = page.locator('[data-nazwa][data-od]')
    whole = page.locator('[data-nazwa][data-od]:not([data-jednostka="m²"])').first
    area = page.locator('[data-nazwa][data-od][data-jednostka="m²"]').first
    whole.locator('[data-zmiana="1"]').click()
    whole.locator('[data-zmiana="1"]').click()
    area.locator('[data-zmiana="1"]').click()
    area.locator('input').fill('2,5')
    expected = 2 * float(whole.get_attribute('data-od')) + 2.5 * float(area.get_attribute('data-od'))
    shown = page.locator('[data-suma] output').first.text_content()
    got = float(re.sub(r'[^\d,]', '', shown).replace(',', '.'))
    screen.check(rows.count() > 15 and got == expected, f'cennik: suma „{shown}”, powinno być {expected}')
    screen.answers((200, {'ok': True}))
    form = page.locator('form.contactForm')
    form.locator('[name=telephone]').fill('600700800')
    form.locator('[name=name]').fill('Próba')
    form.locator('[type=submit]').click()
    page.locator('.contactSent').wait_for()
    message = page.evaluate('sentForms.at(-1).message')
    screen.check('× 2,5 m²' in message and '× 2\n' in message, f'cennik: treść dla CRM: {message!r}')
    # Dopłata w procentach: raz na zamówienie, od ceny prania z tego samego cennika. Bez prania jest do wyceny.
    screen.open('/cennik')
    option = page.locator('[data-procent]').first
    if not option.count():
        return
    washing = page.locator(f'[data-usluga="{option.get_attribute("data-usluga")}"][data-od]').first
    output = page.locator('[data-suma] output').first
    option.locator('[data-zmiana="1"]').click()
    screen.check(output.text_content() == 'Do wyceny', f'cennik: sama dopłata: „{output.text_content()}”')
    screen.check(page.evaluate("document.activeElement.closest('[data-procent]') !== null"), 'cennik: po dodaniu dopłaty kursor ma zostać przy niej')
    for _ in range(2):
        washing.locator('[data-zmiana="1"]').click()
    price = 2 * float(washing.get_attribute('data-od'))
    expected = price * (1 + int(option.get_attribute('data-procent')) / 100)
    got = float(re.sub(r'[^\d,]', '', output.text_content()).replace(',', '.'))
    screen.check(got == round(expected, 2), f'cennik: z dopłatą „{output.text_content()}”, powinno być {expected}')
    option.locator('[data-zmiana="-1"]').click()
    got = float(re.sub(r'[^\d,]', '', output.text_content()).replace(',', '.'))
    screen.check(got == price, f'cennik: po usunięciu dopłaty „{output.text_content()}”, powinno być {price}')


def bottom_edge(screen):
    """Dotknięcie „Wyślij” tuż nad dolną krawędzią, prosto z pola. Wracający pasek kiedyś je przejmował."""
    page = screen.page
    screen.open('/cennik')
    form = page.locator('form.contactForm')
    form.locator('[name=telephone]').fill('600700800')
    form.locator('[name=name]').fill('Próba')
    screen.answers(*[(503, {})] * 3)
    for attempt in range(1, 4):
        form.locator('[name=name]').focus()
        page.evaluate("""() => { const button = document.querySelector('form.contactForm [type=submit]');
            scrollBy({ top: button.getBoundingClientRect().bottom - innerHeight + 3, behavior: 'instant' }); }""")
        page.wait_for_timeout(300)
        box = form.locator('[type=submit]').bounding_box()
        page.touchscreen.tap(box['x'] + box['width'] / 2, min(box['y'] + box['height'] / 2, page.viewport_size['height'] - 6))
        page.wait_for_timeout(600)
        screen.check(page.evaluate('sentForms.length') == attempt, f'dotknięcie „Wyślij” przy dolnej krawędzi, próba {attempt}')


def small_things(screen):
    page = screen.page
    screen.open('/')
    if screen.phone:
        button = page.locator('.menuButton')
        button.click()
        screen.check(page.locator('#menu a[href="/cennik"]').is_visible() and button.get_attribute('aria-expanded') == 'true', 'menu nie otwiera się')
        page.keyboard.press('Escape')
        screen.check(button.get_attribute('aria-expanded') == 'false', 'menu nie zamyka się klawiszem Esc')
    slider = page.locator('.house input[type=range]')
    if slider.count():
        slider.first.focus()
        page.keyboard.press('ArrowRight')
        screen.check(slider.first.input_value() != '50', 'suwak przed i po nie działa z klawiatury')
    screen.open('/wroclaw/pranie-tapicerki-meblowej-wroclaw')
    question = page.locator('main details:not(.groups) > summary').first
    question.scroll_into_view_if_needed()
    question.click()
    screen.check(question.evaluate('summary => summary.parentElement.open'), 'pytanie nie rozwija się')


def cookies(browser):
    first = Screen(browser, 390, 844, consent=True)
    first.open('/')
    box = first.page.locator('#zgoda')
    first.check(box.is_visible() and not first.outside, f'przed odpowiedzią o cookies strona pyta i nic nie wysyła na zewnątrz: {first.outside[:3]}')
    # Okienko idzie w dół razem z dolnym paskiem, ale strona przez to nie skacze. Mierzy to tylko Chromium.
    jumps = first.page.evaluate("""() => new Promise(done => { let sum = 0;
        new PerformanceObserver(list => list.getEntries().forEach(entry => sum += entry.value)).observe({ type: 'layout-shift', buffered: true });
        scrollTo(0, 1500); setTimeout(() => done(sum), 900); })""")
    first.check(jumps < 0.01, f'strona główna skacze przy wczytywaniu i przewijaniu: CLS {jumps:.3f}')
    box.locator('[data-zgoda=nie]').click()
    first.open('/cennik')
    first.check(box.is_hidden() and not first.outside, f'odmowa cookies nie została zapamiętana: {first.outside[:3]}')
    first.context.close()
    second = Screen(browser, 390, 844, consent=True)
    second.open('/')
    second.page.locator('#zgoda [data-zgoda=tak]').click()
    second.page.wait_for_timeout(500)
    second.check(any('googletagmanager.com' in url for url in second.outside), 'po zgodzie nie wczytuje się pomiar Google')
    second.context.close()


def without_script(browser):
    """Google i telefon bez JavaScriptu: zwykłe linki, zwykły formularz, cała treść."""
    screen = Screen(browser, 390, 844, script=False)
    page = screen.page
    screen.open('/')
    tile = page.locator('.tile').first
    link = tile.get_attribute('href')
    # Bez JavaScriptu dolny pasek jest widoczny od razu, więc kafelek trzeba przewinąć nad niego.
    tile.evaluate("tile => tile.scrollIntoView({ block: 'center', behavior: 'instant' })")
    tile.click()
    form = page.locator('form.contactForm')
    screen.check('usluga=' in link and form.locator('[name=offer]').input_value() != '', f'kafelek {link} nie wybiera usługi w formularzu')
    screen.check(form.get_attribute('action') == '/send-email' and form.locator('[name=telephone]').is_visible() and form.locator('[name=message]').is_visible(),
                 'formularz bez JavaScriptu')
    screen.context.close()


with sync_playwright() as playwright:
    engine = getattr(playwright, options.silnik)
    browser = engine.connect(options.serwer) if options.serwer else engine.launch(executable_path=options.chromium)
    paths = pages()
    check(len(paths) > 30, f'mapa strony ma tylko {len(paths)} adresów')
    for size in ((360, 640), (1366, 768)):
        screen = Screen(browser, *size)
        for step in (lambda one: every_page(one, paths), quote_window, quote_buttons, price_list, small_things) + ((bottom_edge,) if size[0] < 700 else ()):
            try:
                step(screen)
            except (Error, AttributeError) as error:
                screen.check(False, f'{getattr(step, "__name__", "krok")}: {str(error).splitlines()[0]} na {screen.page.url}')
            screen.page.unroute('**/send-email')
        screen.context.close()
    cookies(browser)
    without_script(browser)
    browser.close()
print(f'{options.silnik}: sprawdzeń {done}, błędów {len(problems)}')
sys.exit(bool(problems))
