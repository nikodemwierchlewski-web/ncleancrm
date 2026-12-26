# Publikacja CRM i nowej strony oraz jej cofnięcie

Wykonuje osoba z dostępem do serwera, dopiero po decyzji właściciela. Dokument uzupełnia [RUNBOOK](ops/RUNBOOK.md), gdzie są konta baz, sekrety, usługa i proxy.

Wszystkie kroki, razem z cofnięciem i powrotem z kopii, przećwiczono na osobnym serwerze próbnym z fikcyjnymi danymi: [próba z 24.12.2026](../docs/verification/2026-12-24-proba-publikacji.md).

## 0. Zbuduj oba programy

Potrzebne są JDK 17 i Node 20 lub nowszy. Można to zrobić na innym komputerze i przesłać na serwer same pliki JAR.

```bash
git clone https://github.com/nikodemwierchlewski-web/ncleancrm && cd ncleancrm
git checkout WYDANIE                 # numer z wiadomości od właściciela
./mvnw -B -DskipTests package        # CRM: target/nclean-crm-0.0.1-SNAPSHOT.jar
cd handoff/CMS
npm ci && npm run build              # style strony; bez tego kroku strona nie ma wyglądu
./mvnw -B -DskipTests package        # strona: target/Nclean-blog-app-0.0.1-SNAPSHOT.jar
```

Gdy strona działa w Dockerze, `docker build handoff/CMS` robi te same kroki sam.

## 1. Przed terminem

1. Właściciel potwierdził ceny usług, adres i godziny. Podstrony dywanów i materacy ruszają bez zdjęć realizacji. Porady na stronie materacy właściciel przeczytał (`docs/seo/ETAP-28.md`).
   Właściciel przeczytał też politykę prywatności i sprawdził trzy punkty z `docs/ETAP-27.md`.
2. Zapisz obecny obraz lub JAR strony, jej zmienne, konfigurację proxy i numer wersji CRM. Bez tego nie ma do czego wrócić.
3. Strona trzyma zdjęcia w `./uploads` względem katalogu startowego. W Dockerze jest to `/app/uploads`. Sprawdź, że to trwały katalog lub wolumen. Inaczej nowy kontener wystartuje bez zdjęć.
   Gdy strona działa jako usługa systemd, dodaj jej `Environment=LANG=C.UTF-8`. Bez tego zdjęcia z polskimi literami w nazwie dają błąd 404.
   Pamięć: CRM i strona biorą zwykle po ok. 0,5 GB, a przy tłoku i dużych zdjęciach do 1 GB. Obu ustaw `-Xmx512m`, tak jak w `deploy/nclean-crm.service.example`. Przy 2 GB RAM dodaj plik wymiany (swap).
4. Proxy musi wysyłać do strony `X-Forwarded-Proto` i prawdziwy adres gościa w `X-Forwarded-For`. Strona ufa im tylko z sieci prywatnej. Bez tego limity i blokada logowania działają wspólnie dla wszystkich gości.
   Musi też przepuścić zdjęcia z telefonu. Domyślny limit nginx, 1 MB, odrzuca je, zanim dotrą do strony. Dla panelu dodaj przed `location /`:

   ```nginx
   location ~ ^/(posts|manage)(/|$) {
       client_max_body_size 80m;
       # tu te same wiersze proxy_pass i proxy_set_header co w location /
   }
   ```

   Limit dla CRM jest w `deploy/nginx-crm-path-proxy.conf.example`, podmienisz go w kroku 2.2.
   Gdy przed stroną stoi Nginx Proxy Manager, panel jest już przygotowany na duże zdjęcia. Zamiast tego punktu zrób to, co opisuje „Nginx Proxy Manager” pod listą kroków.
