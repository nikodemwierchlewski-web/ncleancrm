# ncLEAN CRM — instalacja, aktualizacja i odzyskiwanie danych

Wariant tego pakietu: Linux, Java 17 jako usługa systemd, prywatny PostgreSQL 17
(na hoście albo w trwałym kontenerze), istniejący nginx i publiczny adres
`https://nclean.pl/crm/`. Nie zastępuj konfiguracji publicznego CMS. To instrukcja
do dopasowania przez administratora, nie potwierdzenie dostępu do jego serwera.

## 1. Przed pierwszą instalacją

1. Potwierdź system, wolny RAM/dysk, porty, certyfikat, proxy i repozytorium CMS.
   CRM i strona biorą zwykle po ok. 0,5 GB RAM, a przy tłoku i dużych zdjęciach do 1 GB.
   Zachowaj kopię obecnej konfiguracji. Apache wymaga równoważnej konfiguracji;
   fragmentów nginx nie wolno wklejać do Apache.
2. Wybierz konkretny commit pełnego CRM, przeczytaj raport `docs/final-audit/REPORT.md`.
   Nie zakładaj, że main jest najnowszym kandydatem.
3. W odizolowanym środowisku budowania wykonaj JDK17/Maven Wrapper `./mvnw verify`
   (Docker dla Testcontainers) oraz `node scripts/test-web-boundaries.cjs`.
   Nie uruchamiaj testów z poświadczeniami produkcji. Wynikowy JAR jest w target/.
4. Zainstaluj Java17, Python3, klienty PostgreSQL17 (`psql`, `pg_dump`, `pg_restore`,
   `createdb`), systemd i nginx. Node/Docker nie są wymagane do samego procesu Java.
5. Utwórz oddzielne konto systemowe `nclean-crm`, bez zwykłego logowania.
   Katalog `/opt/nclean-crm/releases` ma mieć właściciela root i grupę nclean-crm,
   tryb0750. Backupy: `/var/backups/nclean-crm`, tryb0700, tylko dla operatora.
6. Wybierz osobną bazę `nclean_crm`, nigdy bazę CMS. Bazę i cztery oddzielne konta
   tworzą `crm-konta.sql` i `crm-uprawnienia.sql`. Hasła ustaw interaktywnie
   poleceniem `\password`, nie w pliku ani w historii powłoki.

## 2. Baza, role i trwałość

- Proces PostgreSQL musi mieć stały katalog danych lub jawnie nazwany zewnętrzny
  wolumen. Przy Dockerze administrator tworzy wolumen tylko przy pierwszej
  instalacji i deklaruje `external: true` oraz stałe `name`. Zmiana katalogu
  wydania nie może zmieniać tożsamości bazy. Nie publikuj portu bazy w Internecie.
- `compose.yaml` w repo jest WYŁĄCZNIE lokalnym developmentem. Nie instaluj go jako
  produkcji i nie podmieniaj istniejących usług CMS.
- Runtime wymaga CONNECT, USAGE schematu i DML tabel oraz uprawnień sekwencji.
  Migrator jest właścicielem schematu/tabel i tworzy migracje. Granty i ALTER DEFAULT
  PRIVILEGES dla obiektów tworzonych przez migratora są w `crm-uprawnienia.sql`,
  dzięki temu nowe tabele i sekwencje są dostępne runtime i kontu backupu.
- Backup wymaga odczytu wszystkich tabel i sekwencji. Konto restore ma CREATEDB
  oraz możliwość SET ROLE do `restore_owner`; nie jest kontem aplikacji.
- Po restore `--no-acl` uruchom `crm-uprawnienia.sql` w przywróconej bazie, zanim
  użyje jej aplikacja. Nie zakładaj, że sam restore daje
  poprawne uprawnienia runtime. Próba kontrolna nie przełącza aplikacji.
- W bazie są zlecenia, ceny, zużycie, notatki, zdjęcia usług i obrazy rachunków.
  Pełny dump obejmuje je wszystkie. CSV to eksport wybranych danych, nie backup.
- Nie używaj `docker compose down -v`, `docker volume prune`, Flyway clean,
  `ddl-auto=create/update` ani kasowania schematu. Starszych migracji nie edytujemy.
