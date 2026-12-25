"""Próba aktualizacji komputera: stara wersja -> nowa -> powrót -> znowu nowa. Na końcu zapomniane hasło,
skasowany folder programu i nowy komputer.

Prawdziwy CRM-PC.ps1, Docker i dane testowe, w tej samej kolejności co docs/AKTUALIZACJA-KOMPUTERA.md
i docs/GDY-STRACISZ-DOSTEP.md.
Tylko na jednorazowej maszynie: gdy jest już wolumen albo kontener CRM, skrypt nic nie robi.
"""
import argparse
import base64
import json
import os
from pathlib import Path
import pty
import select
import shutil
import socket
import subprocess
import tempfile
import time
import uuid

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
VOLUME = 'ncleancrm-pc-data'
# Nowa wersja dopisuje usługi ze strony i poprawia tylko nietknięte ustawienia początkowe.
CHANGED = {'flyway_schema_history', 'service_definition'}
# Tu nowa wersja może tylko coś dopisać. Stare wpisy zostają takie, jakie były.
ADDED = {'service_category'}
PAGES = ('/today', '/calendar', '/orders?list=true', '/customers', '/dashboard', '/costs', '/fuel', '/equipment',
         '/notes', '/callbacks', '/day-closeout', '/online', '/settings', '/settings/services', '/settings/costs',
         '/settings/data', '/more', '/export/orders.csv', '/export/customers.csv')
PNG = base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAIAAAACUFjqAAAAFUlEQVR4nGPccfcXA27AhEduBEsDACFJAqNlg1pJAAAAAElFTkSuQmCC')


