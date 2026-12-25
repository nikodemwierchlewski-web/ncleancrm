#!/usr/bin/env python3
"""Pilnuje, żeby nowa wersja strony nie zgubiła tego, za co pokazuje ją Google. Tylko czyta.

seo_guard.py zapisz przed.json            PRZED publikacją: zapamiętuje działającą stronę
seo_guard.py porownaj przed.json          PO publikacji: porównuje z tym, co działa teraz
seo_guard.py porownaj przed.json po.json  porównuje dwa zapisy
seo_guard.py zapytania przed.json EKSPORT.xlsx
                                          sprawdza, czy słowa, których ludzie szukają, nie zeszły z widocznych miejsc.
                                          EKSPORT to plik „Skuteczność” z Search Console. Nie wkładaj go do repozytorium.

Opcja --adres http://127.0.0.1:9000 zamiast https://nclean.pl. Kod wyjścia 0 oznacza, że nie ma błędów.
BŁĄD trzeba naprawić albo cofnąć publikację. UWAGA to zmiana, którą wystarczy obejrzeć.
"""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import html
from html.parser import HTMLParser
from xml.etree import ElementTree
import json
from pathlib import Path
import re
import sys
import zipfile
from urllib.parse import unquote, urljoin, urlsplit

from check_site import SITE, get

