#!/usr/bin/env python3
"""Próba publikacji treści strony na PUSTEJ bazie testowej: wgranie, kontrola, cofnięcie.

Wymaga uruchomionej strony, zmiennych PGHOST, PGPORT, PGUSER, PGPASSWORD i katalogu zdjęć strony.
verify-site-publication.py ADRES KATALOG_ZDJĘĆ
"""
import json
import os
from pathlib import Path
import re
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
    body = '<section class="nclean-hero-inner"><h1>Dzielnica</h1></section>' + ''.join(f'<p>{old}</p>' for old, _ in phrases['replace'])
    rows.append('INSERT INTO nclean_additional_pages(show_link_in_footer,document_title,document_description,document_keywords,document_url,page_body) '
                f"VALUES (true,'Dzielnica','Opis','test','{url}',$tresc${body}$tresc$);")
rows.append("INSERT INTO account(is_enabled,id,email,first_name) VALUES (true,1,'test@example.invalid','Test');")
for post in json.loads((CONTENT / 'posts.json').read_text(encoding='utf-8')):
    before = post['before']
    body = '<h1>Wpis</h1>' + ''.join(f'<div>{old}</div>' for old, _ in post['replace'])
    rows.append('INSERT INTO post(published,account_id,created_at,updated_at,images,html_url,title,html_title,html_description,body) '
                f"VALUES (true,1,now(),now(),ARRAY['brak.jpg'],$t${post['url']}$t$,$t${before['title']}$t$,$t${before['html_title']}$t$,$t${before['html_description']}$t$,$t${body}$t$);")
sql('\n'.join(rows))
# Zdjęcia z panelu nie są w repozytorium, więc na próbę wystarczą puste zastępniki.
for name in {name for file in CONTENT.glob('*.html') for name in re.findall(r'(?:uploads|images)/([\w.-]+)', file.read_text(encoding='utf-8'))}:
    (uploads / name).write_bytes(b'test')

with tempfile.TemporaryDirectory() as folder:
    service = Path(folder) / 'service.conf'
    service.write_text('[site]\ndbname=postgres\n')
    environment = {**os.environ, 'PGSERVICE': 'site', 'PGSERVICEFILE': str(service)}

    def run(script, *arguments, code=0):
        answer = subprocess.run([sys.executable, str(ROOT / 'deploy/ops' / script), *arguments], env=environment, text=True, capture_output=True)
        print(answer.stdout + answer.stderr)
        if answer.returncode != code:
            sys.exit(f'{script} {arguments}: kod {answer.returncode}, oczekiwany {code}')

    saved = str(Path(folder) / 'przed.json')
    run('check_site.py', base, '--bez-tresci')
    run('check_site.py', base, code=1)  # bez nowej treści pełna kontrola musi się nie udać
    run('cms_content.py', 'apply', saved)
    run('check_site.py', base)
    run('cms_content.py', 'undo', saved)
    run('check_site.py', base, '--bez-tresci')
print('Próba publikacji i cofnięcia udana')
