#!/usr/bin/env python3
"""Próba publikacji treści strony na PUSTEJ bazie testowej: wgranie, kontrola, cofnięcie, kopia i jej odtworzenie.

Wymaga uruchomionej strony, zmiennych PGHOST, PGPORT, PGUSER, PGPASSWORD, katalogu zdjęć strony
i pg_dump nie starszego niż baza.
verify-site-publication.py ADRES KATALOG_ZDJĘĆ
"""
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CONTENT = ROOT / 'handoff/CMS/content'
base, uploads = sys.argv[1], Path(sys.argv[2])
if not re.fullmatch(r'http://127\.0\.0\.1:\d+', base) or os.environ['PGHOST'] != '127.0.0.1':
    sys.exit('Tylko lokalna baza i strona testowa')


def sql(text):
    return subprocess.run(['psql', '-XAtq', '-v', 'ON_ERROR_STOP=1', '-d', 'postgres'], input=text, text=True, check=True, capture_output=True).stdout.strip()


# Google ucina dłuższe opisy i tytuły, więc najważniejsze słowa by zniknęły.
prepared = [(page['url'], page['title'], page['description']) for page in json.loads((CONTENT / 'pages.json').read_text(encoding='utf-8'))]
prepared += [(url, own['title'][1], own['description'][1]) for url, own in json.loads((CONTENT / 'zamiany.json').read_text(encoding='utf-8'))['each'].items()]
prepared += [(post['url'], post['after']['html_title'], post['after']['html_description']) for post in json.loads((CONTENT / 'posts.json').read_text(encoding='utf-8'))]
too_long = [url for url, title, description in prepared if len(title) > 66 or not 60 <= len(description) <= 160]
if too_long:
    sys.exit('Za długi tytuł albo opis dla Google (najwyżej 66 i 160 znaków): ' + ', '.join(too_long))

if sql('SELECT count(*) FROM nclean_additional_pages') != '0':
    sys.exit('Baza nie jest pusta')
rows = []
for page in json.loads((CONTENT / 'pages.json').read_text(encoding='utf-8')):
    old = CONTENT / f"{page['url']}-przed.html"
    if page.get('new'):
        continue
    body = old.read_text(encoding='utf-8')
    assert '$tresc$' not in body
    rows.append('INSERT INTO nclean_additional_pages(show_link_in_footer,document_title,document_description,document_keywords,document_url,page_body) '
                f"VALUES (true,'Dawny tytuł','Dawny opis','test','{page['url']}',$tresc${body}$tresc$);")
phrases = json.loads((CONTENT / 'zamiany.json').read_text(encoding='utf-8'))
for url in phrases['pages']:
    own = phrases['each'][url]
    body = '<section class="nclean-hero-inner"><h1>Dzielnica</h1></section><div style="font-size: 2rem;">🛋️</div><p>🚗 Auto</p>' + ''.join(f'<p>{old}</p>' for old, _ in phrases['replace'])
    body += ''.join(f'<{tag}><p>Do usunięcia</p>{phrase}</{tag}>' for tag, phrase in own['cut'])
    body += '<section id="realizacja"><h2>Dawna realizacja</h2><img src="/uploads/wpis.jpg" alt="Dawny opis"></section>' if own.get('photos') else ''
    body += '<div><details><summary>Dawne pytanie?</summary><p>Dawna odpowiedź.</p></details></div>'
    rows.append('INSERT INTO nclean_additional_pages(show_link_in_footer,document_title,document_description,document_keywords,document_url,page_body) '
                f"VALUES (true,$t${own['title'][0]}$t$,$t${own['description'][0]}$t$,'test','{url}',$tresc${body}$tresc$);")
