# Blog i kalendarz NClean

Kod CMS pasuje do ZIP o SHA-256 `80217c0de765204b8aa1d67ef9d42c9af0f8bf678d5c560e97dbd80c7500421e`.
W czystej kopii CMS użyj `git apply --check /ścieżka/nclean-cms.patch`, potem `git apply /ścieżka/nclean-cms.patch`. Nie nakładaj poprawki ponownie na zmienione źródła.

## Prywatny dostęp do bloga

Domyślnie integracja jest wyłączona. Wariant dla aplikacji na tym samym zaufanym hoście i w tej samej przestrzeni sieciowej. CMS działa w /, CRM w /crm, publicznie tylko HTTPS. Osobne kontenery z niezależnym localhost wymagają innego połączenia. Nie wystawiaj portu weryfikacji w internecie. Przykład Nginx blokuje publiczną ścieżkę weryfikacji.

Przed włączeniem usuń historyczne sekrety z konfiguracji CMS, wymień je u dostawców i sprawdź inicjalizację kont oraz bazę. CMS otrzyma cookie sesji CRM dla całej domeny bieżącego hosta. Wszystkie aplikacje na tym hoście muszą być zaufane. Nie loguj nagłówków Cookie. Nie współdziel cache panelu ani odpowiedzi z sesją. Użyj oddzielnych nazw sesji i nie ustawiaj Domain na domenę nadrzędną.

1. W CRM uruchomionym według `deploy/nclean-crm.service.example` dopisz do `/etc/nclean-crm/secrets.properties` wiersze `crm.cms.enabled=true` i `server.servlet.session.cookie.path=/`. Uruchom CRM ponownie. Przed zmianą usuń dotychczasowe cookie z Path=/crm i zaloguj się ponownie.
2. W CMS ustaw zmienną `NCLEAN_CRM_OWNER_ID` (właściwość `nclean.crm.owner-id`) na zweryfikowane liczbowe ID istniejącego, aktywnego konta ROLE_ADMIN, które jest autorem wpisów. Domyślne 0 wyłącza połączenie. Opcjonalne `nclean.crm.port` domyślnie wynosi 8081. Nie zakładaj ID na podstawie kolejności rekordów.
3. Wejdź w CRM → Więcej → Strona i blog. Przy każdym obsługiwanym żądaniu panelu CMS przesyła tylko cookie NCLEAN_CRM_SESSION do lokalnego CRM. Wymaga odpowiedzi 204 z potwierdzeniem OWNER. Przy odmowie pozostaje zwykłe logowanie CMS. Wcześniejsza niezależna sesja CMS ma pierwszeństwo, więc wyloguj ją przed testem.
4. Sprawdź listę, utworzenie i edycję własnego szkicu na kopii bazy. Wyloguj się w CRM i ponownie otwórz /panel-blog. Dostęp przez CRM powinien zniknąć. Wylogowanie CRM nie kończy niezależnego logowania CMS. Wycofanie wymaga wyzerowania ID, wyłączenia flagi CRM, przywrócenia ścieżki cookie i usunięcia poprzednich ciasteczek.

## Kalendarz

Osobne przełączniki. Pozostaw oba wyłączone do decyzji o udostępnieniu. Po ustawieniu godzin, usług i rejonów sprawdź prywatnie /crm/rezerwacja jako właściciel. Włączenie dla klientów wymaga `crm.online.public=true` w `secrets.properties` CRM i zmiennej `NCLEAN_CRM_CALENDAR=true` w CMS. Nie dodawaj drugiego skryptu przez Nginx lub instalator. Formularz /send-email pozostaje osobną ścieżką. Zobacz rezerwacje-online.md.

## Testy bez uruchamiania CMS

W CMS wykonaj `sh mvnw -Dspring.config.name=isolated-test -Dtest=CrmBridgeTest test`. Test korzysta z lokalnej imitacji odpowiedzi CRM i atrap usług. W katalogu CRM uruchom `node scripts/check-home-calendar.cjs ../cms/target/home-calendar-test.html` z dostępnym jsdom. Weryfikacja obejmuje szablon i symulowane terminy. Nie zastępuje próby obu aplikacji za docelowym proxy.

## Zabezpieczenia przed startem

