#!/usr/bin/env python3
"""Aktualizacja CRM na serwerze, kopie nocne i odtworzenie (deploy/ops) na atrapach PostgreSQL i systemd. Niczego nie instaluje."""
import datetime
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import zipfile

ROOT = Path(__file__).resolve().parents[1]
TOOL = '''#!/usr/bin/env python3
import os, sys
from pathlib import Path
name, case, home = Path(sys.argv[0]).name, os.environ['QA_CASE'], Path(os.environ['QA_HOME'])
if name == 'systemctl':
    with (home / 'calls').open('a') as out:
        out.write(sys.argv[1] + ' ' + (home / 'app/current').resolve().name + '\\n')
elif name == 'createdb':
    (home / 'createdb').write_text(' '.join(sys.argv[1:]))
elif name == 'psql':
    print('UTF8|C.UTF-8|C.UTF-8|t' if 'pl-x-icu' in sys.argv[-1] else '{}' if 'json_build_object' in sys.argv[-1] else '1000' if 'pg_database_size' in sys.argv[-1]
          else 'postgres' if case == 'wrong-database' else 'nclean_crm')
elif name == 'pg_dump':
    if case == 'backup-fail':
        sys.exit(1)
    print('synthetic')
'''


def tool(home, case, port, *arguments):
    (home / 'bin').mkdir()
    for name in ('psql', 'pg_dump', 'pg_restore', 'systemctl', 'createdb'):
        (home / 'bin' / name).write_text(TOOL)
        (home / 'bin' / name).chmod(0o755)
    (home / 'ops.json').write_text(json.dumps({
        **json.loads((ROOT / 'deploy/ops/ops.json.example').read_text()), 'base_dir': str(home / 'app'), 'backup_dir': str(home / 'kopie'), 'health_timeout': 2,
        'health_url': f"http://127.0.0.1:{port}/crm/{'inny' if case == 'not-ready' else 'login'}"}))
    return subprocess.run([sys.executable, str(ROOT / 'deploy/ops/crm_ops.py'), '--config', str(home / 'ops.json'), *arguments], text=True, capture_output=True,
                          env={**os.environ, 'PATH': f"{home / 'bin'}{os.pathsep}{os.environ['PATH']}", 'QA_CASE': case, 'QA_HOME': str(home), 'STATE_DIRECTORY': str(home)})


class Login(BaseHTTPRequestHandler):
    def do_GET(self):
        page = b'ncLEAN' if self.path == '/crm/login' else b'cos innego'
        self.send_response(200)
        self.send_header('Content-Length', str(len(page)))
        self.end_headers()
        self.wfile.write(page)

    def log_message(self, *arguments):
        pass


server = HTTPServer(('127.0.0.1', 0), Login)
threading.Thread(target=server.serve_forever, daemon=True).start()
# Co ma się stać: wynik, ruchy usługi z wersją wskazywaną przez „current”, wersja na koniec i liczba kopii.
CASES = {
    'success': (0, ['stop 1111111', 'start 2222222'], '2222222', 1),
    'wrong-checksum': (1, [], '1111111', 0),
    'wrong-database': (1, [], '1111111', 0),
    'backup-fail': (1, ['stop 1111111', 'start 1111111'], '1111111', 0),
    'not-ready': (1, ['stop 1111111', 'start 2222222', 'stop 2222222'], '2222222', 1),
}
for case, (code, calls, current, backups) in CASES.items():
    with tempfile.TemporaryDirectory() as folder:
        home = Path(folder)
        old = home / 'app/releases/1111111'
        old.mkdir(parents=True)
        (old / 'nclean-crm.jar').write_bytes(b'stara')
        (home / 'app/current').symlink_to(old)
        jar = home / 'nowy.jar'
        with zipfile.ZipFile(jar, 'w') as archive:
            archive.writestr('BOOT-INF/classes/pl/nclean/crm/CrmApplication.class', b'')
        checksum = '0' * 64 if case == 'wrong-checksum' else hashlib.sha256(jar.read_bytes()).hexdigest()
        answer = tool(home, case, server.server_port, 'update', '--jar', str(jar), '--release', '2222222', '--sha256', checksum)
        made = (home / 'calls').read_text().splitlines() if (home / 'calls').exists() else []
        assert (answer.returncode, made, (home / 'app/current').resolve().name) == (code, calls, current), (case, answer, made)
        assert len(list((home / 'kopie').glob('*.dump'))) == backups and not list((home / 'kopie').glob('*.partial')), case
        assert (old / 'nclean-crm.jar').read_bytes() == b'stara', case
        fresh = home / 'app/releases/2222222'
        if fresh.exists():  # konto usługi musi wejść do katalogu i odczytać program
            assert [oct(p.stat().st_mode & 0o777) for p in (fresh, fresh / 'nclean-crm.jar')] == ['0o750', '0o640'], case