5. Ustaw na stronie zmienną `CMS_ALERT_EMAIL` z prywatnym adresem właściciela. Tam trafią ostrzeżenia o zablokowanym logowaniu. Adresu nie wpisuj do repozytorium. `CMS_CONTACT_EMAIL` jest potrzebne tylko wtedy, gdy zapytania mają iść na inny adres niż dotąd.
6. HSTS ustawia tylko proxy. Certyfikat musi się odnawiać sam. Zainstaluj też zaległe poprawki systemu, w tym PostgreSQL 17.12 lub nowszy z serii 17.
7. Przygotuj konta do kopii strony. W `deploy/ops/strona-uprawnienia.sql` wpisz konto, którym strona łączy się z bazą, i uruchom plik. Połączenia opisuje `deploy/ops/pg_service.conf.example`, hasła są w `pgpass`.

```bash
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_cms < deploy/ops/strona-uprawnienia.sql
```

8. Zrób i odtwórz obie kopie na próbę. Najpierw skopiuj na serwer nowe narzędzia. Starsze `crm_ops.py` kończyło aktualizację zatrzymanym CRM.
   Dalej `crm_ops.py` i `cms_backup.py` oznaczają `python3 /opt/nclean-crm/tools/…`, a `cms_content.py` i `check_site.py` `python3 deploy/ops/…` z katalogu repozytorium.

```bash
install -m 644 deploy/ops/*.py /opt/nclean-crm/tools/
export PGSERVICEFILE=/etc/nclean-crm/pg_service.conf PGPASSFILE=/etc/nclean-crm/pgpass
crm_ops.py --config /etc/nclean-crm/ops.json backup
crm_ops.py --config /etc/nclean-crm/ops.json restore-check --backup KOPIA.dump --database nclean_restore_proba1
PGSERVICE=nclean_cms_backup CMS_BACKUP_DATABASE=nclean_cms CMS_UPLOADS=/srv/nclean-cms/uploads CMS_BACKUP_DIR=/var/backups/nclean-cms cms_backup.py
PGSERVICE=nclean_cms_restore cms_backup.py check /var/backups/nclean-cms/cms-DATA nclean_restore_cms1 /var/tmp/proba-cms
```

`missing_images` ma być puste. Lista pokazuje zdjęcia użyte w treści, których nie ma w kopii. Narzędzia nigdy nie odtwarzają nad działającą bazą.

9. Zapisz, jak strona wygląda dla Google teraz. Narzędzie tylko ją czyta. Bez tego pliku nie będzie z czym porównać nowej wersji. Zrób to przed krokiem 2.4 i trzymaj plik do końca kontroli po 28 dniach.

```bash
python3 deploy/ops/seo_guard.py zapisz /root/google-przed.json
```

## 2. Publikacja

Wybierz spokojną godzinę. Do końca nie edytuj strony w panelu.

1. Świeża kopia CMS. Sprawdź jej sumy poleceniem `check`.
2. CRM. Narzędzie samo robi kopię, podmienia program i sprawdza start. Migracje dochodzą do V46.

```bash
crm_ops.py --config /etc/nclean-crm/ops.json update --jar CRM.jar --release WYDANIE --sha256 "$(sha256sum CRM.jar | cut -d' ' -f1)"
```

   Właściciel prowadzi zlecenia w CRM na swoim komputerze? Przenieś je teraz, opis jest pod listą kroków.
   Podmień też trzy fragmenty nginx na nowe `deploy/nginx-crm-path*.conf.example`, sprawdź `nginx -t` i przeładuj nginx. Ze starym limitem klient nie wyśle zdjęcia w rezerwacji. Dla Nginx Proxy Managera są osobne kroki niżej.
3. Baza strony. Pierwszy raz uruchom oba pliki, w tej kolejności. Gdy kolejka zapytań już istnieje, z pierwszego weź tylko oba wiersze `ALTER TABLE`.

```bash
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_cms < deploy/cms-contact-outbox.sql
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_cms < deploy/ops/strona-uprawnienia.sql
```

   Od razu zrób jeszcze jedną kopię strony, jak w kroku 1. Drugi plik daje kontu kopii dostęp do nowej tabeli. Bez niego nocne kopie strony przestałyby powstawać.
