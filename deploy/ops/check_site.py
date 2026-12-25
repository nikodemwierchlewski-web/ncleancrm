#!/usr/bin/env python3
"""Sprawdza opublikowaną stronę. Tylko czyta: niczego nie wysyła, nie loguje się i nie zmienia.

check_site.py                          sprawdza https://nclean.pl po publikacji
check_site.py ADRES --bez-tresci       przed wgraniem treści podstron (cms_content.py)

Kod wyjścia 0 oznacza, że wszystko się zgadza.
"""
from concurrent.futures import ThreadPoolExecutor
import html
from html.parser import HTMLParser
import http.client
import json
from pathlib import Path
import re
import socket
import ssl
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote, unquote, urljoin, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

SITE = 'https://nclean.pl'
CONTENT = Path(__file__).resolve().parents[2] / 'handoff/CMS/content/pages.json'
MOVED = {
    '/uslugi/pranie-tapicerki-meblowej': '/wroclaw/pranie-tapicerki-meblowej-wroclaw',
    '/uslugi/czyszczenie-samochodu': '/wroclaw/pranie-tapicerki-samochodowej-wroclaw',
    '/uslugi/polerowaniereflektorow': '/wroclaw/Polerowanie-reflektorow-wroclaw',
    '/blog/': '/blog',
}