# Kopia z serwera ma obok plik .json, a kopia z komputera właściciela .sha256. Nazwiska mają dalej być po polsku od A do Ż.
for case in ('server', 'computer', 'damaged'):
    with tempfile.TemporaryDirectory() as folder:
        home = Path(folder)
        copy = home / 'kopia.dump'
        copy.write_bytes(b'kopia')
        checksum = hashlib.sha256(b'inna' if case == 'damaged' else b'kopia').hexdigest()
        if case == 'server':
            copy.with_suffix('.json').write_text(json.dumps({'database': 'nclean_crm', 'sha256': checksum}))
        else:
            (home / 'kopia.dump.sha256').write_text(f'{checksum}  kopia.dump\n')
        answer = tool(home, case, server.server_port, 'restore-check', '--backup', str(copy), '--database', 'nclean_restore_proba')
        if case == 'damaged':
            assert answer.returncode == 1 and not (home / 'createdb').exists(), answer
        else:
            made = (home / 'createdb').read_text()
            assert answer.returncode == 0 and '--icu-locale=pl' in made and made.endswith(' nclean_restore_proba'), (answer, made)
# Kopie nocne: po jednej od 1 stycznia do 9 lutego 2026 i dzisiejsza. Zostaje 7 najnowszych i niedziela 1 lutego, ostatnia ze swojego tygodnia.
KEPT = {'20260209', '20260208', '20260207', '20260206', '20260205', '20260204', '20260201'}
for case in ('success', 'backup-fail'):
    with tempfile.TemporaryDirectory() as folder:
        home = Path(folder)
        copies = home / 'kopie'
        copies.mkdir()
        old = {(datetime.date(2026, 1, 1) + datetime.timedelta(days=n)).strftime('%Y%m%d') for n in range(40)}
        for day in old:
            for name in (f'auto-{day}T021500000001Z', f'nclean-{day}T120000000001Z'):
                (copies / f'{name}.dump').write_bytes(b'kopia')
                (copies / f'{name}.json').write_text('{}')
        for name in ('auto-20260101T000000000001Z.partial', 'auto-20260102T000000000001Z.partial', 'auto-moja.dump', 'notatka.txt'):
            (copies / name).write_bytes(b'x')
        os.utime(copies / 'auto-20260101T000000000001Z.partial', (0, 0))
        answer = tool(home, case, server.server_port, 'backup', '--auto')
        left = {file.name for file in copies.iterdir()}
        nightly_left = {name[5:13] for name in left if name.startswith('auto-2') and name.endswith('.dump')}
        assert left >= {'auto-moja.dump', 'notatka.txt', 'auto-20260102T000000000001Z.partial'} and 'auto-20260101T000000000001Z.partial' not in left, left
        assert {name[7:15] for name in left if name.startswith('nclean-')} == old, 'kopie zrobione ręcznie mają zostać'
        assert {name[:-5] for name in left if name.endswith('.dump') and name != 'auto-moja.dump'} == {name[:-5] for name in left if name.endswith('.json')}, left
        if case == 'success':
            assert answer.returncode == 0 and nightly_left - {datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%d')} == KEPT and len(nightly_left) == 8, (answer, nightly_left)
            assert (home / 'crm').stat().st_mode & 0o777 == 0o644
        else:
            assert answer.returncode == 1 and nightly_left == old and not (home / 'crm').exists(), (answer, nightly_left)
# Pełny dysk: najstarsze kopie nocne ustępują miejsca, ale dwie zostają zawsze. Kopia strony jest katalogiem.
sys.path.insert(0, str(ROOT / 'deploy/ops'))
sys.dont_write_bytecode = True
import nightly  # noqa: E402
with tempfile.TemporaryDirectory() as folder:
    copies = Path(folder)
    for day in range(1, 7):
        (copies / f'auto-2026010{day}T021500000001Z').mkdir()
        (copies / f'auto-2026010{day}T021500000001Z/cms.dump').write_bytes(b'kopia')
    (copies / 'cms-20260101T120000000001Z').mkdir()
    nightly.shutil.disk_usage = lambda path: shutil._ntuple_diskusage(0, 0, nightly.RESERVE + 100 * (6 - len(nightly.automatic(path))))
    nightly.make_room(copies, 200)
    assert [copy.name[12:13] for copy in nightly.automatic(copies)] == ['6', '5', '4', '3']
    try:
        nightly.make_room(copies, 900)
        raise SystemExit('Kopia na pełnym dysku')
    except ValueError:
        assert [copy.name[12:13] for copy in nightly.automatic(copies)] == ['6', '5'] and (copies / 'cms-20260101T120000000001Z').is_dir()
# Bezpiecznik SEO: zgubiona fraza, nagłówek, adres albo treść to błąd, a samo nowe ułożenie strony nie.
import seo_guard  # noqa: E402


def site_copy(**changed):
    text = ' '.join(f'słowo{chr(97 + first)}{chr(97 + second)}' for first in range(10) for second in range(20))
    page = lambda path, title, body: ('<!doctype html><html><head><title>%s</title><meta name="description" content="Opis %s">'
        '<link rel="canonical" href="https://nclean.pl%s"></head><body><nav><a href="/blog">Blog</a></nav><main>%s</main></body></html>') % (title, title, path, body)
    pages = {
        '/': page('/', 'Start', '<h1>Pranie tapicerki Wrocław</h1><p>Pranie kanapy z dojazdem. %s</p><a href="/wroclaw/Usluga">Usługa</a>' % text),
        '/wroclaw/Usluga': page('/wroclaw/Usluga', 'Usługa', '<h1>Pranie kanapy</h1><p>Pranie narożnika i kanapy. %s</p>' % text),
    }
    pages.update({'/' if key == 'start' else '/wroclaw/Usluga': value(pages['/' if key == 'start' else '/wroclaw/Usluga']) for key, value in changed.items()})
    return {'sitemap': sorted(pages), 'pages': {path: {'code': 200, **seo_guard.print_of(path, body)} if body else {'code': 404} for path, body in pages.items()}}


def found(**changed):
    return [(weight, path) for weight, path, _ in seo_guard.compare(site_copy(), site_copy(**changed))]


assert found() == []
assert found(usluga=lambda text: text.replace('<main>', '<main><div class="nowy">').replace('</main>', '</div></main>')) == []
assert found(usluga=lambda text: None) == [(2, '/wroclaw/Usluga')]
assert found(usluga=lambda text: text.replace('narożnika', 'mebli')) == [(2, '/wroclaw/Usluga')]
assert found(usluga=lambda text: text.replace('<h1>Pranie kanapy</h1>', '<h2>Pranie kanapy</h2>')) == [(2, '/wroclaw/Usluga')]
assert found(usluga=lambda text: text.replace('</head>', '<meta name="robots" content="noindex"></head>')) == [(2, '/wroclaw/Usluga')]
assert found(start=lambda text: text.replace('/wroclaw/Usluga', '/blog')) == [(2, '/wroclaw/Usluga')]
assert found(start=lambda text: re.sub(r'słowo[f-j]\w+', '', text)) == [(2, '/')]
# Inny tytuł to uwaga. Druga uwaga wymienia słowa, których nie ma już ani w tytule, ani w nagłówku.
assert found(start=lambda text: text.replace('<title>Start', '<title>Początek')) == [(1, '/')] * 2
assert found(start=lambda text: text.replace('<title>Start', '<title>Od startu')) == [(1, '/')]
print('PASS nightly copies: which stay, failed copy, interrupted copy, full disk, copies made by hand')
# Zapytania z Search Console: słowo przeniesione z tytułu do treści to gorzej, a dopisane do tytułu to lepiej.
export = Path(tempfile.mkdtemp()) / 'eksport.xlsx'
sheet = '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>%s</sheetData></worksheet>'
rows = ''.join('<row>' + ''.join(f'<c t="s"><v>{cell[1:]}</v></c>' if cell[0] == 's' else f'<c><v>{cell}</v></c>' for cell in row) + '</row>'
               for row in (('s0', 's1', 's2'), ('s3', '1', '90'), ('s4', '0', '40')))
with zipfile.ZipFile(export, 'w') as book:
    book.writestr('xl/sharedStrings.xml', '<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        + ''.join(f'<si><t>{text}</t></si>' for text in ('Najczęstsze zapytania', 'Kliknięcia', 'Wyświetlenia', 'pranie narożników', 'usługa kanapy')) + '</sst>')
    book.writestr('xl/worksheets/sheet1.xml', sheet % '<row><c><v>2026</v></c></row>')
    book.writestr('xl/worksheets/sheet2.xml', sheet % rows)
wanted = seo_guard.queries(export)
assert wanted == {'pranie narożników': 90.0, 'usługa kanapy': 40.0}
plain_title, corner_title = site_copy(), site_copy(usluga=lambda text: text.replace('<title>Usługa', '<title>Pranie narożnika'))
assert seo_guard.asked(plain_title, corner_title, wanted) == ([(40, 'usługa kanapy', '/wroclaw/Usluga', '/wroclaw/Usluga')], 1)
assert seo_guard.asked(plain_title, plain_title, wanted) == ([], 0)
print('PASS SEO guard: missing page, phrase, heading, link and text, blocked page, new layout is fine')
print('PASS server update: order, wrong checksum, wrong database, failed backup, version that does not start, file rights')
print('PASS server restore: own copy, copy from the computer, damaged copy, Polish letter order')