4. Nowa wersja strony, na razie bez `NCLEAN_CRM_CONTACTS`. Sprawdź stronę główną, blog, cztery podstrony usług, zdjęcia, `/sitemap.xml` i logowanie.
5. Połączenia strony z CRM. W `/etc/nclean-crm/secrets.properties` odkomentuj potrzebne części z końca `deploy/secrets.properties.example` i uruchom CRM ponownie. Potem dopisz do ustawień strony `NCLEAN_CRM_CONTACTS=true`. Wyślij jedno zapytanie próbne. Po pół minuty ma być w CRM i w poczcie.
   Rezerwacje na stronie włącza `NCLEAN_CRM_CALENDAR=true`, po ustawieniu godzin w CRM. Razem z nimi włącz e-mail o nowej rezerwacji (`crm.booking.email` i skrzynka pocztowa), bo bez niego właściciel zobaczy ją dopiero po otwarciu CRM. Wyślij próbną rezerwację i sprawdź, czy e-mail przyszedł. Panel strony bez drugiego logowania opisuje `docs/integracja-blog.md`. Potrzebne są dwie zmienne strony: `NCLEAN_CRM_OWNER_ID` i `NCLEAN_CRM_SITE_ENABLED=true`. Bez drugiej właściciel po wejściu z CRM zobaczy tylko wpisy, bez usług, podstron i newslettera.
6. Treść podstron i wpisów:

Najpierw rozpakuj do `KATALOG_UPLOADS` paczkę `zdjecia-aut.zip` od właściciela (12 zdjęć: 6 do strony mycia aut i 6 do polerowania lakieru). Nie ma jej w repozytorium. Bez niej pierwsze polecenie się zatrzyma i wypisze brakujące pliki.

```bash
cms_content.py photos KATALOG_UPLOADS
PGSERVICE=nclean_cms cms_content.py plan
PGSERVICE=nclean_cms cms_content.py apply /root/podstrony-przed.json
```

`KATALOG_UPLOADS` to katalog ze zdjęciami strony, ten sam co `CMS_UPLOADS` w kopiach. Pierwsze polecenie kopiuje w nim zdjęcia do nowych wpisów i do stron osiedli (po 3 na osiedle) pod dobrymi nazwami. Kopie dla osiedli dostają opis EXIF, a dane z telefonu znikają. Dawnych plików nie rusza. Uruchom je przed `apply`, bo nowe strony osiedli pokazują już te kopie.

Można podać na końcu adres jednej strony, na przykład `pranie-tapicerki-meblowej-wroclaw`. Strona zmieniona w panelu po przygotowaniu treści nie zostanie nadpisana.

   Potem właściciel wpisuje nazwę, adres i NIP w panelu strony, zakładka „Firma”, i włącza co najmniej nazwę i adres. Bez tego polityka prywatności nie mówi, kto odpowiada za dane. Tych danych nie ma w repozytorium.
   W zakładce „Opinie” właściciel dodaje, poprawia i usuwa opinie klientów. Do każdej wkleja link do oryginału w Google albo na Facebooku. Przed pierwszym zapisem strona pokazuje opinie z wydania.

7. Sprawdź całość jednym poleceniem. Tylko czyta stronę i na końcu wypisuje, co się nie zgadza:

```bash
python3 deploy/ops/check_site.py
```

Przed krokiem 6 dodaj `https://nclean.pl --bez-tresci`. Po publikacji ma być samo „OK”.

   Potem porównaj stronę z zapisem sprzed publikacji:

```bash
python3 deploy/ops/seo_guard.py porownaj /root/google-przed.json
```

   Na końcu ma być „Błędów: 0”. BŁĄD oznacza zgubiony adres, nagłówek, frazę albo dużą część treści. Napraw go od razu albo cofnij publikację. UWAGA to zamierzona zmiana, na przykład nowy tytuł, i wystarczy ją przejrzeć.

8. Włącz nocne kopie. Konta i pliki, których potrzebują, opisuje część 9 w [RUNBOOK](ops/RUNBOOK.md). Miejsce na dysku pilnuje się samo: zostaje 7 najnowszych kopii i po jednej z 4 ostatnich tygodni.