rows.append("INSERT INTO account(is_enabled,id,email,first_name,password) VALUES (true,1,'test@example.invalid','Test','bez hasła');")
posts = json.loads((CONTENT / 'posts.json').read_text(encoding='utf-8'))
new_posts = [post for post in posts if post.get('new')]
for post in posts:
    if post in new_posts:
        continue
    before = post['before']
    body = '<h1>Wpis</h1><div style="font-size: 2rem;">⏱️</div><p>🚗 Auto</p>' + ''.join(f'<div>{old}</div>' for old, _ in post['replace'])
    rows.append('INSERT INTO post(published,account_id,created_at,updated_at,images,image_file_path,html_url,title,html_title,html_description,image_alt,body) '
                f"VALUES (true,1,now(),now(),ARRAY['brak.jpg'],'wpis.jpg',$t${post['url']}$t$,$t${before['title']}$t$,$t${before['html_title']}$t$,$t${before['html_description']}$t$,$t${before['image_alt']}$t$,$t${body}$t$);")
# Usługi z panelu: cztery z własną stroną i jedna otwierana w oknie.
for number, option in enumerate(('pranie-tapicerki-meblowej', 'czyszczenie-samochodów', 'polerowanie-reflektorów', 'pranie-dywanów-i-wykładzin', 'ozonowanie'), 1):
    rows.append('INSERT INTO offer(id,front_image_mobile,front_image_desktop,front_image_alt,offer_header,offcanvas_header,offcanvas_option,offer_description) '
                f"VALUES ({number},'/uploads/wpis.jpg','/uploads/wpis.jpg','Usługa','USŁUGA','USŁUGA','{option}','Opis');")
    rows.append(f"INSERT INTO offer_img_rel(offer_id,img_rel) VALUES ({number},'/uploads/wpis.jpg');")
rows.append("INSERT INTO offer_offcanvas_good_to_know VALUES (5,'Usuwa zapachy');")
# Dawne teksty usług: długi opis w opisie, reszta w punktach „Jak czyścimy” i „Warto wiedzieć”. Jednej usługi z listy celowo brakuje.
offers = {offer['offer']: offer for offer in json.loads((CONTENT / 'uslugi.json').read_text(encoding='utf-8'))}
present = "(SELECT id FROM offer WHERE offcanvas_option='%s')"
for name in set(offers) - {'sprzątanie-mieszkań-i-biur'}:
    for number, (old, _) in enumerate(offers[name].get('replace', ())):
        if len(old) > 255:
            rows.append(f"UPDATE offer SET offer_description=$t${old}$t$ WHERE offcanvas_option='{name}';")
        else:
            table, column = ('offer_offcanvas_how_we_clean', 'offcanvas_how_we_clean') if number % 2 else ('offer_offcanvas_good_to_know', 'offcanvas_good_to_know')
            rows.append(f"INSERT INTO {table}(offer_id,{column}) VALUES ({present % name},$t${old}$t$);")
    for old in offers[name].get('remove', ()):
        if '?' not in old:
            rows.append(f"INSERT INTO offer_offcanvas_good_to_know VALUES ({present % name},$t${old}$t$);")
rows.append("INSERT INTO offer_qa(offer_id,question,answer) VALUES (5,'1. Jak?','1. Tak.'),(5,'2. Czy ozonowanie zabija koronowirusa?','2. Tak.'),(5,'3. Auta?','3. Tak.');")
# Punkty i pytania, których pakiet nie zna. Mają zostać, a tabele zajmują przez nie kilka stron, jak na prawdziwej stronie.
for table, values in (('offer_offcanvas_how_we_clean(offer_id,offcanvas_how_we_clean)', "'Krok '||n||' '||repeat('próba ',30)"),
                      ('offer_offcanvas_good_to_know(offer_id,offcanvas_good_to_know)', "'Uwaga '||n||' '||repeat('próba ',30)"),
                      ('offer_qa(offer_id,question,answer)', "(n+3)||'. Próba?',repeat('próba ',38)")):
    rows.append(f"INSERT INTO {table} SELECT o.id,{values} FROM offer o, generate_series(1,8) n ORDER BY o.id,n;")
sql('\n'.join(rows))
# Zdjęcia z panelu nie są w repozytorium, więc na próbę wystarczą puste zastępniki.
for name in {'wpis.jpg'} | {post['photo'] for post in new_posts} | {name for file in CONTENT.glob('*.html') for name in re.findall(r'(?:uploads|images)/([\w.-]+)', file.read_text(encoding='utf-8'))}:
    (uploads / name).write_bytes(b'test')
