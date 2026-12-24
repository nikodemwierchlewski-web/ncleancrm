"""Przechodzi po wszystkich ekranach CRM na danych z screen_data.sql, na telefonie 360 px.

Pojedyncze zestawy sprawdzają po kilka ekranów z kilkoma wpisami. Ten szuka tego, co widać dopiero przy
prawdziwej ilości danych: martwych odnośników, błędów skryptów, wystających ekranów, zepsutych zdjęć,
za niskich przycisków, złamanych słów, uciętych dat i kwot oraz surowych liczb, dat i złej odmiany słów.
"""
import re
from collections import deque
from datetime import date, timedelta
from html import unescape
from pathlib import Path

from playwright.sync_api import Error, expect

START = ('/today', '/calendar', '/calendar?add=true', '/orders', '/orders?list=true', '/orders?history=true', '/customers', '/callbacks',
         '/online', '/online/results', '/costs', '/costs?view=car', '/costs?view=equipment', '/costs?view=chemistry', '/costs?view=fixed',
         '/costs?view=all', '/costs/editor', '/fuel', '/fuel/legacy', '/equipment', '/equipment/standards', '/dashboard', '/dashboard?range=month&mode=actual',
         '/dashboard?range=month&mode=plan', '/day-closeout', '/notes', '/notes/editor', '/search?q=a', '/more',
         '/settings', '/settings/services', '/settings/costs', '/settings/areas', '/settings/data')
SKIP = re.compile(r'\.(css|js|svg|png|webmanifest)\b|/logout|/restore|/delete')
SAMPLES = 3  # tyle adresów jednego rodzaju wystarczy, np. trzy różne zlecenia

# 22.12 i 12.2026 to daty, 8.163 i 160000.5 to liczby zapisane po komputerowemu.
RAW = re.compile(r'\d{4}-\d{2}-\d{2}'
                 r'|(?<![\d.,])(?!(?:0?[1-9]|[12]\d|3[01])\.(?:0[1-9]|1[0-2])(?!\d))(?!(?:0[1-9]|1[0-2])\.20\d\d)\d+\.\d+(?![\d.])'
                 r'|\b(?:null|true|false|undefined|NaN|PLANNED|DONE|CANCELLED|WAITING|ACCEPTED|DECLINED|OPERATING|INVESTMENT|COVERED|[A-Z]{3,}_[A-Z_]+)\b'
                 r'|\$\{|\?\?')
NOUNS = [words.split() for words in (
    'zlecenie zlecenia zleceń', 'wizyta wizyty wizyt', 'dzień dni dni', 'klient klienci klientów', 'zgłoszenie zgłoszenia zgłoszeń',
    'zapytanie zapytania zapytań', 'zdjęcie zdjęcia zdjęć', 'wpis wpisy wpisów', 'krok kroki kroków', 'godzina godziny godzin',
    'minuta minuty minut', 'usługa usługi usług', 'miesiąc miesiące miesięcy', 'odczyt odczyty odczytów', 'pozycja pozycje pozycji',
    'przypomnienie przypomnienia przypomnień', 'notatka notatki notatek', 'numer numery numerów')]
COUNTED = re.compile(r'(?<![\d.,–-])(\d+)[ \u00a0](' + '|'.join(sorted({w for words in NOUNS for w in words}, key=len, reverse=True)) + r')\b')
# „z 3 zleceń”, „w 2 dni”: po przyimku obowiązują inne formy.
PREPOSITION = re.compile(r'\b(?:z|ze|w|we|do|od|po|na|za|co|ok\.|przez)[ \u00a0]$', re.I)