```bash
install -m 644 deploy/ops/nclean-*.service deploy/ops/nclean-*.timer /etc/systemd/system/
systemctl daemon-reload
systemctl start nclean-backup nclean-cms-backup      # pierwsze kopie od razu
systemctl enable --now nclean-backup.timer nclean-cms-backup.timer
```

   Potem odkomentuj `crm.backup.marks` w `/etc/nclean-crm/secrets.properties` i uruchom CRM ponownie. Właściciel zobaczy datę ostatniej kopii w Ustawieniach, „Dane klientów”. Gdy przez 3 dni nie zrobi się nowa, ostrzeże go ekran „Dziś”.
   Raz na dobę przenoś najnowsze kopie zaszyfrowane poza ten serwer. Awaria jego dysku zabrałaby bazę razem z kopiami.

9. W Google Tag Managerze dodaj konwersje dla zdarzeń `nclean_telefon` i `nclean_zapytanie`. Opis w `docs/ETAP-26.md`.

### Nginx Proxy Manager

Tylko gdy stoi przed stroną, zamiast ręcznej zmiany plików nginx. Sprawdzono na próbnym serwerze: wersja 2.17.1 w osobnym kontenerze, certyfikat, CRM jako zwykły program na serwerze.

1. W ustawieniach hosta nclean.pl wyłącz **Cache Assets**. Ta opcja zabiera wszystkie pliki `.js`, `.css` i zdjęcia z `/crm` i szuka ich na stronie głównej. W próbie kalendarz rezerwacji przez to się nie wczytał (404). Strona sama ustawia przeglądarkom czas przechowywania plików i sama je kompresuje, więc nic nie zwolni.
2. Nie dodawaj `/crm` w zakładce **Custom locations**. Taki wpis pomija limity prób logowania i rezerwacji.
3. Domyślnie CRM słucha na `127.0.0.1`, a tam kontener NPM go nie widzi. Podaj mu prywatny adres sieci Dockera, zwykle `172.17.0.1` (pokazuje go `ip -4 addr show docker0`), nigdy publiczny. W `/etc/nclean-crm/secrets.properties` dopisz `server.address=172.17.0.1`, w `/etc/nclean-crm/ops.json` zmień adres w `health_url` i uruchom CRM ponownie. Zapora serwera musi przepuścić kontenery na port 8081, ale nie internet.
4. Przygotuj trzy pliki. `ADRES_CRM` to w tym przykładzie `172.17.0.1:8081`. `DANE_NPM` to katalog serwera podłączony w NPM jako `/data`.

```bash
mkdir -p DANE_NPM/nginx/custom
cp deploy/nginx-crm-path.http.conf.example DANE_NPM/nginx/custom/http_top.conf
sed 's#http://127.0.0.1:8081#http://ADRES_CRM#' deploy/nginx-crm-path-proxy.conf.example > DANE_NPM/nginx/custom/nclean-crm-proxy.conf
sed 's#/etc/nginx/snippets/nclean-crm-path-proxy.conf#/data/nginx/custom/nclean-crm-proxy.conf#; s#/var/log/nginx/#/data/logs/#' deploy/nginx-crm-path.locations.conf.example
```

   Gdy `http_top.conf` już istnieje, dopisz do niego, nie zastępuj.
5. Wynik ostatniego polecenia wklej w zakładkę **Advanced** hosta nclean.pl i zapisz. Uruchom `docker exec KONTENER_NPM nginx -t`, potem `docker exec KONTENER_NPM nginx -s reload`.
6. Sprawdź: `/crm/js/nclean-calendar.js` i `/crm/login` dają 200, `/crm/internal/cms-session` daje 404, a siódme szybkie wejście na `/crm/login` daje 429.

Cofnięcie: skasuj wklejony tekst i włącz z powrotem Cache Assets.

### Przeniesienie danych z CRM na komputerze

Zrób to po kroku 2, a przed krokiem 5. Dane z komputera zastępują dane CRM na serwerze, nie łączą się z nimi.