# Zdjęcia nowych wpisów są na stronie pod dawnymi nazwami. Dobre nazwy ma im nadać cms_content.py.
renamed = {new: old for post in new_posts for new, old in post.get('photos', {}).items()}
for new, old in renamed.items():
    (uploads / new).unlink(missing_ok=True)
    (uploads / old).write_bytes(b'test ' + old.encode())
# Zdjęcia osiedli dostają nową nazwę i nasz opis. Dane z telefonu (tutaj słowo „telefon”) mają zniknąć, a obraz zostać bez zmian.
sent = [name for page in json.loads((CONTENT / 'pages.json').read_text(encoding='utf-8')) for name in page.get('photos', [])]
districts = {new: (old, alt, own['photos']) for own in phrases['each'].values() if own.get('photos') for new, old, alt, _ in own['photos']['files']}


def part(name, data):
    return name + struct.pack('<I', len(data)) + data + b'\0' * (len(data) & 1)


for number, (new, (old, _, _)) in enumerate(districts.items()):
    (uploads / new).unlink(missing_ok=True)
    note, picture = b'II*\0\x08\0\0\0\0\0\0\0\0\0telefon', b'\x30\x01\0\x9d\x01\x2a\x40\x01\xf0\0obraz ' + old.encode()
    if old.endswith('.webp'):
        whole = part(b'VP8X', b'\x2c\0\0\0\x3f\x01\0\xef\0\0') + part(b'ICCP', b'barwy') + part(b'VP8 ', picture) + part(b'EXIF', note) + part(b'XMP ', b'telefon') if number % 2 else part(b'VP8 ', picture)
        (uploads / old).write_bytes(b'RIFF' + struct.pack('<I', len(whole) + 4) + b'WEBP' + whole)
    else:
        (uploads / old).write_bytes(b'\xff\xd8\xff\xe1' + struct.pack('>H', len(note) + 8) + b'Exif\0\0' + note + b'\xff\xe2\0\x07barwy\xff\xda' + picture + b'\xff\xd9')