class Stay(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


opener = build_opener(Stay)


def get(url):
    """Zwraca (kod, nagłówki, treść). Kod 0 oznacza brak odpowiedzi."""
    url = quote(unquote(html.unescape(url)), safe=":/?=&%~+,;@")
    for attempt in (1, 2):
        try:
            with opener.open(Request(url, headers={'User-Agent': 'nclean-check'}), timeout=20) as answer:
                return answer.status, answer.headers, answer.read()
        except HTTPError as error:
            with error:
                return error.code, error.headers, error.read()
        except (URLError, OSError, http.client.HTTPException):
            if attempt == 1:
                time.sleep(1)
    return 0, {}, b''


class PriceNames(HTMLParser):
    """Nazwy z kart cennika (.nclean-price-grid) przygotowanej strony usługi."""
    def __init__(self, text):
        super().__init__()
        self.names, self.depth, self.reading = [], 0, False
        self.feed(text)

    def handle_starttag(self, tag, attrs):
        if tag == 'div' and (self.depth or 'nclean-price-grid' in (dict(attrs).get('class') or '')):
            self.depth += 1
        if tag == 'h3' and self.depth:
            self.reading = True
            self.names.append('')

    def handle_endtag(self, tag):
        if tag == 'div' and self.depth:
            self.depth -= 1
        if tag == 'h3':
            self.reading = False

    def handle_data(self, data):
        if self.reading:
            self.names[-1] += data


def first(pattern, text):
    found = re.search(pattern, text, re.S | re.I)
    return html.unescape(found[1]).strip() if found else ''


def check(base, with_content):
    results = []

    def report(name, good, detail=''):
        results.append(bool(good))
        print(('OK    ' if good else 'BŁĄD  ') + name + ('' if good or not detail else ': ' + str(detail)))

    prepared = json.loads(CONTENT.read_text(encoding='utf-8'))
    wanted = {'/wroclaw/' + page['url']: page for page in prepared}
    posts = json.loads((CONTENT.parent / 'posts.json').read_text(encoding='utf-8'))
    wanted.update({'/blog/' + post['url']: {'title': post['after']['html_title'] + (' | NCLEAN' if len(post['after']['html_title']) <= 51 else '')} for post in posts})
    phrases = json.loads((CONTENT.parent / 'zamiany.json').read_text(encoding='utf-8'))
    districts = ['/wroclaw/' + url for url in phrases['pages']]
    paths = ['/', '/cennik', '/blog'] + (list(wanted) if with_content else []) + districts
    images = {}
    with ThreadPoolExecutor(4) as pool:
        pages = dict(zip(paths, pool.map(lambda path: get(base + path), paths)))
        for path, (code, headers, body) in pages.items():
            text = body.decode('utf-8', 'replace')
            problems = []
            if code != 200:
                problems.append(f'kod {code}')
            else:
                canonical = first(r'<link\s+rel="canonical"\s+href="([^"]*)"', text)
                if unquote(canonical) != SITE + path:
                    problems.append(f'adres kanoniczny {canonical or "brak"}')
                if len(re.findall(r'<h1[\s>]', text, re.I)) != 1:
                    problems.append('liczba nagłówków H1 inna niż 1')
                if 'noindex' in (headers.get('X-Robots-Tag') or '') or re.search(r'<meta name="robots"[^>]*noindex', text):
                    problems.append('zablokowana dla Google')
                if path in wanted and first(r'<title>(.*?)</title>', text) != wanted[path]['title']:
                    problems.append('stary tytuł, treść nie została wgrana')
                if path in districts and 'quoteBox' not in text:
                    problems.append('brak ramki z cenami')
                # Opinie to słowa klientów, więc mogą mieć emotki.
                ours = re.sub(r'<blockquote>.*?</blockquote>', '', text, flags=re.S)
                if path in districts and with_content and (text.count('<dl class="prices">') != 2 or any(old in text for old, _ in phrases['replace'])
                                                               or any(re.search(pattern, ours) for pattern in phrases['drop'])
                                                               or html.unescape(first(r'<title>(.*?)</title>', text)) != phrases['each'][path[9:]]['title'][1]
                                                               or any(phrase in text for _, phrase in phrases['each'][path[9:]]['cut'])):
                    problems.append('treść nie została wgrana')
            report(f'strona {path}', not problems, ', '.join(problems))
            if code != 200:
                continue
            for source in re.findall(r'<img[^>]*?\ssrc="([^"]+)"', text, re.S) + re.findall(r'<link[^>]*?href="([^"]+\.css[^"]*)"', text):
                if '${' in source:  # szablon w skrypcie, nie adres
                    continue
                address = urljoin(base + path, re.sub(r';jsessionid=[^?]*', '', html.unescape(source)))
                if urlsplit(address).netloc == urlsplit(base).netloc:
                    images.setdefault(address, path)

        home = pages['/'][2].decode('utf-8', 'replace')
        early = [path for path, page in pages.items() if re.search(rb'googletagmanager\.com|<iframe[^>]*\ssrc="https?:', page[2]) or b'data-zgoda="nie"' not in page[2]]
        report('Google czeka na zgodę', not early, ', '.join(early[:3]))
        policy = get(base + '/polityka-prywatnosci')
        report('polityka prywatności', policy[0] == 200 and b'id="cookies"' in policy[2], f'kod {policy[0]}')
        price_list = html.unescape(pages['/cennik'][2].decode('utf-8', 'replace'))
        # Cennik powstaje sam ze stron usług. Każda ich pozycja musi się w nim znaleźć.
        items = [name for page in prepared if page['url'] != 'pranie-materacy-wroclaw'
                 for name in PriceNames((CONTENT.parent / (page['url'] + '.html')).read_text(encoding='utf-8')).names]
        missing = [name for name in items if f'>{name}</h3>' not in price_list]
        report('cennik ma ceny i formularz', 'data-od="' in price_list and 'class="contactForm"' in price_list and 'href="/cennik"' in home)
        report(f'cennik zgodny ze stronami usług ({len(items)})', not with_content or (items and not missing), ', '.join(missing[:5]))
        # Kalendarz bierze ceny z CRM, a cennik z panelu strony. Różnicę usuwa właściciel, więc to uwaga, a nie błąd publikacji.
        code, _, body = get(base + '/crm/rezerwacja/kalendarz')
        if code == 200:
            published = {name: float(price) for name, price in re.findall(r'data-nazwa="([^"]+)" data-od="([0-9.]+)"', price_list)}
            differ = [f'{name}: kalendarz {service["price"] * pieces:g} zł, cennik {published[name]:g} zł' for service in json.loads(body)['services']
                      for name, pieces in service.get('site', {}).items() if name in published and service.get('price') and abs(service['price'] * pieces - published[name]) > 0.005]
            if differ:
                print('UWAGA  inne ceny w kalendarzu niż w cenniku, popraw je w CRM albo w panelu: ' + '; '.join(differ))
        cut = [path for path, page in pages.items() if not page[2].rstrip().endswith(b'</html>')]
        report('strony wczytują się do końca', not cut, ', '.join(cut[:3]))
        report('bez obietnic o koronawirusie', not with_content or not re.search('koron|sars', home, re.I))
        report('formularz wyceny na stronie głównej', 'id="Kontakt"' in home and 'name="_csrf"' in home)
        code, headers, body = get(base + '/cennik?okno=1&usluga=auta')
        quote = html.unescape(body.decode('utf-8', 'replace'))
        report('okno wyceny otwiera się i jest poza Google', code == 200 and 'noindex' in (headers.get('X-Robots-Tag') or '')
               and 'name="telephone"' in quote and '<html' not in quote and (not with_content or 'data-nazwa="' in quote), f'kod {code}')
        chosen = get(base + '/?usluga=auta')[2].decode('utf-8', 'replace')
        report('przycisk wyceny zaznacza usługę', re.search(r'<option[^>]*value="Pranie tapicerki samochodowej"[^>]*selected', chosen) is not None)
        report('strona główna prowadzi do strony samochodowej', 'href="/wroclaw/pranie-tapicerki-samochodowej-wroclaw"' in home)

        code, _, body = get(base + '/sitemap.xml')
        listed = re.findall(r'<loc>(.*?)</loc>', body.decode('utf-8', 'replace'))
        report('mapa strony', code == 200 and listed and not any('#' in url for url in listed), f'kod {code}, adresów {len(listed)}, w tym z #: ' + str(sum('#' in url for url in listed)))
        local = [base + html.unescape(url)[len(SITE):] for url in listed if html.unescape(url).startswith(SITE) and '#' not in url]
        broken = [url for url, answer in zip(local, pool.map(get, local)) if answer[0] != 200]
        report(f'adresy z mapy strony ({len(local)})', not broken, ', '.join(broken[:5]))

        bad = []
        for address, answer in zip(images, pool.map(get, images)):
            kind = answer[1].get('Content-Type') or ''
            if answer[0] != 200 or not kind.startswith(('image/', 'text/css')) or not answer[2]:
                bad.append(f'{answer[0]} {kind} {urlsplit(address).path} na {images[address]}')
        report(f'zdjęcia i style ({len(images)})', not bad, '; '.join(bad[:5]))

        for old, new in MOVED.items():
            code, headers, _ = get(base + old)
            target = urljoin(base + old, headers.get('Location') or '')
            report(f'stary adres {old}', code == 301 and urlsplit(target).path == new, f'kod {code}, prowadzi do {headers.get("Location")}')

    code, headers, _ = get(base + '/login')
    report('logowanie działa i jest poza Google', code == 200 and 'noindex' in (headers.get('X-Robots-Tag') or ''), f'kod {code}')
    code, _, _ = get(base + '/manage/nclean/homepage/sections')
    report('panel zamknięty bez logowania', code in (301, 302, 303, 401, 403), f'kod {code}')
    code, _, _ = get(base + '/ta-strona-nie-istnieje')
    report('nieistniejąca strona daje 404', code == 404, f'kod {code}')

    if base.startswith('https://'):
        host = urlsplit(base).hostname
        for address in (f'http://{host}/', f'https://www.{host}/'):
            code, headers, _ = get(address)
            report(f'{address} prowadzi do właściwego adresu', code in (301, 308) and (headers.get('Location') or '').startswith(base), f'kod {code}, prowadzi do {headers.get("Location")}')
        try:
            with ssl.create_default_context().wrap_socket(socket.create_connection((host, 443), 15), server_hostname=host) as link:
                left = int((ssl.cert_time_to_seconds(link.getpeercert()['notAfter']) - time.time()) // 86400)
            report('certyfikat', left > 14, f'zostało dni: {left}')
        except (OSError, ValueError) as error:
            report('certyfikat', False, error)
    print(f'\nDobrze {sum(results)} z {len(results)}.')
    return all(results)


if __name__ == '__main__':
    options = [value for value in sys.argv[1:] if value.startswith('--')]
    addresses = [value.rstrip('/') for value in sys.argv[1:] if not value.startswith('--')]
    if set(options) - {'--bez-tresci'} or len(addresses) > 1 or any(not re.match(r'https?://', a) for a in addresses):
        sys.exit(__doc__)
    sys.exit(0 if check((addresses or [SITE])[0], '--bez-tresci' not in options) else 1)