1. Właściciel kończy wpisywanie i na komputerze uruchamia `.\scripts\CRM-PC.ps1 -Action Backup`, a potem `-Action Stop`. Od tej chwili nie wpisuje tam nic nowego. Wydanie na komputerze nie może być nowsze niż na serwerze.
2. Przekazuje plik `.dump` i leżący obok `.sha256` z folderu `.local\pc-backups`. Są w nim dane klientów, więc tylko pendrive albo SFTP, bez poczty i komunikatorów.
3. Na serwerze:

```bash
systemctl stop nclean-crm
crm_ops.py --config /etc/nclean-crm/ops.json restore-check --backup KOPIA.dump --database nclean_restore_komputer
sudo -u postgres psql -c 'ALTER DATABASE nclean_crm RENAME TO nclean_crm_sprzed_przeniesienia' -c 'ALTER DATABASE nclean_restore_komputer RENAME TO nclean_crm'
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_crm < deploy/ops/crm-uprawnienia.sql
systemctl start nclean-crm
```

4. Właściciel loguje się hasłem z serwera i porównuje ostatnie zlecenie, zdjęcie i liczbę klientów. Liczbę zleceń i zdjęć wypisuje też `restore-check`.

Dotychczasowe dane z serwera zostają w bazie `nclean_crm_sprzed_przeniesienia`.

## 3. Cofnięcie

Zawsze najmniejszy potrzebny krok. Kopii i starych baz nie kasuj.

| Problem | Co zrobić |
| --- | --- |
| Zła treść podstrony | `cms_content.py undo /root/podstrony-przed.json` cofa całość. Z adresem na końcu, na przykład `pranie-tapicerki-krzyki`, cofa tylko tę jedną. Odmówi, gdy ktoś zmienił stronę po wgraniu. |
| Strona działa, ale po 14 lub 28 dniach wyraźnie traci w Google | Ustal, które adresy. Dla jednej podstrony lub wpisu cofnij treść, jak wyżej. Dla całej strony wróć do poprzedniego obrazu lub JAR, wtedy wraca też stary wygląd. |
| Strona nie działa | Wróć do poprzedniego obrazu lub JAR. Baza strony zostaje. Kolejka jest dodatkową tabelą, której stara wersja nie używa. |
| Zapytania nie dochodzą do CRM | `NCLEAN_CRM_CONTACTS=false`. Formularz znów działa tylko przez e-mail. Kolejki nie kasuj, CRM pobierze ją później. |
| CRM nie działa | `ln -sfn /opt/nclean-crm/releases/POPRZEDNIE /opt/nclean-crm/current` i `systemctl restart nclean-crm`. Baza zostaje w V46. |
| Uszkodzone dane CRM albo strony | Powrót z kopii, niżej. |

Sprawdzono powrót programu z V24 na bazę V41. Stara wersja działa i zapisuje, ale nie zna nowych źródeł klienta ani usuwania danych. To rozwiązanie na czas naprawy.

### Powrót z kopii: CRM

Dotychczasowa baza zostaje pod inną nazwą, a odtworzona dostaje jej nazwę. Dzięki temu nie zmieniasz żadnego pliku ustawień i nocne kopie działają dalej.

```bash
systemctl stop nclean-crm
crm_ops.py --config /etc/nclean-crm/ops.json restore-check --backup KOPIA.dump --database nclean_restore_powrot
sudo -u postgres psql -c 'ALTER DATABASE nclean_crm RENAME TO nclean_crm_stara' -c 'ALTER DATABASE nclean_restore_powrot RENAME TO nclean_crm'
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_crm < deploy/ops/crm-uprawnienia.sql
systemctl start nclean-crm
```

Bez pliku z uprawnieniami CRM nie wstanie i zapisze w dzienniku `permission denied`. Wpisy z czasu po kopii są w bazie `nclean_crm_stara`, przenieś je ręcznie. Zapytania ze strony są tam w tabeli `contact_inquiry`, a także w poczcie.

### Powrót z kopii: strona