- Pojemność: zdjęcia do 8MiB/szt. i do40/zlecenie; planuj dysk, rozmiar backupów
  i czas odtworzenia. Aktualizacja głównej wersji PostgreSQL to osobne zadanie.
- Poprawki w ramach wersji 17 instaluj na bieżąco, co najmniej 17.12 z listopada 2026. To zwykła
  aktualizacja pakietu z krótkim restartem, bez przenoszenia danych. Obie bazy mają tylko indeksy
  B-tree na zwykłych typach, więc kroki REINDEX z opisu 17.12 ich nie dotyczą.

## 3. Sekrety i konfiguracja

Skopiuj szablony poza repo:

- `deploy/secrets.properties.example` → `/etc/nclean-crm/secrets.properties`,
  root:nclean-crm,0640. Ustaw właściwe URL-e JDBC, runtime/migratora oraz OWNER
  i hash BCrypt. Bez haseł w argumentach procesu. Nie zmieniaj sekretów przy update.
  Hash daje `htpasswd -nBC 12 LOGIN` z pakietu `apache2-utils`: pyta o hasło i wypisuje
  `LOGIN:$2y$12$...`, a do pliku trafia część po dwukropku. Zapomniane hasło zmienia się
  tak samo, potem `systemctl restart nclean-crm`. Każde urządzenie poprosi wtedy o nowe.
- `ops.json.example` → `/etc/nclean-crm/ops.json`,0600. Dostosuj ścieżki i role.
  `expected_database` musi wskazywać oddzielną bazę CRM.
  Zwykłe zmienne środowiska nie są potrzebne. Nazwy z dokumentacji, np. `CRM_ONLINE_PUBLIC=true`
  albo `crm.online.public=true`, działają w tym pliku tak samo.
- `pg_service.conf.example` → `/etc/nclean-crm/pg_service.conf`,0600.
  Połączenie backup/restore może mieć inne konto, ale ma dotyczyć tej samej bazy.
- Hasła libpq → osobny plik `/etc/nclean-crm/pgpass`,0600, zgodny z formatem
  `.pgpass`; nie do GitHuba i nie do ZIP-a. Operator ustawia poniższe zmienne:

```sh
export PGSERVICEFILE=/etc/nclean-crm/pg_service.conf
export PGPASSFILE=/etc/nclean-crm/pgpass
```

Narzędzie sprawdza `current_database()` przed backupem i aktualizacją. DBA nadal
odpowiada za host/port wskazane w service file; nazwa bazy nie dowodzi tożsamości
serwera. Nie kierować tych plików do CMS.

## 4. Pierwsze uruchomienie i proxy

1. Umieść sprawdzony JAR w `/opt/nclean-crm/releases/<COMMIT>/nclean-crm.jar`.
   Katalog0750 i plik0640, root:nclean-crm. Porównaj SHA256 po przesłaniu.
2. Utwórz symlink `/opt/nclean-crm/current` do tego katalogu. Nie nadpisuj istniejącej
   instalacji; pierwsza instalacja i aktualizacja to różne operacje.
3. Zainstaluj `deploy/nclean-crm.service.example` jako usługę `nclean-crm`.
   Zawiera profil prod, `/crm`, prywatny port i zaufane lokalne proxy.
4. Zweryfikuj `systemd-analyze verify` oraz konfigurację nginx. Dopisz fragmenty
   `nginx-crm-path.*.example` w odpowiednich kontekstach istniejącego serwera.
   Nie zmieniaj `location /` ani certyfikatu CMS. W systemd wariancie proxy łączy
   się z loopbackiem; ruch do bazy pozostaje prywatny.
5. Wykonaj `systemctl daemon-reload`, uruchom usługę i sprawdź chronione logi.
   Flyway stosuje tylko brakujące migracje; Hibernate waliduje schemat.
6. Po testach włącz start po restarcie. Sprawdź HTTPS/login, OWNER/CSRF, zdjęcia,
   wszystkie ekrany, wylogowanie i publiczną stronę CMS. Fizyczny Android:
   klawiatura, galeria/aparat, upload, przewijanie, instalacja PWA i utrata sieci.

## 5. Backup i odtworzenie kontrolne

