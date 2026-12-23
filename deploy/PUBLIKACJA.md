# Publikacja CRM i nowej strony oraz jej cofnięcie

Wykonuje osoba z dostępem do serwera, dopiero po decyzji właściciela. Dokument uzupełnia [RUNBOOK](ops/RUNBOOK.md), gdzie są role baz, sekrety, usługa i proxy.

## 1. Przed terminem

1. Właściciel potwierdził ceny usług, adres i godziny. Podstrony dywanów i materacy ruszają bez zdjęć realizacji. Porady na stronie materacy właściciel przeczytał (`docs/seo/ETAP-28.md`).
   Właściciel przeczytał też politykę prywatności i sprawdził trzy punkty z `docs/ETAP-27.md`.
2. Zapisz obecny obraz lub JAR strony, jej zmienne, konfigurację proxy i numer wersji CRM. Bez tego nie ma do czego wrócić.
3. Strona trzyma zdjęcia w `./uploads` względem katalogu startowego. W Dockerze jest to `/app/uploads`. Sprawdź, że to trwały katalog lub wolumen. Inaczej nowy kontener wystartuje bez zdjęć.
4. Proxy musi wysyłać do strony `X-Forwarded-Proto` i prawdziwy adres gościa w `X-Forwarded-For`. Strona ufa im tylko z sieci prywatnej. Bez tego limity i blokada logowania działają wspólnie dla wszystkich gości.
   Musi też przepuścić zdjęcia z telefonu. W nginx dodaj `client_max_body_size 80m;` dla `/posts` i `/manage`. Domyślny 1 MB odrzuca je, zanim dotrą do strony. Dla CRM pod `/crm` wystarczy `client_max_body_size 16m;`, jak w `deploy/nginx-crm-path-proxy.conf.example`. Bez tego klient nie wyśle zdjęcia w rezerwacji.
5. Ustaw na stronie zmienną `CMS_ALERT_EMAIL` z prywatnym adresem właściciela. Tam trafią ostrzeżenia o zablokowanym logowaniu. Adresu nie wpisuj do repozytorium. `CMS_CONTACT_EMAIL` jest potrzebne tylko wtedy, gdy zapytania mają iść na inny adres niż dotąd.
6. HSTS ustawia tylko proxy. Certyfikat musi się odnawiać sam.
7. Zrób i odtwórz obie kopie na próbę:

```bash
crm_ops.py --config /etc/nclean-crm/ops.json backup
crm_ops.py --config /etc/nclean-crm/ops.json restore-check --backup KOPIA.dump --database nclean_restore_proba1
PGSERVICE=nclean_cms_backup CMS_BACKUP_DATABASE=nclean_cms CMS_UPLOADS=/srv/nclean-cms/uploads CMS_BACKUP_DIR=/var/backups/nclean-cms cms_backup.py
PGSERVICE=nclean_cms_restore cms_backup.py check /var/backups/nclean-cms/cms-DATA nclean_restore_cms1 /var/tmp/proba-cms
```

`missing_images` ma być puste. Lista pokazuje zdjęcia użyte w treści, których nie ma w kopii. Narzędzia nigdy nie odtwarzają nad działającą bazą.

## 2. Publikacja

Wybierz spokojną godzinę. Do końca nie edytuj strony w panelu.

1. Świeża kopia CMS. Sprawdź jej sumy poleceniem `check`.
2. CRM: `crm_ops.py update`. Narzędzie samo robi kopię, podmienia program i sprawdza start. Migracje dochodzą do V40.
3. Baza strony: pierwszy raz `deploy/cms-contact-outbox.sql` i uprawnienia z `docs/skrzynka-zapytan.md`. Gdy kolejka już istnieje, tylko oba wiersze `ALTER TABLE` z tego pliku.
4. Nowa wersja strony, na razie bez `NCLEAN_CRM_CONTACTS`. Sprawdź stronę główną, blog, cztery podstrony usług, zdjęcia, `/sitemap.xml` i logowanie.
5. Włącz pobieranie zapytań w CRM, potem `NCLEAN_CRM_CONTACTS=true` na stronie. Wyślij jedno zapytanie próbne i sprawdź je w CRM oraz w poczcie.
6. Treść podstron i wpisów:

```bash
PGSERVICE=nclean_cms cms_content.py plan
PGSERVICE=nclean_cms cms_content.py apply /root/podstrony-przed.json
```

Uruchamiaj z pełnego repozytorium. Można podać na końcu adres jednej strony, na przykład `pranie-tapicerki-meblowej-wroclaw`. Strona zmieniona w panelu po przygotowaniu treści nie zostanie nadpisana.

7. Sprawdź całość jednym poleceniem. Tylko czyta stronę i na końcu wypisuje, co się nie zgadza:

```bash
python3 deploy/ops/check_site.py
```

Przed krokiem 6 dodaj `https://nclean.pl --bez-tresci`. Po publikacji ma być samo „OK”.

8. W Google Tag Managerze dodaj konwersje dla zdarzeń `nclean_telefon` i `nclean_zapytanie`. Opis w `docs/ETAP-26.md`.

## 3. Cofnięcie

Zawsze najmniejszy potrzebny krok. Kopii i starych baz nie kasuj.

| Problem | Co zrobić |
| --- | --- |
| Zła treść podstrony | `cms_content.py undo /root/podstrony-przed.json`. Odmówi, gdy ktoś zmienił stronę po wgraniu. |
| Strona nie działa | Wróć do poprzedniego obrazu lub JAR. Baza strony zostaje. Kolejka jest dodatkową tabelą, której stara wersja nie używa. |
| Zapytania nie dochodzą do CRM | `NCLEAN_CRM_CONTACTS=false`. Formularz znów działa tylko przez e-mail. Kolejki nie kasuj, CRM pobierze ją później. |
| CRM nie działa | `ln -sfn` na poprzednie wydanie i restart usługi. Baza zostaje w V40. |
| Uszkodzone dane CRM | Odtwórz kopię do nowej bazy, sprawdź ją, nadaj uprawnienia i dopiero przełącz połączenie. Nowsze wpisy przenieś ręcznie. |

Powrót programu CRM na bazę V37 sprawdzono dla wersji z V25. V38 dodaje tylko osobną tabelę z sumami kliknięć, V39 pięć usług w cenniku, a V40 osobną tabelę zapamiętanych urządzeń. Stara wersja działa i zapisuje, ale nie zna nowych źródeł klienta ani usuwania danych. To rozwiązanie na czas naprawy.

Po odtworzeniu starszej kopii wracają dane usunięte na prośbę klientów. Przed przełączeniem odczytaj listę z dotychczasowej bazy i usuń je ponownie w CRM:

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
| Kopie baz | 30 dni codziennych i 12 miesięcznych |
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

Sprawdź następnego dnia kopie obu baz, kolejkę zapytań i błędy 404 oraz 500 w proxy. W Search Console prześlij mapę strony. Porównanie wyników ma sens po 28 dniach.
