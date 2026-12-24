#!/usr/bin/env python3
"""Aktualizacja CRM na serwerze i odtworzenie kopii (deploy/ops/crm_ops.py) na atrapach PostgreSQL i systemd. Niczego nie instaluje."""
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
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
    print('UTF8|C.UTF-8|C.UTF-8|t' if 'pl-x-icu' in sys.argv[-1] else '{}' if 'json_build_object' in sys.argv[-1]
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
                          env={**os.environ, 'PATH': f"{home / 'bin'}{os.pathsep}{os.environ['PATH']}", 'QA_CASE': case, 'QA_HOME': str(home)})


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
print('PASS server update: order, wrong checksum, wrong database, failed backup, version that does not start, file rights')
print('PASS server restore: own copy, copy from the computer, damaged copy, Polish letter order')