```sh
python3 /opt/nclean-crm/tools/crm_ops.py --config /etc/nclean-crm/ops.json backup
python3 /opt/nclean-crm/tools/crm_ops.py --config /etc/nclean-crm/ops.json restore-check \
  --backup /var/backups/nclean-crm/NAZWA.dump --database nclean_restore_proba
```

Nazwa kontrolna: małe litery/cyfry/podkreślenia po `nclean_restore_`.
Istniejąca baza nie jest nadpisywana. Do odtworzenia zachowaj parę `.dump` i `.json`
(z SHA256); uszkodzona kopia jest odrzucana przed utworzeniem bazy. Restore używa
jednej transakcji i raportuje liczbę wpisów/zdjęć/rachunków oraz skróty obrazów.
Na końcu uruchom osobną instancję CRM na odtworzonej bazie i sprawdź dane oraz
zdjęcia. Kontrolną bazę usuwa później administrator po przeglądzie; skrypt nie
wykonuje DROP. Przy błędzie restore zostaje ona do diagnostyki.

Codzienne kopie z porządkowaniem starszych opisuje część 9. Skrypt nie szyfruje.
Zorganizuj kopię poza serwerem, kontrolę dostępu i regularny restore-check.
Zabezpiecz osobno konfigurację i sekrety. Lokalny wolumen nie zastępuje backupu.

## 6. Aktualizacja z obowiązkowym backupem

Przed aktualizacją zapewnij przerwę w pracy (bez równoczesnego wpisywania danych),
sprawdzony JAR, jego SHA256, changelog migracji, wolne miejsce i działający backup.
Operator wykonuje jako konto uprawnione do katalogu i systemd:

```sh
python3 /opt/nclean-crm/tools/crm_ops.py --config /etc/nclean-crm/ops.json update \
  --jar /SCIEZKA/DO/SPRAWDZONEGO.jar --release COMMIT_HEX --sha256 SHA256_PLIKU
```

Skrypt blokuje równoczesne operacje, sprawdza identyfikator i JAR, przygotowuje
niezmienne wydanie, zatrzymuje CRM, wykonuje zweryfikowany backup, atomowo
przełącza `current` i uruchamia CRM. Sprawdza lokalną stronę logowania po starcie.
Nie zmienia PostgreSQL, wolumenu ani sekretów. Wydania o innej zawartości nie są
nadpisywane. Po update wykonaj test zlecenia/zdjęcia/CSRF i sprawdź CMS.

- Błędny checksum/połączenie: nie dochodzi do przełączenia aplikacji.
- Błąd backupu: stare wydanie jest uruchamiane ponownie, bo migracja nie ruszyła.
- Błąd nowego startu/readiness: CRM zostaje zatrzymany. Kopia i oba wydania
  pozostają. Nie uruchamiamy automatycznie starego kodu na potencjalnie nowym
  schemacie i nie odtwarzamy kopii nad zapisami użytkownika.
- Awaria hosta po zatrzymaniu: operator sprawdza `current`, ostatnią kopię,
  logi i flyway_schema_history, zanim wznowi usługę. Nie ma gwarancji działania
  systemd na nieznanym serwerze bez jego odbioru.

## 7. Powrót po nieudanej aktualizacji

Zatrzymaj zapisy, zachowaj także kopię bieżącej bazy i logi. Ustal, czy migracje
ruszyły i czy istnieją nowe zapisy po backupie. Jeśli poprzedni kod jest zgodny
ze schematem, DBA może zatwierdzić przełączenie na poprzednie wydanie.
W przeciwnym razie odtwórz kopię do NOWEJ bazy, sprawdź dane/zdjęcia/granty,
uzgodnij odzyskanie ewentualnych nowszych wpisów i dopiero przełącz połączenie.
Gotowe polecenia są w `PUBLIKACJA.md`, punkt 3, „Powrót z kopii”.
Nigdy nie kasuj starej bazy ani nie wykonuj restore --clean w ciemno.

## 8. Odbiór i zakres potwierdzenia

Próba w Codexie obejmuje prawdziwy PostgreSQL, aplikację, HTTPS z publicznym stubem
oraz rzeczywisty upgrade V15→V16 i odtworzenie zdjęć. Sterowanie procesem systemd
w próbie operacyjnej zastępuje adapter uruchamiający prawdziwą Javę; nie instalowano
systemd ani reguł na serwerze użytkownika. Konfiguracja jego CMS/proxy/VPN i backupu
poza serwerem nadal wymaga odbioru administratora. Nie ma wdrożenia produkcyjnego.