with tempfile.TemporaryDirectory() as folder:
    service = Path(folder) / 'service.conf'
    service.write_text('[site]\ndbname=postgres\n')
    environment = {**os.environ, 'PGSERVICE': 'site', 'PGSERVICEFILE': str(service)}

    def run(script, *arguments, code=0, quiet=False):
        answer = subprocess.run([sys.executable, str(ROOT / 'deploy/ops' / script), *arguments], env=environment, text=True, capture_output=True)
        if not quiet or answer.returncode != code:
            print(answer.stdout + answer.stderr)
        if answer.returncode != code:
            sys.exit(f'{script} {arguments}: kod {answer.returncode}, oczekiwany {code}')

    saved = str(Path(folder) / 'przed.json')
    run('check_site.py', base, '--bez-tresci')
    run('check_site.py', base, code=1)  # bez nowej treści pełna kontrola musi się nie udać
    # Brak dawnego zdjęcia albo nowego z paczki od właściciela zatrzymuje całość.
    for lost in (uploads / next(iter(renamed.values())), uploads / sent[0]):
        lost.rename(uploads / 'schowane')
        run('cms_content.py', 'photos', str(uploads), code=1)
        if any((uploads / new).exists() for new in renamed):
            sys.exit('Mimo brakującego zdjęcia część została skopiowana')
        (uploads / 'schowane').rename(lost)
    run('cms_content.py', 'photos', str(uploads))
    run('cms_content.py', 'photos', str(uploads))  # drugi raz niczego nie zmienia
    if any((uploads / new).read_bytes() != (uploads / old).read_bytes() for new, old in renamed.items()):
        sys.exit('Zdjęcie wpisu nie jest kopią właściwego pliku')
    for new, (old, alt, own) in districts.items():
        copy, picture = (uploads / new).read_bytes(), b'obraz ' + old.encode()
        if picture not in copy or b'telefon' in copy or alt.encode() not in copy or own['place'].encode() not in copy or b'telefon' not in (uploads / old).read_bytes() and b'barwy' in copy:
            sys.exit(f'Zdjęcie {new}: zły obraz albo opis')
        if copy[:4] == b'RIFF' and (copy[12:16] != b'VP8X' or copy[20] & 0x0C != 0x08 or struct.unpack('<I', copy[4:8])[0] != len(copy) - 8 or copy[24:30] != b'\x3f\x01\0\xef\0\0'):
            sys.exit(f'Zdjęcie {new}: uszkodzony plik WebP')
    run('cms_content.py', 'apply', saved)
    run('check_site.py', base)
    listing = "SELECT string_agg(html_url||'|'||image_alt||'|'||account_id,' ' ORDER BY html_url) FROM post"
    for post in posts:
        if f"{post['url']}|{post['after']['image_alt']}|1" not in sql(listing):
            sys.exit(f"Wpis {post['url']}: brak albo stary opis zdjęcia")
    if sql("SELECT count(*) FROM post WHERE body ~ '🚗|⏱'") != '0':
        sys.exit('We wpisach zostały emotki')
    offer_texts = """SELECT string_agg(t,'|') FROM (SELECT offer_description t FROM offer UNION ALL SELECT offcanvas_how_we_clean FROM offer_offcanvas_how_we_clean
        UNION ALL SELECT offcanvas_good_to_know FROM offer_offcanvas_good_to_know UNION ALL SELECT question||answer FROM offer_qa) x"""
    changed = [pair for name, offer in offers.items() if name != 'sprzątanie-mieszkań-i-biur' for pair in offer.get('replace', ())]
    removed = [text for name, offer in offers.items() if name != 'sprzątanie-mieszkań-i-biur' for text in offer.get('remove', ())]
    texts = sql(offer_texts)
    if any(old in texts or new not in texts for old, new in changed) or any(text in texts for text in removed) or 'Usuwa zapachy' not in texts:
        sys.exit('Teksty usług nie zostały poprawione')
    bodies = {url: sql(f"SELECT page_body FROM nclean_additional_pages WHERE document_url='{url}'") for url in phrases['pages']}
    for url, own in phrases['each'].items():
        if own.get('photos') and ('Dawna realizacja' in bodies[url] or 'id="realizacja"' not in bodies[url] or any('/uploads/' + new not in bodies[url] for new, *_ in own['photos']['files'])):
            sys.exit(f'Strona {url}: brak zdjęć osiedla')
        if any(bodies[url].count(question) != 1 for question, _ in own.get('questions', ())) or 'Dawne pytanie?' not in bodies[url]:
            sys.exit(f'Strona {url}: brak własnych pytań osiedla')
    # Jedną stronę można cofnąć osobno. Pozostałe zostają, a cofnięcie całości działa także potem.
    first, second = (phrases['each'][url]['title'] for url in phrases['pages'][:2])
    run('cms_content.py', 'undo', saved, 'nie-ma-takiej-strony', code=1)
    run('cms_content.py', 'undo', saved, phrases['pages'][0])
    titles = sql("SELECT string_agg(document_title,'|') FROM nclean_additional_pages")
    if first[0] not in titles or first[1] in titles or second[1] not in titles:
        sys.exit('Cofnięcie jednej strony ruszyło inne albo nie zadziałało')
    run('cms_content.py', 'undo', saved)
    texts = sql(offer_texts)
    if any(old not in texts or new in texts for old, new in changed) or any(text not in texts for text in removed):
        sys.exit('Teksty usług nie wróciły po cofnięciu')
    if any(post['url'] in sql(listing) for post in new_posts) or not all(post['before']['image_alt'] in sql(listing) for post in posts if post not in new_posts):
        sys.exit('Po cofnięciu został nowy wpis albo nowy opis zdjęcia')
    # Strona pokazuje kroki i pytania tak, jak leżą w tabeli, a nowe wiersze trafiają w wolne miejsca. Mimo to mają zostać po kolei.
    rows_in_order = lambda column, table: f"(SELECT coalesce(jsonb_agg({column} ORDER BY t.ctid),'[]') FROM {table} t WHERE t.offer_id=o.id)"
    in_order = ("SELECT jsonb_object_agg(offcanvas_option,jsonb_build_object('how'," + rows_in_order('offcanvas_how_we_clean', 'offer_offcanvas_how_we_clean')
                + ",'good'," + rows_in_order('offcanvas_good_to_know', 'offer_offcanvas_good_to_know')
                + ",'qa'," + rows_in_order('jsonb_build_array(question,answer)', 'offer_qa') + ')) FROM offer o')
    for number in range(12):
        again = Path(folder) / f'kolejnosc-{number}.json'
        for command, side in (('apply', 'written'), ('undo', 'before')):
            run('cms_content.py', command, str(again), quiet=True)
            now = json.loads(sql(in_order))
            for offer in json.loads(again.read_text('utf-8')):
                if 'offer' in offer and any(now[offer['offer']][name] != offer[side][name] for name in ('how', 'good', 'qa')):
                    sys.exit(f"Usługa {offer['offer']}: pomieszana kolejność punktów albo pytań ({command}, próba {number + 1})")
    print('OK    kolejność punktów i pytań po 12 wgraniach i cofnięciach')
    run('check_site.py', base, '--bez-tresci')
    # Po cofnięciu treść da się wgrać jeszcze raz. Zostaje na stronie dla testu w przeglądarce (verify-site-browser.py).
    run('cms_content.py', 'apply', str(Path(folder) / 'ponownie.json'))
    run('check_site.py', base)
    # Kopia i odtworzenie na kontach z deploy/PUBLIKACJA.md, a nie na koncie administratora.
    sql((ROOT / 'deploy/cms-contact-outbox.sql').read_text(encoding='utf-8'))
    grants = (ROOT / 'deploy/ops/strona-uprawnienia.sql').read_text(encoding='utf-8')
    sql(grants.replace('\\set strona cms_app', '\\set strona postgres'))
    sql(grants.replace('\\set strona cms_app', '\\set strona postgres'))  # po odtworzeniu bazy plik uruchamia się drugi raz
    sql(''.join(f"ALTER ROLE {role} PASSWORD 'proba';" for role in ('nclean_cms_backup', 'nclean_cms_restore', 'crm_contact_reader')))

    def account(role, *command, code=0):
        answer = subprocess.run(command, env={**environment, 'PGUSER': role, 'PGPASSWORD': 'proba', 'CMS_BACKUP_DATABASE': 'postgres',
                                              'CMS_UPLOADS': str(uploads), 'CMS_BACKUP_DIR': str(Path(folder) / 'kopie')}, text=True, capture_output=True)
        print(answer.stdout + answer.stderr)
        if (answer.returncode == 0) != (code == 0):
            sys.exit(f'{role} {command[:2]}: kod {answer.returncode}')
        return answer.stdout.strip()

    tool = str(ROOT / 'deploy/ops/cms_backup.py')
    copy = account('nclean_cms_backup', sys.executable, tool)
    if '/auto-' not in account('nclean_cms_backup', sys.executable, tool, 'auto'):
        sys.exit('Kopia nocna strony ma mieć własną nazwę')
    account('nclean_cms_backup', 'psql', '-Xqc', 'DELETE FROM post', code=1)
    account('crm_contact_reader', 'psql', '-Xqc', 'SELECT count(*) FROM nclean_contact_outbox')
    account('crm_contact_reader', 'psql', '-Xqc', 'SELECT count(*) FROM account', code=1)
    back = Path(folder) / 'odtworzone'
    account('nclean_cms_restore', sys.executable, tool, 'check', copy, 'nclean_restore_proba', str(back))
    rights = {oct(item.stat().st_mode & 0o777) for item in (back / 'uploads').rglob('*') if item.is_file()}
    if rights != {'0o644'} or (back / 'uploads').stat().st_mode & 0o777 != 0o755:
        sys.exit(f'Odtworzonych zdjęć nie odczyta następna kopia: {rights}')
print('Próba publikacji, cofnięcia, kopii i odtworzenia udana')