Na świeżej kopii archiwum po nałożeniu nclean-cms.patch wykonaj z katalogu CRM `python3 deploy/cms-security/apply.py ../cms`. Skrypt porównuje zawartość plików z wersją bazową i odmawia nadpisania innych wersji. Nie uruchamiaj go na działającym serwerze. Na kopii z już naniesionym etapem 8 pomiń ten krok.

Wymień ujawnione wcześniej dane poczty, kont i bazy. Nie przywracaj historycznych plików .env. Ustaw CMS_MAIL_USERNAME, CMS_MAIL_PASSWORD i standardowe SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD poza repozytorium. Domyślne cookie CMS wymaga HTTPS. CMS_SECURE_COOKIE=false jest opcją tylko dla lokalnej próby HTTP. Schemat CMS wymaga wcześniejszego przygotowania i sprawdzenia na kopii bazy. Hibernate tylko waliduje, a kod startowy nie tworzy konta z hasłem ani domyślnego newslettera.

Przed migracją zweryfikuj istniejącego właściciela oraz jego role. Niektóre ekrany CMS wymagają ROLE_USER, a integracja bloga i masowa wysyłka wymagają ROLE_ADMIN. Nie przyznawaj roli na podstawie samego adresu e-mail. Domyślny zakres integracji obejmuje wyłącznie edycję bloga. Limit formularzy wynosi 5 prób na minutę na adres i proces CMS. Zadbaj, by zaufany serwer pośredniczący nadpisywał nagłówki i aplikacja otrzymywała prawdziwy adres klienta tylko od niego. Zweryfikuj adresy dwóch klientów przed uruchomieniem. W CRM zastosuj istniejące limity Nginx dla rezerwacji i logowania. Zadania kopii opisuje deploy/ops/RUNBOOK.md.

## Etap 8B.1 i zarządzanie treścią z CRM

Na czystej kopii po etapie 8, czyli po nclean-cms.patch i cms-security/apply.py, uruchom w katalogu CMS kolejno poniższe polecenia.

```sh
git apply --check ../crm/deploy/nclean-cms-8b.patch
git apply ../crm/deploy/nclean-cms-8b.patch
```

Nie nakładaj poprawki ponownie na zmienione źródła. Poprawka obejmuje kontrolery, szablony i skrypty JS. Wdrażaj je razem i odśwież cache. Zachowaj kopię poprzedniego wydania. Nie przywracaj formularzy GET.

Po wcześniejszym skonfigurowaniu konta i sesji ustaw w CMS zmienną `NCLEAN_CRM_SITE_ENABLED=true`, jeśli właściciel ma edytować oferty, podstrony oraz sekcje strony głównej i prowadzić newsletter ([etap 39](ETAP-39.md)). Domyślna wartość false zachowuje dostęp tylko do bloga. Zmiana flagi wymaga restartu CMS. Weryfikuj sesję na tym samym hoście z właściwą ścieżką cookie. W CRM wejdź w Więcej → Strona i blog. Wylogowanie właściciela powinno zamknąć dostęp przy kolejnym żądaniu.

Administrator CMS zachowuje obsługę newslettera, eksportów i treści. Rola CRM_SITE obejmuje to samo. Zwykły użytkownik CMS ma dostęp do własnych wpisów i profilu. Role CRM_BLOG i CRM_SITE są tymczasowe. Nie przypisuj ich kontom w bazie. Operacje usunięcia oferty i podstrony wymagają POST z CSRF oraz ADMIN lub CRM_SITE. Tak samo usunięcie kontaktu z newslettera i wysyłka wiadomości. Nie rozszerzaj uprawnień użytkowników masowo.

Przed wdrożeniem sprawdź adresy publiczne na kopii docelowej bazy, dodatkowe endpointy poza archiwum, dostęp do obrazów i działanie integracji pocztowej. Trasy spoza listy dozwolonych są domyślnie blokowane. Testy obejmują fikcyjne dane CMS. Scenariusz scripts/booking-e2e/test.py wysyła żądanie usunięcia fikcyjnej podstrony z użyciem atrap usług w Stage7hIT. Używaj go tylko w izolowanym środowisku testowym.

## Formularze kontaktowe

Po etapie 8B przejdź do [konfiguracji skrzynki wycen](skrzynka-zapytan.md).