```bash
systemctl stop nclean-cms
PGSERVICE=nclean_cms_restore cms_backup.py check /var/backups/nclean-cms/cms-DATA nclean_restore_strona /srv/nclean-cms/odtworzone
sudo -u postgres psql -c 'ALTER DATABASE nclean_cms RENAME TO nclean_cms_stara' -c 'ALTER DATABASE nclean_restore_strona RENAME TO nclean_cms'
sudo -u postgres psql -d nclean_cms -c 'REASSIGN OWNED BY nclean_cms_restore TO KONTO_STRONY'
sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_cms < deploy/ops/strona-uprawnienia.sql
mv /srv/nclean-cms/uploads /srv/nclean-cms/uploads-stare
mv /srv/nclean-cms/odtworzone/uploads /srv/nclean-cms/uploads
chown -R KONTO_SYSTEMOWE: /srv/nclean-cms/uploads
systemctl start nclean-cms
```

Gdy strona działa w Dockerze, podmień zawartość jej wolumenu ze zdjęciami. Na końcu uruchom `check_site.py` i zrób jedną kopię strony.

### Dane usunięte na prośbę klienta

Po odtworzeniu starszej kopii wracają też dane usunięte na prośbę klientów. Odczytaj listę z dotychczasowej bazy i usuń je ponownie w CRM:

```sql
SELECT kind,customer_id,received_before,created_at FROM data_erasure ORDER BY id;
```

W CRM uruchomionym na odtworzonej bazie kliknij też Ustawienia → „Zalogowane urządzenia” → „Wyloguj wszystkie urządzenia”. Stara kopia mogłaby znów wpuścić zgubiony telefon.

## 4. Dane klientów

CRM nie usuwa niczego sam. Właściciel robi to w Ustawieniach, „Dane klientów”, albo na dole kartoteki.

Okres dla starych zapytań ustalił właściciel. Pozostałe to propozycje, do jego decyzji i sprawdzenia z księgową lub prawnikiem:

| Dane | Okres |
| --- | --- |
| Zamknięte zapytania i odrzucone rezerwacje ze zdjęciami | 12 miesięcy, ustalone |
| Kontakty z formularza w bazie strony (`email_clients`) | 12 miesięcy, jak wyżej |
| Kartoteki i zdjęcia z wizyt | Do prośby klienta lub 3 lata po ostatniej wizycie |
| Nocne kopie baz | 7 najnowszych i po jednej z 4 ostatnich tygodni, starsze kasują się same |
| Kopie zrobione ręcznie i przed aktualizacją | Do ręcznego skasowania, gdy nowa wersja działa dobrze od miesiąca |
| Logi proxy | 30 dni |

Strona zapisuje też kontakt z każdego formularza w tabeli `email_clients`, a zapytanie jest w skrzynce pocztowej. Raz w miesiącu, po świeżej kopii, usuń w bazie strony stare kontakty. Wpisy sprzed publikacji mają datę publikacji:

```sql
DELETE FROM email_clients WHERE created_at < now() - interval '12 months';
```

Na prośbę klienta usuń od razu oba:

```sql
DELETE FROM email_clients WHERE lower(email)=lower('ADRES') OR right(regexp_replace(telephone,'[^0-9]','','g'),9)='OSTATNIE_9_CYFR';
```

## 5. Po publikacji

Sprawdź następnego dnia kopie obu baz, kolejkę zapytań i błędy 404 oraz 500 w proxy. W Search Console prześlij mapę strony i poproś o zindeksowanie strony głównej, czterech nowych stron (`/wroclaw/pranie-kanapy-i-naroznika-wroclaw`, `/wroclaw/mobilne-mycie-samochodu-wroclaw`, `/wroclaw/polerowanie-lakieru-wroclaw`, `/wroclaw/pranie-tapicerki-okolice-wroclawia`), pozostałych usług i `/cennik`.

Po 7, 14 i 28 dniach uruchom `seo_guard.py porownaj` jeszcze raz i zajrzyj do „Skuteczności” w Search Console, osobno dla telefonu i komputera. Wahania w pierwszych tygodniach są normalne. Porównanie okresów ma sens po 28 dniach. Eksport z Search Console można sprawdzić poleceniem `seo_guard.py zapytania /root/google-przed.json EKSPORT.xlsx`. Pokaże zapytania, których słowa zeszły z widocznych miejsc. Pliku z eksportem nie wkładaj do repozytorium.