# Frazy usług z odmianą. Muszą zostać na każdej stronie, na której już były.
PHRASES = {
    'pranie tapicerki': r'pran\w+ (?:\w+ )?tapicer\w+',
    'pranie tapicerki samochodowej': r'(?:pran|czyszcz)\w+ (?:\w+ )?tapicer\w+ samochod\w+',
    'pranie tapicerki meblowej': r'(?:pran|czyszcz)\w+ (?:\w+ )?tapicer\w+ mebl\w+',
    'czyszczenie tapicerki': r'czyszcz\w+ (?:\w+ )?tapicer\w+',
    'pranie kanapy': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,2}(?:kanap|sof)\w*',
    'pranie narożnika': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,3}narożnik\w*',
    'pranie foteli i krzeseł': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,3}(?:fotel|krzes)\w*',
    'pranie materaca': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,3}materac\w*',
    'pranie dywanów i wykładzin': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,3}(?:dywan|wykładzin)\w*',
    'polerowanie reflektorów': r'polerow\w+ (?:\w+ ){0,2}(?:reflektor|lamp)\w*',
    'czyszczenie samochodu': r'(?:pran\w+|czyszcz\w+) (?:\w+ ){0,3}(?:samochod|aut|wnętrz)\w*',
    'ozonowanie': r'ozonow\w+',
    'mobilne, z dojazdem': r'mobiln\w+|dojazd\w*|dojeżdż\w+',
    'Wrocław': r'wrocław\w*',
}
SKIP = {'script', 'style', 'noscript', 'template', 'svg', 'nav', 'footer'}
VOID = {'area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'source', 'track', 'wbr'}


def tidy(text):
    return re.sub(r'\s+', ' ', html.unescape(text or '').replace('\xa0', ' ')).strip()


class Reader(HTMLParser):
    """Tytuł, opis, nagłówki, widoczny tekst, linki i zdjęcia jednej strony."""
    def __init__(self, text):
        super().__init__(convert_charrefs=True)
        self.title, self.meta, self.canonical = '', {}, ''
        self.headings, self.text, self.links, self.alts, self.data = [], [], [], [], []
        self.skipped, self.heading, self.in_title, self.json = [], None, False, None
        self.feed(text)
        self.close()

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'meta' and attrs.get('name'):
            self.meta[attrs['name'].lower()] = tidy(attrs.get('content'))
        if tag == 'link' and (attrs.get('rel') or '').lower() == 'canonical':
            self.canonical = attrs.get('href') or ''
        if tag == 'title' and not self.skipped:
            self.in_title = True
        if tag == 'a' and attrs.get('href'):
            self.links.append(attrs['href'])
        if tag == 'script' and attrs.get('type') == 'application/ld+json':
            self.json = ''
        if tag in SKIP:
            self.skipped.append(tag)
        if self.skipped:
            return
        if tag == 'img' and tidy(attrs.get('alt')):
            self.alts.append(tidy(attrs['alt']))
        if re.fullmatch('h[1-6]', tag):
            self.heading = [tag, '']
        if tag not in VOID or tag == 'br':
            self.text.append(' ')

    def handle_endtag(self, tag):
        if tag == 'title':
            self.in_title = False
        if tag == 'script' and self.json is not None:
            self.data.append(self.json)
            self.json = None
        if tag in SKIP and tag in self.skipped:
            while self.skipped.pop() != tag:
                pass
        if self.heading and tag == self.heading[0]:
            self.headings.append([self.heading[0], tidy(self.heading[1])])
            self.heading = None
        self.text.append(' ')

    def handle_data(self, data):
        if self.json is not None:
            self.json += data
        if self.in_title:
            self.title += data
        if self.skipped or self.in_title:
            return
        self.text.append(data)
        if self.heading:
            self.heading[1] += data


def kinds(value):
    """Rodzaje danych strukturalnych, także zagnieżdżone w @graph."""
    if isinstance(value, list):
        return [kind for item in value for kind in kinds(item)]
    if not isinstance(value, dict):
        return []
    own = value.get('@type')
    return ([own] if isinstance(own, str) else own or []) + kinds(value.get('@graph'))


def print_of(path, text, headers=None):
    """Odcisk jednej strony."""
    page = Reader(text)
    words = re.findall(r'[^\W\d_]+', tidy(' '.join(page.text)).lower())
    joined = ' '.join(words)
    links = set()
    for link in page.links:
        target = urlsplit(urljoin(SITE + path, re.sub(r';jsessionid=[^?#]*', '', link)))
        if target.scheme in ('http', 'https') and target.netloc in ('nclean.pl', 'www.nclean.pl'):
            links.add(unquote(target.path) or '/')
    data = []
    for part in page.data:
        try:
            data += kinds(json.loads(part))
        except ValueError:
            data.append('BŁĘDNE DANE')
    return {
        'title': tidy(page.title), 'description': page.meta.get('description', ''),
        'canonical': unquote(page.canonical), 'headings': page.headings, 'count': len(words),
        'noindex': 'noindex' in ((headers or {}).get('X-Robots-Tag') or '') + page.meta.get('robots', ''),
        'words': dict(Counter(word for word in words if len(word) > 3)),
        'phrases': {name: len(re.findall(rf'\b(?:{pattern})', joined)) for name, pattern in PHRASES.items()},
        'links': sorted(links - {path}), 'alts': sorted(set(page.alts)), 'data': sorted(set(data)),
    }


def collect(base, paths=()):
    """Odciski wszystkich stron z mapy witryny, stron, do których one prowadzą, i podanych adresów."""
    code, _, body = get(base + '/sitemap.xml')
    listed = [tidy(url).split('#')[0] for url in re.findall(r'<loc>(.*?)</loc>', body.decode('utf-8', 'replace'), re.S)]
    listed = sorted({unquote(urlsplit(url).path) or '/' for url in listed})
    if code != 200 or not listed:
        raise SystemExit(f'Nie można odczytać mapy strony {base}/sitemap.xml (kod {code}).')
    pages, wanted = {}, sorted({'/', *listed, *paths})
    with ThreadPoolExecutor(4) as pool:
        for _ in range(2):
            for path, (code, headers, body) in zip(wanted, pool.map(lambda path: get(base + path), wanted)):
                page = {'code': code}
                if code in (301, 302, 303, 307, 308):
                    page['to'] = unquote(urlsplit(urljoin(base + path, headers.get('Location') or '')).path)
                elif code == 200 and 'html' in (headers.get('Content-Type') or ''):
                    page.update(print_of(path, body.decode('utf-8', 'replace'), headers))
                pages[path] = page
            found = {link for page in pages.values() for link in page.get('links', [])}
            wanted = sorted(path for path in found - set(pages)
                            if re.match(r'/(?:$|blog|wroclaw/|cennik$|uslugi/|polityka)', path))
    return {'sitemap': listed, 'pages': pages}


def stem(word):
    """Słowo bez końcówki, żeby „kanapę” i „kanapy” liczyć razem."""
    return word[:6] if len(word) > 6 else word[:max(4, len(word) - 2)]


def stems(page):
    found = Counter()
    for word, count in page['words'].items():
        found[stem(word)] += count
    return found


def plain(text, shortest=3):
    """Słowa bez wielkich i polskich liter, bo tak samo czyta je wyszukiwarka."""
    return [word for word in re.findall(r'\w+', text.lower().translate(str.maketrans('ąćęłńóśźż', 'acelnoszz'))) if len(word) >= shortest]


def same(one, other):
    """To samo słowo w innej odmianie."""
    size = max(3, min(6, len(one) - 1, len(other) - 1))
    return one[:size] == other[:size]


def dropped(old, new):
    """Słowa z dawnego tytułu, których nie ma już ani w tytule, ani w H1. To pod nie Google najchętniej pokazuje stronę.

    Nazwy firmy tu nie liczymy. Google pokazuje ją osobno nad wynikiem, bierze ją z danych strony głównej.
    """
    now = plain(' '.join([new['title'], *(text for tag, text in new['headings'] if tag == 'h1')]))
    return list(dict.fromkeys(word for word in plain(old['title'], 4) if word != 'nclean' and not any(same(word, other) for other in now)))


def places(page):
    """Słowa strony od najbardziej widocznego miejsca: tytuł, H1, pozostałe nagłówki, treść."""
    first = ' '.join(text for tag, text in page['headings'] if tag == 'h1')
    rest = ' '.join(text for tag, text in page['headings'] if tag in ('h2', 'h3', 'h4'))
    return [(weight, set(plain(text))) for weight, text in ((3, page['title']), (2.5, first), (2, rest), (1, ' '.join(page['words'])))]


def fit(query, page):
    """Od 0 do 1: jak widoczne są na stronie słowa zapytania. page to wynik places()."""
    words = plain(query)
    return sum(next((weight for weight, found in page if any(same(word, other) for other in found)), 0) for word in words) / (3 * len(words) or 1)


def queries(path):
    """Zapytania z eksportu Search Console i liczba ich wyświetleń."""
    mark = '{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
    with zipfile.ZipFile(path) as book:
        texts = [''.join(text.text or '' for text in item.iter(mark + 't')) for item in ElementTree.fromstring(book.read('xl/sharedStrings.xml'))]
        for name in book.namelist():
            if not name.startswith('xl/worksheets/sheet'):
                continue
            rows = [[texts[int(cell.findtext(mark + 'v') or 0)] if cell.get('t') == 's' else cell.findtext(mark + 'v') for cell in row]
                    for row in ElementTree.fromstring(book.read(name)).iter(mark + 'row')]
            if rows and rows[0] and rows[0][0] in ('Najczęstsze zapytania', 'Top queries'):
                return {row[0]: float(row[2] or 0) for row in rows[1:] if len(row) > 2 and row[0]}
    raise SystemExit(f'W pliku {path} nie ma arkusza z zapytaniami.')


def asked(before, after, wanted):
    """Zapytania, dla których żadna strona nie ma już słów w tak widocznym miejscu jak dawniej: (wyświetlenia, zapytanie, adres dawniej, adres teraz)."""
    old, new = ({path: places(page) for path, page in pages['pages'].items() if 'title' in page} for pages in (before, after))
    worse, better = [], 0
    for query, shown in wanted.items():
        was, now = (max((fit(query, page), path) for path, page in pages.items()) for pages in (old, new))
        better += now[0] > was[0] + 0.01
        if now[0] < was[0] - 0.01:
            worse.append((int(shown), query, was[1], now[1]))
    return sorted(worse, reverse=True), better


def compare(before, after):
    """Lista (waga, adres, opis). Waga 2 to błąd, 1 to uwaga."""
    found = []

    def note(weight, path, text):
        found.append((weight, path, text))

    for path, old in sorted(before['pages'].items()):
        if old['code'] != 200 or 'title' not in old:
            continue
        new = after['pages'].get(path, {'code': 0})
        if new['code'] in (301, 308):
            target = after['pages'].get(new['to'], {'code': 0})
            if target['code'] != 200:
                note(2, path, f"przekierowanie na {new['to']}, które nie działa")
            else:
                note(1, path, f"stały adres zmieniony na {new['to']}")
            continue
        if new['code'] != 200 or 'title' not in new:
            note(2, path, f"strona nie działa (kod {new['code']})")
            continue
        if new['noindex'] and not old['noindex']:
            note(2, path, 'zablokowana dla Google (noindex)')
        if new['canonical'] != old['canonical'] and new['canonical'] != SITE + path:
            note(2, path, f"adres kanoniczny {new['canonical'] or 'zniknął'}")
        for name, key in (('tytuł', 'title'), ('opis', 'description')):
            if new[key] != old[key]:
                note(1 if new[key] else 2, path, f'{name}: „{old[key]}” → „{new[key]}”')
        h1, was = ([text for tag, text in page['headings'] if tag == 'h1'] for page in (new, old))
        if len(h1) != 1:
            note(2, path, f'nagłówków H1: {len(h1)}')
        elif [text.lower() for text in was] != [text.lower() for text in h1]:
            note(1, path, f"H1: „{' / '.join(was) or 'brak'}” → „{h1[0]}”")
        if dropped(old, new):
            note(1, path, 'z tytułu i nagłówka zniknęły słowa: ' + ', '.join(dropped(old, new)))
        for name, count in old['phrases'].items():
            # Zapis zrobiony starszą wersją skryptu może nie mieć którejś frazy.
            now = new['phrases'].get(name, count)
            if count and not now:
                note(2, path, f'zniknęła fraza „{name}” (było {count})')
            elif count >= 4 and now * 2 < count:
                note(1, path, f'fraza „{name}” rzadziej: {count} → {now}')
        had, has = stems(old), stems(new)
        kept = sum(1 for stem in had if stem in has) / len(had) if had else 1
        size = new['count'] / old['count'] if old['count'] else 1
        if size < 0.7 or kept < 0.75:
            note(2, path, f"za dużo treści zniknęło: słów {old['count']} → {new['count']}, zostało {kept:.0%} różnych słów")
        elif size < 0.9 or kept < 0.88:
            note(1, path, f"{'mniej treści' if size < 1 else 'inna treść'}: słów {old['count']} → {new['count']}, zostało {kept:.0%} różnych słów")
        gone = [kind for kind in old['data'] if kind not in new['data']]
        if gone or 'BŁĘDNE DANE' in new['data']:
            note(1, path, 'dane strukturalne: brakuje ' + ', '.join(gone or ['poprawnego zapisu']))
        if len(new['alts']) * 2 < len(old['alts']):
            note(1, path, f"zdjęć z opisem: {len(old['alts'])} → {len(new['alts'])}")

    works = {path for path, page in after['pages'].items() if page['code'] == 200}
    for path in before['sitemap']:
        if path in works and path not in after['sitemap']:
            note(1, path, 'nie ma jej w mapie strony')
    incoming = [Counter(link for page in pages['pages'].values() for link in page.get('links', [])) for pages in (before, after)]
    for path in sorted(works):
        was, now = incoming[0][path], incoming[1][path]
        if was and not now and path != '/':
            note(2, path, f'żadna strona do niej nie prowadzi (było {was})')
        elif was >= 4 and now * 2 < was:
            note(1, path, f'mniej linków do strony: {was} → {now}')
    return found


def show(before, after):
    found = compare(before, after)
    paths = [path for path, page in sorted(before['pages'].items()) if page['code'] == 200 and 'title' in page]
    for path in dict.fromkeys(paths + [path for _, path, _ in found]):
        notes = sorted((item for item in found if item[1] == path), reverse=True)
        print(('BŁĄD   ' if notes and notes[0][0] == 2 else 'UWAGA  ' if notes else 'OK     ') + path)
        for weight, _, text in notes:
            print(('   !! ' if weight == 2 else '    · ') + text)
    errors = sum(weight == 2 for weight, _, _ in found)
    print(f'\nStron: {len(paths)}. Błędów: {errors}. Uwag: {len(found) - errors}.')
    return errors == 0


def main(options):
    base = SITE
    if '--adres' in options:
        place = options.index('--adres')
        base = (options[place + 1:place + 2] or [''])[0].rstrip('/')
        del options[place:place + 2]
    if not re.match(r'https?://', base) or len(options) not in (2, 3) or any(value.startswith('--') for value in options):
        raise SystemExit(__doc__)
    command, first, *second = options
    if command == 'zapisz' and not second:
        if Path(first).exists():
            raise SystemExit(f'Plik {first} już istnieje. Podaj inną nazwę, żeby nie stracić poprzedniego zapisu.')
        saved = collect(base)
        Path(first).write_text(json.dumps(saved, ensure_ascii=False), encoding='utf-8')
        print(f"Zapisano {len(saved['pages'])} stron z {base} do {first}.")
        return True
    if command not in ('porownaj', 'zapytania') or command == 'zapytania' and not second:
        raise SystemExit(__doc__)
    before = json.loads(Path(first).read_text(encoding='utf-8'))
    if command == 'zapytania':
        wanted = queries(second[0])
        worse, better = asked(before, collect(base, before['pages']), wanted)
        for shown, query, was, now in worse[:30]:
            print(f'{shown:7}  {query}\n         dawniej {was}, teraz {now}')
        print(f'\nZapytań: {len(wanted)}. Lepiej: {better}. Tak samo: {len(wanted) - better - len(worse)}. Gorzej: {len(worse)}'
              f' ({sum(shown for shown, *_ in worse)} z {int(sum(wanted.values()))} wyświetleń).')
        return True
    after = json.loads(Path(second[0]).read_text(encoding='utf-8')) if second else collect(base, before['pages'])
    return show(before, after)


if __name__ == '__main__':
    sys.exit(0 if main(sys.argv[1:]) else 1)