LAYOUT = """async () => {
  document.querySelectorAll('main details').forEach(node => { node.open = true; });
  await document.fonts.ready;
  const found = [], root = document.documentElement;
  if (root.scrollWidth > innerWidth) found.push('ekran wystaje o ' + (root.scrollWidth - innerWidth) + ' px');
  // Takie okno ucieka na boki przy zwykłym przewijaniu palcem.
  for (const node of document.querySelectorAll('dialog[open], dialog[open] *'))
    if (['auto', 'scroll'].includes(getComputedStyle(node).overflowX) && node.scrollHeight > node.clientHeight + 1 && node.scrollWidth > node.clientWidth + 1)
      found.push('okno przesuwa się w bok o ' + (node.scrollWidth - node.clientWidth) + ' px: ' + (node.id || node.className));
  // Bez tego skryptu przeglądarka po angielsku zamienia 49,90 w 4990, a kółko myszy zmienia wpisaną kwotę.
  if (document.querySelector('input[type=number]') && !document.querySelector('script[src*="/js/numbers"]')) found.push('pole liczbowe bez numbers.js');
  for (const image of document.images)
    if (image.getAttribute('src') && image.complete && !image.naturalWidth && image.loading !== 'lazy') found.push('zepsute zdjęcie ' + image.getAttribute('src'));
  for (const node of document.querySelectorAll('main a, main button, main summary, main select, main input:not([type=hidden])')) {
    if (!node.checkVisibility() || node.closest('p') || ['checkbox', 'radio'].includes(node.type)) continue;
    const box = (node.closest('label') || node).getBoundingClientRect();
    if (box.width && box.height && box.height < (innerWidth < 768 ? 36 : 24)) found.push('niski przycisk ' + Math.round(box.height) + ' px: ' + (node.innerText || node.name || node.className).trim().slice(0, 40));
  }
  // Zbyt wąska kolumna łamie zwykłe słowa w środku: „ponie-działe-k”, „313,45 z-ł”.
  const texts = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), range = document.createRange();
  while (texts.nextNode()) {
    const node = texts.currentNode, parent = node.parentElement;
    if (!parent.checkVisibility() || parent.closest('select, textarea, .ncleanek-dock')) continue;
    for (const word of node.data.matchAll(/(?<!\\S)[(„]?[\\p{L}\\d,.%]{2,18}[)”:;?]?(?!\\S)/gu)) {
      range.setStart(node, word.index);
      range.setEnd(node, word.index + word[0].length);
      const lines = [...range.getClientRects()].filter(rect => rect.width > 1);
      if (lines.length > 1 && lines.at(-1).top - lines[0].top > 4) found.push('złamane słowo „' + word[0] + '” w ' + (parent.closest('[class]')?.className || parent.tagName));
    }
  }
  // Teksty leżące jeden na drugim, na przykład przycisk na etykiecie. Przyklejone paski i fragmenty ucięte celowo się nie liczą.
  const written = [];
  for (const words = document.createTreeWalker(document.querySelector('main') || document.body, NodeFilter.SHOW_TEXT); words.nextNode();) {
    const node = words.currentNode, parent = node.parentElement;
    if (!node.data.trim() || !parent.checkVisibility({visibilityProperty: true}) || parent.closest('svg, select, textarea, dialog, .sr-only, .ncleanek-dock')) continue;
    let [left, top, right, bottom] = [0, -scrollY, root.clientWidth, Infinity], moving = false;
    for (let box = parent; box && box !== document.body; box = box.parentElement) {
      const style = getComputedStyle(box), rect = box.getBoundingClientRect();
      moving ||= ['fixed', 'sticky'].includes(style.position);
      if (style.overflowX !== 'visible') [left, top, right, bottom] = [Math.max(left, rect.left), Math.max(top, rect.top), Math.min(right, rect.right), Math.min(bottom, rect.bottom)];
    }
    range.selectNodeContents(node);
    if (!moving) for (const rect of range.getClientRects()) {
      const spare = Math.max(0, (rect.height - parseFloat(getComputedStyle(parent).fontSize)) / 2) + 1;
      written.push({parent, text: node.data.trim().slice(0, 30), left: Math.max(left, rect.left), top: Math.max(top, rect.top + spare), right: Math.min(right, rect.right), bottom: Math.min(bottom, rect.bottom - spare)});
    }
  }
  written.sort((one, two) => one.top - two.top);
  written.forEach((one, index) => {
    for (let next = index + 1; next < written.length && written[next].top < one.bottom - 2; next++) {
      const two = written[next];
      if (one.parent !== two.parent && Math.min(one.right, two.right) - Math.max(one.left, two.left) > 2 && Math.min(one.bottom, two.bottom) - two.top > 2)
        found.push('„' + one.text + '” i „' + two.text + '” leżą na sobie');
    }
  });
  const pen = document.createElement('canvas').getContext('2d');
  const samples = {date: '23.12.2026', time: '17:00', month: 'październik 2026', 'datetime-local': '23.12.2026, 17:00'};
  for (const node of document.querySelectorAll('main input, main select, main textarea, dialog[open] :is(input, select, textarea)')) {
    if (!node.checkVisibility() || ['hidden', 'checkbox', 'radio', 'file', 'color', 'range'].includes(node.type)) continue;
    const style = getComputedStyle(node), name = 'pole ' + (node.name || node.id || node.placeholder);
    if (innerWidth < 768 && parseFloat(style.fontSize) < 16) found.push(name + ' ma tekst poniżej 16 px, więc iPhone powiększa cały ekran');
    if (node.type === 'number' && !node.inputMode && !(Number(node.min) < 0)) found.push(name + ' nie otwiera klawiatury z cyframi');
    const value = samples[node.type] || (node.type === 'number' ? node.value || '1234,56' : '');
    pen.font = style.font;
    const needed = pen.measureText(value).width + (samples[node.type] ? 24 : 0) + ['paddingLeft', 'paddingRight', 'borderLeftWidth', 'borderRightWidth'].reduce((sum, side) => sum + parseFloat(style[side]), 0);
    if (value && needed > node.getBoundingClientRect().width + 1) found.push(name + ' ucina „' + value + '”');
  }
  return found;
}"""
# Dymek „Dokończ dzień” jest szeroki, więc podczas przewijania ma odsłaniać wszystko, co da się dotknąć.
BUBBLE = """async () => {
  const bubble = document.querySelector('.ncleanek-reminder-chip'), covered = new Set();
  const frame = () => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(done)));
  let shown = 0;
  for (let top = 0; top < Math.min(document.documentElement.scrollHeight, 4500); top += 45) {
    scrollTo(0, top);
    await frame();
    if (!bubble.getClientRects().length) continue;
    shown++;
    const box = bubble.getBoundingClientRect();
    for (const node of document.querySelectorAll('main a[href], main button, main summary, main input:not([type=hidden]), main select, main textarea')) {
      const rect = (['checkbox', 'radio'].includes(node.type) && node.closest('label') || node).getBoundingClientRect();
      if (node.checkVisibility() && rect.left < box.right && rect.right > box.left && rect.top < box.bottom && rect.bottom > box.top)
        covered.add('dymek zasłania „' + (node.innerText || node.name).trim().slice(0, 40) + '”');
    }
  }
  return [shown, ...covered];
}"""
TEXT = """() => [document.body.innerText, ...[...document.querySelectorAll('[aria-label],[placeholder],[title],[alt]')]
  .filter(node => node.checkVisibility()).flatMap(node => ['aria-label', 'placeholder', 'title', 'alt'].map(name => node.getAttribute(name) || ''))].join('\\n')"""