def main():
    options = argparse.ArgumentParser()
    options.add_argument('--old', help='domyślnie ostatnie wydanie inne niż sprawdzany commit')
    options.add_argument('--new', default='HEAD')
    options.add_argument('--pwsh', default='pwsh')
    options.add_argument('--chromium')
    options = options.parse_args()
    with socket.socket() as probe:
        probe.bind(('127.0.0.1', 0))
        port = str(probe.getsockname()[1])
    base = 'http://127.0.0.1:' + port
    password = 'QA-' + uuid.uuid4().hex
    env = {k: v for k, v in os.environ.items() if not k.startswith(('CRM_', 'SPRING_', 'COMPOSE_'))}
    env.update(CRM_HTTP_PORT=port, CRM_PC_UID=str(os.getuid()), CRM_PC_GID=str(os.getgid()),
               POWERSHELL_TELEMETRY_OPTOUT='1')
    work = Path(tempfile.mkdtemp(prefix='pc-update-'))
    crm = work / 'crm'

    def run(*arguments, ok=True, cwd=None):
        result = subprocess.run([str(a) for a in arguments], cwd=cwd or crm, env=env, text=True,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        assert (result.returncode == 0) == ok, (arguments, result.returncode, result.stdout[-5000:])
        return result.stdout

    def script(action, *extra, ok=True):
        return run(options.pwsh, '-NoLogo', '-NoProfile', '-File', crm / 'scripts/CRM-PC.ps1', '-Action', action, *extra, ok=ok)

    def compose(*arguments, ok=True):
        return run('docker', 'compose', '-f', crm / 'compose.pc.yaml', *arguments, ok=ok)

    def sql(statement, database='nclean_crm'):
        return compose('exec', '-T', 'postgres', 'psql', '-U', 'crm_bootstrap', '-d', database,
                       '-At', '-v', 'ON_ERROR_STOP=1', '-c', statement).strip()

    def data(database='nclean_crm'):
        tables = sql("SELECT string_agg(table_name,' ') FROM information_schema.tables "
                     "WHERE table_schema='public' AND table_type='BASE TABLE'"
                     " AND table_name<>'owner_device_secret'", database).split()  # po odtworzeniu kopii zawsze inny
        rows = sql(' UNION ALL '.join("SELECT json_build_object('t','%s','r',(SELECT coalesce(jsonb_agg(x),'[]') FROM %s x))"
                                      % (t, t) for t in tables), database).splitlines()
        return {row['t']: row['r'] for row in map(json.loads, rows)}

    def rows(table, columns):
        return sorted(json.dumps({c: row[c] for c in columns}, sort_keys=True) for row in table)

    def unchanged(before, after):
        # Migracje wykonane co do jednej, a stare wpisy takie same poza tabelami, które nowa wersja uzupełnia.
        assert len(after['flyway_schema_history']) == len(list((crm / 'src/main/resources/db/migration').glob('V*.sql')))
        for table, saved in before.items():
            columns = sorted(saved[0]) if saved else []
            if rows(saved, columns) == rows([r for r in after[table] if set(columns) <= set(r)], columns):
                continue
            kept = set(rows(after[table], columns))
            print('  zmiana w', table + ':', len(after[table]) - len(saved), 'nowych,',
                  [r for r in rows(saved, columns) if r not in kept][:5])
            assert table in CHANGED or table in ADDED and set(rows(saved, columns)) <= kept, table

    def typed(action):
        # Te polecenia dwa razy pytają o hasło właściciela, więc potrzebują prawdziwego terminala.
        primary, terminal = pty.openpty()
        process = subprocess.Popen([options.pwsh, '-NoLogo', '-NoProfile', '-File', str(crm / 'scripts/CRM-PC.ps1'), '-Action', action],
                                   cwd=crm, env=env, stdin=terminal, stdout=terminal, stderr=terminal)
        os.close(terminal)
        output, prompts, deadline = b'', [b'Password for local-owner', b'Repeat password:'], time.monotonic() + 600
        while process.poll() is None:
            if time.monotonic() > deadline:
                process.kill()
            if select.select([primary], [], [], 0.2)[0]:
                try:
                    output += os.read(primary, 65536)
                except OSError:
                    break
                if prompts and prompts[0] in output:
                    output = b''
                    prompts.pop(0)
                    os.write(primary, password.encode() + b'\n')
        assert process.wait(timeout=30) == 0 and not prompts, output.decode(errors='replace').replace(password, '***')[-3000:]
        os.close(primary)

    for found in (run('docker', 'volume', 'ls', '-q', '--filter', 'name=^' + VOLUME + '$', cwd=ROOT),
                  run('docker', 'ps', '-aq', '--filter', 'label=com.docker.compose.project=ncleancrm-pc', cwd=ROOT)):
        assert not found.strip(), 'Na tym komputerze jest już CRM. Próba działa tylko na pustej, jednorazowej maszynie.'

    def download():
        run('git', 'clone', '-q', '--shared', '--no-checkout', ROOT, crm, cwd=ROOT)

    download()

    def built():
        # Stare wydanie zna tylko jeden serwer z bibliotekami, a on czasem przez chwilę odmawia. Init weźmie gotowe warstwy.
        for pause in (30, 60, 120, 0):
            if subprocess.run(['docker', 'compose', '-f', str(crm / 'compose.pc.yaml'), 'build', 'app', 'postgres'], cwd=crm, env=env,
                              stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0:
                return
            time.sleep(pause)

    def commit(name):
        return run('git', 'rev-parse', name + '^{commit}', cwd=ROOT).strip()

    new = commit(options.new)
    releases = run('git', 'tag', '--list', 'nclean-v*', '--sort=-creatordate', cwd=ROOT).split()
    old = commit(options.old or next(tag for tag in releases if commit(tag) != new))

    def version(chosen):
        run('git', 'switch', '-q', '--detach', chosen)

    try:
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch(executable_path=options.chromium)
            page = browser.new_page(viewport={'width': 390, 'height': 844})

            def login(fresh=True):
                if fresh:
                    page.context.clear_cookies()
                    page.goto(base + '/login')
                page.locator('[name=username]').fill('local-owner')
                page.locator('[name=password]').fill(password)
                page.get_by_role('button', name='Zaloguj się', exact=True).click()
                page.wait_for_url(lambda url: '/login' not in url, timeout=10000)

            def post(path, fields):
                token = page.locator('input[name=_csrf]').first.input_value()
                response = page.request.post(base + path, form={'_csrf': token, **fields})
                assert response.ok, (path, response.status, response.text()[:300])
                return response

            def order(name, phone, day, starts, price):
                return str(post('/orders', {'calendar': '1', 'token': str(uuid.uuid4()), 'day': day, 'starts': starts,
                                            'name': name, 'phone': phone, 'address': 'Adres próbny', 'note': 'Ustalenia próbne',
                                            'customer_type': 'PRIVATE', 'source': 'GOOGLE', 'qty_1': '1', 'price_1': price}).json()['id'])

            # Komputer ze starą wersją i zwykłymi wpisami.
            version(old)
            built()
            typed('Init')
            script('Start')
            login()
            page.goto(base + '/orders')
            day = page.locator('#booking-form [name=day]').input_value()
            done = order('Klient próbny A', '500000091', day, '08:00', '150')
            planned = order('Klient próbny B', '500000092', day, '11:00', '275')
            page.goto(base + '/work/' + done)
            photo = page.request.post(base + '/work/' + done + '/photos', multipart={
                '_csrf': page.locator('input[name=_csrf]').first.input_value(), 'token': str(uuid.uuid4()), 'stage': 'BEFORE',
                'version': page.locator('#service-photo-form [name=version]').input_value(),
                'image': {'name': 'qa.png', 'mimeType': 'image/png', 'buffer': PNG}})
            assert photo.ok, photo.text()[:300]
            page.goto(base + '/work/' + done)
            post('/day-closeout/' + done, {'date': day, 'version': page.locator('#complete-form [name=version]').input_value(),
                                           'outcome': 'DONE', 'final_total': '150', 'note': 'Wykonanie próbne',
                                           'after_exception': 'Brak zgody na zdjęcie'})
            sql("UPDATE service_definition SET price=333,minutes=77 WHERE id=1")
            sql("INSERT INTO fuel_receipt(id,image) VALUES ('%s',decode('%s','hex'))" % (uuid.uuid4(), PNG.hex()))
            secrets = {p.name: p.read_bytes() for p in (crm / '.local').iterdir() if p.is_file()}
            before = data()
            print('PASS stara wersja', old[:12], 'migracje:', len(before['flyway_schema_history']),
                  'zlecenia:', len(before['booking']), 'zdjęcia:', len(before['booking_photo']), flush=True)

            # Aktualizacja: kod nowej wersji i jedno polecenie.
            version(new)
            started = time.monotonic()
            log = script('Update')
            assert 'Update completed' in log
            assert compose('ps', '-q', 'backup').strip(), 'automatyczna kopia ma działać po aktualizacji'
            backup = [line.split()[2] for line in log.splitlines() if 'Backup verified:' in line][-1]
            pendrive = work / 'pendrive'
            pendrive.mkdir()
            for name in (backup, backup + '.sha256'):
                shutil.copy(crm / '.local/pc-backups' / name, pendrive)
            after = data()
            unchanged(before, after)
            login()
            for path in PAGES:
                response = page.goto(base + path) if 'export' not in path else page.request.get(base + path)
                assert response.status == 200, (path, response.status)
            for order_id, name in ((done, 'Klient próbny A'), (planned, 'Klient próbny B')):
                page.goto(base + '/work/' + order_id)
                assert name in page.locator('body').inner_text(), name
            photo = page.request.get(base + '/photos/' + sql('SELECT id FROM booking_photo'))
            assert photo.status == 200 and photo.body() == bytes.fromhex(sql("SELECT encode(image,'hex') FROM booking_photo"))
            assert sql('SELECT price,minutes FROM service_definition WHERE id=1') == '333.00|77'
            page.goto(base + '/orders')
            order('Klient po aktualizacji', '500000093', day, '15:00', '99')
            assert secrets == {p.name: p.read_bytes() for p in (crm / '.local').iterdir() if p.is_file()}
            print('PASS aktualizacja %s w %d s: stare wpisy bez zmian, ekrany działają, nowe zlecenie zapisane'
                  % (new[:12], time.monotonic() - started), flush=True)

            # Powrót: uszkodzona kopia i zła nazwa niczego nie ruszają, właściwa oddaje stan sprzed aktualizacji.
            broken = crm / '.local/pc-backups/broken.dump'
            shutil.copy(crm / '.local/pc-backups' / backup, broken)
            shutil.copy(crm / '.local/pc-backups' / (backup + '.sha256'), str(broken) + '.sha256')
            with broken.open('ab') as stream:
                stream.write(b'x')
            current = data()
            assert 'checksum mismatch' in script('Rollback', '-BackupFile', 'broken.dump', ok=False)
            script('Rollback', '-BackupFile', '../' + backup, ok=False)
            script('Rollback', ok=False)
            assert data() == current and len(sql("SELECT datname FROM pg_database WHERE datname LIKE 'nclean%'").splitlines()) == 1
            assert 'is active again' in script('Rollback', '-BackupFile', backup)
            assert data() == before
            assert not compose('ps', '-q', 'app', 'backup').strip(), 'po powrocie danych nic nie może pisać do bazy'
            left = sql("SELECT datname FROM pg_database WHERE datname LIKE 'nclean_%' AND datname<>'nclean_crm'").splitlines()
            assert len(left) == 1 and left[0].startswith('nclean_before_rollback_'), left
            assert data(left[0]) == current
            version(old)
            script('Update')
            assert data() == before
            login()
            page.goto(base + '/work/' + done)
            assert 'Klient próbny A' in page.locator('body').inner_text()
            print('PASS powrót do starej wersji: dane jak przed aktualizacją, nowsze zostały w', left[0], flush=True)

            # Kolejna próba tej samej aktualizacji też musi przejść.
            version(new)
            script('Update')
            assert len(data()['flyway_schema_history']) == len(after['flyway_schema_history'])
            login()
            print('PASS ponowna aktualizacja po powrocie', flush=True)

            # Ta sama wersja programu, dane z kopii automatycznej.
            page.context.clear_cookies()
            page.goto(base + '/login')
            page.locator('[name=remember-me]').check()
            login(fresh=False)
            compose('exec', '-T', 'backup', 'sh', '/ops/database.sh', 'auto-once')
            automatic = next((crm / '.local/pc-backups').glob('auto-*.dump')).name
            copied = data()
            page.goto(base + '/orders')
            order('Klient po kopii', '500000094', day, '16:00', '99')
            assert data() != copied
            script('Rollback', '-BackupFile', automatic)
            script('Start')
            assert data() == copied and compose('ps', '-q', 'backup').strip()
            page.goto(base + '/today')
            assert '/login' in page.url, 'po odtworzeniu danych zapamiętane urządzenie ma podać hasło'
            login()
            print('PASS dane z kopii automatycznej bez zmiany wersji, każde urządzenie loguje się od nowa', flush=True)

            # Zapomniane hasło: działa tylko nowe, a dane zostają.
            current, forgotten = data(), password
            password = 'QA-' + uuid.uuid4().hex
            typed('Password')
            assert data() == current and compose('ps', '-q', 'backup').strip()
            page.context.clear_cookies()
            page.goto(base + '/login')
            page.locator('[name=username]').fill('local-owner')
            page.locator('[name=password]').fill(forgotten)
            page.get_by_role('button', name='Zaloguj się', exact=True).click()
            page.wait_for_url('**/login?error')
            login()
            print('PASS nowe hasło zamiast zapomnianego', flush=True)

            # Folder programu skasowany razem z hasłami i kopiami, baza w Dockerze została.
            shutil.rmtree(crm)
            download()
            version(new)
            assert 'Reconnect' in script('Init', ok=False)
            password = 'QA-' + uuid.uuid4().hex
            typed('Reconnect')
            assert data() == current and compose('ps', '-q', 'backup').strip()
            assert len(list((crm / '.local/pc-backups').glob('*.dump'))) == 1
            login()
            page.goto(base + '/work/' + done)
            assert 'Klient próbny A' in page.locator('body').inner_text()
            print('PASS dane wróciły po skasowaniu folderu programu', flush=True)

            # Nowy komputer: nie ma niczego poza kopią z pendrive'a, w dodatku zrobioną starą wersją programu.
            compose('down')
            run('docker', 'volume', 'rm', VOLUME)
            shutil.rmtree(crm)
            download()
            version(new)
            assert 'ImportEmpty' in script('Reconnect', ok=False)
            password = 'QA-' + uuid.uuid4().hex
            typed('Init')
            for name in (backup, backup + '.sha256'):
                shutil.copy(pendrive / name, crm / '.local/pc-backups')
            script('ImportEmpty', '-BackupFile', backup)
            script('Start')
            unchanged(before, data())
            login()
            page.goto(base + '/work/' + done)
            assert 'Klient próbny A' in page.locator('body').inner_text()
            assert page.request.get(base + '/photos/' + sql('SELECT id FROM booking_photo')).status == 200
            current = data()
            script('ImportEmpty', '-BackupFile', backup, ok=False)  # druga próba nie rusza zapisanych danych
            assert data() == current
            print('PASS nowy komputer: dane i zdjęcie z samej kopii starej wersji', flush=True)
            browser.close()
    except Exception:
        print(subprocess.run(['docker', 'compose', '-f', str(crm / 'compose.pc.yaml'), 'logs', '--tail', '60', 'app', 'postgres'],
                             env=env, cwd=crm, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout[-6000:])
        raise
    finally:
        # Tylko rzeczy założone przez tę próbę; na starcie sprawdzono, że wcześniej ich nie było.
        subprocess.run(['docker', 'compose', '-f', str(crm / 'compose.pc.yaml'), 'down'], env=env, cwd=crm,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        subprocess.run(['docker', 'volume', 'rm', VOLUME], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        shutil.rmtree(work, ignore_errors=True)


if __name__ == '__main__':
    main()