24.12.2026 całą drogę przeszedł osobny serwer próbny z prawdziwym systemd, nginx i PostgreSQL 17:
[opis próby](../../docs/verification/2026-12-24-proba-publikacji.md).

## 9. Kopie nocne na Linuxie

Wzory systemd wymagają zainstalowania i pierwszego próbnego odtworzenia. Nie aktywują się po dodaniu do repozytorium.

- Wymagania obejmują Python 3.11 lub nowszy, narzędzia klienckie PostgreSQL zgodne z serwerem i wydzielone konto nclean-backup bez logowania. Zainstaluj skrypty w /opt/nclean-crm/tools jako pliki tylko do odczytu dla operatora. Załóż katalogi /var/backups/nclean-crm i /var/backups/nclean-cms z prawami 0700 dla operatora. Gdy są w nich już kopie zrobione przez administratora, przepisz je na to konto przez `chown -R nclean-backup:`, razem z ukrytym plikiem blokady. Nie umieszczaj ich w katalogu strony.
- W /etc/nclean-backup przygotuj ops.json na podstawie przykładu, pg_service.conf i pgpass (0600, właściciel nclean-backup). W tej kopii konfiguracji używaj tylko kont do odczytu. Uprawnienia do odtworzenia przydziel osobno na czas próby. Grant odczytu do katalogu uploads nie wymaga prawa zapisu.
- Dla CMS dopisz usługę libpq wskazującą bazę bloga. W /etc/nclean-backup/cms.conf wpisz osobne wiersze z poprawionymi wartościami poniżej.

```ini
PGSERVICE=nclean_cms_backup
CMS_BACKUP_DATABASE=nclean_cms
CMS_UPLOADS=/srv/nclean-cms/uploads
CMS_BACKUP_DIR=/var/backups/nclean-cms
```

- Przetestuj oba zadania ręcznie przed włączeniem timerów. Zainstaluj pliki .service oraz .timer w /etc/systemd/system i wykonaj daemon-reload. Użyj systemctl start dla obu usług. Potwierdź sukces w dzienniku i sprawdź odtworzenie w nowych bazach. Dla CRM użyj restore-check według sekcji powyżej, z aktualnym schematem zawierającym online_request. Dla CMS użyj `cms_backup.py check KOPIA nclean_restore_NAZWA NOWY_KATALOG` z kontem, które może tworzyć bazy. Polecenie porównuje sumy, odtwarza bazę i pliki osobno i wypisuje brakujące zdjęcia.
- Po decyzji o wdrożeniu uruchom `systemctl enable --now nclean-backup.timer nclean-cms-backup.timer`. CRM zaczyna o 03:15 i CMS o 03:30 czasu polskiego z opóźnieniem do pięciu minut. Persistent nadrabia opuszczone uruchomienia. Zrzut CMS i pliki są czytane kolejno. Na czas ich wykonywania wstrzymaj edycję i usuwanie plików lub skorzystaj ze spójnej migawki.
- Lokalne pliki są prywatne, bez szyfrowania przez skrypt. Ustal szyfrowane miejsce poza serwerem. Harmonogram nie zastępuje testu odzyskiwania.
- Kopie nocne nazywają się `auto-…` i porządkują się same. Zostaje 7 najnowszych i po jednej z 4 ostatnich tygodni. Przed każdą nową musi się zmieścić cała kopia i zostać 1 GB wolnego miejsca. Gdy go brakuje, znikają najstarsze kopie nocne, ale 2 zostają zawsze. Kopii `nclean-…` i `cms-…`, zrobionych ręcznie albo przed aktualizacją, skrypty nigdy nie kasują.
- Po udanej kopii w `/var/lib/nclean-backup` zmienia się data pliku `crm` albo `cms`. Pokazuje ją CRM po włączeniu `crm.backup.marks` w swoich ustawieniach. Gdy przez 3 dni nie ma nowej kopii, właściciel widzi ostrzeżenie na ekranie „Dziś”. Wpisz tylko kopie robione na tym serwerze.