def kind(address):
    address = re.sub(r'[0-9a-f]{8}-[0-9a-f-]{27}', 'U', address)
    return re.sub(r'\d+', '#', re.sub(r'\d{4}-\d\d(-\d\d)?', 'D', address))


def wrong_texts(text):
    for line in text.splitlines():
        for match in RAW.finditer(line):
            yield 'surowy zapis „' + line[max(0, match.start() - 40):match.end() + 20].strip() + '”'
        for match in COUNTED.finditer(line):
            number, word = int(match[1]), match[2]
            form = 0 if number == 1 else 1 if number % 10 in (2, 3, 4) and number % 100 not in (12, 13, 14) else 2
            if not PREPOSITION.search(line[:match.start()]) and not any(words[form] == word for words in NOUNS):
                yield 'zła odmiana „' + match[0] + '”'


def verify_screens(page, base, out, sql):
    sql((Path(__file__).with_name('screen_data.sql')).read_text(encoding='utf-8'))
    request, today, problems = page.context.request, date.today(), []
    prefix = re.sub(r'^https?://[^/]+', '', base)
    queue = deque((address, 'start') for address in START)
    queue.extend((f'/{name}?date={today + timedelta(days=shift)}', 'start') for name in ('today', 'day-closeout') for shift in (-40, -21, -8, -2, -1, 1, 3))
    seen, samples, screens = set(), {}, {}
    while queue:
        address, source = queue.popleft()
        if address in seen or samples.get(kind(address), 0) >= SAMPLES:
            continue
        seen.add(address)
        samples[kind(address)] = samples.get(kind(address), 0) + 1
        try:
            response = request.get(base + address)
        except Error:  # błąd w połowie szablonu: serwer wysłał już początek strony i zerwał połączenie
            problems.append(f'ekran {address} otwarty z {source} urywa się w połowie')
            continue
        if response.status >= 400:
            problems.append(f'odnośnik {address} na ekranie {source} daje błąd {response.status}')
            continue
        if 'text/html' not in response.headers.get('content-type', ''):
            continue
        body = response.text()
        if '</main>' in body:
            screens.setdefault(kind(address), address)
        for link in re.findall(r'<a\b[^>]*?\shref="([^"#]+)', body):
            link = unescape(link)
            if link.startswith(prefix + '/') and not link.startswith('//') and not SKIP.search(link):
                queue.append((link[len(prefix):], address))
    current = ['']
    # Safari reports a request cut off by leaving the screen as a script error.
    page.on('pageerror', lambda error: None if 'due to access control checks' in str(error)
            else problems.append(f'{current[0]}: błąd skryptu {error}'))
    page.on('response', lambda response: problems.append(f'{current[0]}: {response.url.replace(base, "")} daje błąd {response.status}') if response.status >= 400 else None)
    for width in (1280, 360):
        page.set_viewport_size({'width': width, 'height': 780})
        for address in screens.values():
            current[0] = f'{address} ({width} px)'
            page.goto(base + address, wait_until='load')
            problems.extend(f'{current[0]}: {text}' for text in page.evaluate(LAYOUT))
            page.wait_for_timeout(120)
            problems.extend(f'{current[0]}: {text}' for text in wrong_texts(page.evaluate(TEXT)))
    # Plik z ikonami nie wczytany albo zła nazwa ikony zostawia puste miejsce nad napisem i nie zgłasza błędu.
    drawn = page.evaluate('''() => [...document.querySelectorAll('.record-nav a')].map(link => {
        const box = link.querySelector('svg use')?.getBoundingClientRect();
        return [link.textContent.trim(), Boolean(box && box.width > 8 && box.height > 8)];
    })''')
    if len(drawn) != 5 or not all(icon for _, icon in drawn):
        problems.append(f'dolny pasek bez ikon: {drawn}')
    bubbles = 0
    for address in ['/today', '/notes', '/fuel', '/settings/data', *(screens[name] for name in ('/customers/#', '/work/#'))]:
        current[0] = address
        page.goto(base + address)
        expect(page.locator('.ncleanek-reminder-chip')).to_have_js_property('hidden', False)
        shown, *covered = page.evaluate(BUBBLE)
        bubbles += shown
        problems.extend(f'{address}: {text}' for text in covered)
    assert bubbles, 'Dymek z przypomnieniem nigdzie się nie pokazał'
    # Gość dostaje sesję w trakcie wysyłania strony. Przy długim cenniku rezerwacja urywała się wtedy w połowie.
    sql("INSERT INTO service_definition(name,unit,category_id,price,minutes,active) SELECT 'Usługa dodatkowa '||n,unit,category_id,price,minutes,true"
        " FROM (SELECT * FROM service_definition WHERE active AND removed_at IS NULL ORDER BY id LIMIT 1) one,generate_series(1,60) n;")
    guest = page.context.browser.new_context()
    for address in ('/rezerwacja', '/rezerwacja?service=1&area=1&qty=1'):
        try:
            complete = guest.request.get(base + address).text().rstrip().endswith('</html>')
        except Error:
            complete = False
        if not complete:
            problems.append(f'publiczna strona {address} urywa się przy długim cenniku')
    guest.close()
    unique = {re.sub(r'\d+', '#', problem): problem for problem in reversed(problems)}  # to samo na wielu ekranach pokazujemy raz
    (out / 'screens.txt').write_text('\n'.join(problems) + '\n', encoding='utf-8')
    assert not unique, '\n' + '\n'.join(list(unique.values())[::-1][:40])
    assert len(screens) >= 80, f'Znaleziono tylko {len(screens)} rodzajów ekranów'
    print(f'PASS {len(screens)} rodzajów ekranów i {len(seen)} odnośników na danych z trzech miesięcy: bez martwych odnośników, błędów, surowych liczb, wystających elementów i tekstów na sobie, na telefonie i komputerze.', flush=True)
