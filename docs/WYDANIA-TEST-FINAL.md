# TEST → FINAL: wersja kodu, ta sama trwała baza

## Najnowszy TEST — nowy panel strony i newsletter PoloNarko

Commit `a8d3db18189348013be977e3f96b6a5fdfd490cc`, gałąź `claude/etap-11`: TEST.14 z panelem
strony w nowym wyglądzie, newsletterem w panelu i dwiema poprawkami godzin w CRM.
Bez nowych migracji względem TEST.12.
[Zmiany i weryfikacja](verification/2026-12-25-test-15.md),
[aktualizacja i powrót na Windows krok po kroku](AKTUALIZACJA-KOMPUTERA.md).
Dotychczasowych tagów nie przesuwano, niczego nie wdrożono. Tag
`nclean-v0.1-test.15` nadaje właściciel, polecenia są w notatce o wydaniu.

Do publikacji strony służy nowszy commit `4676797774cb57a64447779ce8199e6f8d4892f2`: TEST.15 z
[sześcioma nowymi wpisami](ETAP-41.md). CRM jest w nim taki sam.

## Poprzedni TEST — strona o praniu kanapy i narożnika, lżejsze zdjęcia

Commit `45677ad0deac5eb33e9103adb7e1045b83d3c34d`, gałąź `claude/etap-11`: TEST.13 z poprawkami
po audycie SEO. [Zmiany i weryfikacja](verification/2026-12-24-test-14.md). Zastąpiony przez TEST.15,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — nowa strona pod szybką sprzedaż

Commit `14e64ecea954df9586edad20783597943e77f772`, gałąź `claude/etap-11`: TEST.12 z przebudowaną
stroną. [Zmiany i weryfikacja](verification/2026-12-24-test-13.md). Zastąpiony przez TEST.14,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — czytelniejszy CRM i strona, błędy widoczne przy polach

Commit `f4f727ae7b63fe193e0faf65b321e93d8940d8a1`, gałąź `claude/etap-11`: TEST.11 po przeglądzie
wyglądu i wygody. Bez nowych migracji względem TEST.11.
[Zmiany i weryfikacja](verification/2026-12-24-test-12.md). Zastąpiony przez TEST.13,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — żadne zgłoszenie nie ginie, wyjście po utracie hasła, Spring Boot 4

Commit `2495d178bbb45426d42a7fdf06fbb1a85351e4a5`, gałąź `claude/etap-11`: TEST.10 po nocnym
audycie i przejściu na Spring Boot 4. Bez nowych migracji względem TEST.10.
[Zmiany i weryfikacja](verification/2026-12-24-test-11.md). Zastąpiony przez TEST.12,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — kwoty i daty bez cichych pomyłek, praca bez myszy, wiadomości do klientów

Commit `a2315a51abef53d0e6775633a7e33e7c3d5bb1a9`, gałąź `claude/etap-11`: TEST.9 po przejrzeniu
każdego ekranu CRM na telefonie i na komputerze. Bez nowych migracji względem TEST.9.
[Zmiany i weryfikacja](verification/2026-12-23-test-10.md). Zastąpiony przez TEST.11,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — kopia danych raz dziennie i logowanie na telefonie

Commit `9a3fcf8b4fe1d7fd8b8ecd825dea2aae67c01f03`, gałąź `claude/etap-11`: TEST.8, w którym kopia danych
robi się sama, a wybrane urządzenie zostaje zalogowane przez 30 dni. Nowa migracja V40 dodaje osobną małą tabelę.
[Zmiany i weryfikacja](verification/2026-12-23-test-9.md). Zastąpiony przez TEST.10,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — szybsze ekrany, polskie liczby i test wszystkich ekranów

Commit `41a6c83ba6a2ab44bcdf0a0cae8d0f656a4cbf4f`, gałąź `claude/etap-11`: TEST.7 z poprawkami,
między innymi „Następne →” w Zleceniach przy ponad 25 zleceniach. Bez nowych migracji względem TEST.7.
[Zmiany i weryfikacja](verification/2026-12-23-test-8.md). Zastąpiony przez TEST.9,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — codzienna praca, zgłoszenia, wyniki sprzedaży i powrót

Commit `d564fecbe9a3ceb852e280a3808648c37aef4e38`, gałąź `claude/etap-11`: wszystkie zmiany CRM od TEST.6
i przygotowana nowa strona. Migracje V25–V39.
[Zmiany i weryfikacja](verification/2026-12-23-test-7.md). Zastąpiony przez TEST.8,
więc osobny tag nie jest potrzebny.

## Poprzedni TEST — wartości, powroty i rodzaj klienta

`nclean-v0.1-test.6`, gałąź `feat/customer-value-and-returning`: średnia i mediana
wartości według kategorii, statystyki powrotów i wybór prywatny/biznesowy
przy dodawaniu zlecenia. Nowa migracja V24 pozostawia stare typy nieustalone.
[Zasady i weryfikacja](verification/2026-11-22-customer-insights-test.md).
Wdrożenie wymaga backupu i przebudowy obrazu, z zachowaniem istniejącej bazy,
zewnętrznego wolumenu i `.local`. Dotychczasowych tagów nie przesuwano.

## Poprzedni TEST — źródła klientów

`nclean-v0.1-test.5`, gałąź `feat/customer-source-statistics`: słupki liczby
klientów, zleceń i przychodu według źródła pozyskania w Podsumowaniu.
Wspólny okres i tryb Plan/Wykonanie; bez nowych migracji i zmian danych.
[Zasady i weryfikacja](verification/2026-11-22-customer-sources-test.md).
Wdrożenie wymaga przebudowy obrazu aplikacji z zachowaniem bazy i `.local`.
Istniejące tagi TEST/FINAL pozostają niezmienione.

## Poprzedni TEST — standardy zleceń i godziny sprzętu

`nclean-v0.1-test.4`, gałąź `feat/job-equipment-usage`: obowiązkowa notatka
przy dodawaniu, opcjonalne imię, domyślna chemia i czas oraz szacowane godziny
sprzętu ze zleceń. Nowa migracja V23; istniejące tagi pozostają niezmienione.
[Zasady i weryfikacja](verification/2026-11-21-job-defaults-test.md).
Wdrożenie wymaga backupu oraz przebudowy obrazu z zachowaniem obecnego
podłączenia bazy, wolumenu i `.local`. Nie wykonano wdrożenia na komputerze właściciela.

## Poprzedni TEST — amortyzacja ekonomiczna

`nclean-v0.1-test.3`, gałąź `feat/economic-depreciation`: parametry i historia
amortyzacji sprzętu oraz opcjonalne uwzględnienie jej w Podsumowaniu i na ekranie
DZISIAJ. Nowa migracja V22; bez zapisywania dodatkowych wydatków.
[Zasady i weryfikacja](verification/2026-11-20-depreciation-test.md).
Poprzednie TEST/FINAL pozostają niezmienne. Instalacja PC wymaga backupu
oraz przebudowy obrazu z wybranego taga, z zachowaniem istniejącej bazy i `.local`.
To wydanie nie dodaje jeszcze automatycznego naliczania godzin ze zleceń.

## Kolejne wydanie TEST — sprzęt i serwis

`nclean-v0.1-test.2` rozszerza FINAL o działającą kartotekę sprzętu i pojazdów,
niezależne liczniki, historię i przeglądy na ekranie DZISIAJ oraz u ncLEANKA.
Gałąź: `feat/equipment-maintenance-test`. Nowa migracja: V21.
[Zakres i weryfikacja](verification/2026-11-19-equipment-test.md).

Poprzednie tagi TEST/FINAL i gałąź backupowa pozostają bez zmian. Nowy TEST
nie oznacza wdrożenia na komputerze właściciela. Aktualizacja istniejącej instalacji
wymaga backupu i przebudowy obrazu z tego taga, przy zachowaniu rzeczywistego
podłączenia PostgreSQL, dotychczasowego wolumenu i `.local`, zgodnie z procedurą poniżej.
Nie uruchamiaj inicjalizacji ani środowiska QA na bazie właściciela.

## Oznaczenia pierwszego wydania

| Etap | Nieprzesuwany tag Git | Commit |
| --- | --- | --- |
| TEST | `nclean-v0.1-test.15` (do nadania) | `a8d3db18189348013be977e3f96b6a5fdfd490cc` |
| TEST (poprzedni, bez tagu) | — | `45677ad0deac5eb33e9103adb7e1045b83d3c34d` |
| TEST (poprzedni, bez tagu) | — | `14e64ecea954df9586edad20783597943e77f772` |
| TEST (poprzedni, bez tagu) | — | `f4f727ae7b63fe193e0faf65b321e93d8940d8a1` |
| TEST (poprzedni, bez tagu) | — | `2495d178bbb45426d42a7fdf06fbb1a85351e4a5` |
| TEST (poprzedni, bez tagu) | — | `a2315a51abef53d0e6775633a7e33e7c3d5bb1a9` |
| TEST (poprzedni, bez tagu) | — | `9a3fcf8b4fe1d7fd8b8ecd825dea2aae67c01f03` |
| TEST (poprzedni, bez tagu) | — | `41a6c83ba6a2ab44bcdf0a0cae8d0f656a4cbf4f` |
| TEST (poprzedni, bez tagu) | — | `d564fecbe9a3ceb852e280a3808648c37aef4e38` |
| TEST (poprzedni z tagiem) | `nclean-v0.1-test.6` | `c1a2a9ba134ac5d3b5eedd86c227069f907c0376` |
| FINAL (historyczny) | `nclean-v0.1-final.1` | Odczytaj przez `git rev-parse 'nclean-v0.1-final.1^{commit}'` |

TEST jest istniejącym commitem sprawdzonym w poprzednim zadaniu: 192 testy bez błędów i pominięć oraz rzeczywista aplikacja w Chromium przy 360, 390, 768 i 1440 px. Wyniki: [raport weryfikacji](verification/2026-11-17-proste-rozliczenia.md).

FINAL tej pary zawiera **ten sam kod aplikacji, migracje i konfigurację kontenerów**. Dodaje instrukcję wydawania i aktualizacji. Nie tworzymy kolejnego sztucznego commita TEST ani nie usuwamy starej historii. Kolejne zmiany po tym wydaniu otrzymają własny punkt kontrolny i nowe oznaczenie wydania; tagi powyżej nie będą przesuwane.

Tag oznacza źródła w GitHubie, nie opublikowany obraz kontenera. Obraz trzeba zbudować z wybranego commita. Obrazy można nazwać SHA przez `CRM_PC_VERSION`; sama ta zmienna nie pobiera kodu.

## Co dzieje się z wpisanymi danymi

TEST nie jest demonstracją ani profilem testowym Springa. Działa normalna aplikacja z logowaniem, OWNER, CSRF i PostgreSQL. Można zapisywać zlecenia, zdjęcia, klientów, tankowania i pozostałe dane. Nie uruchamiaj skryptów QA ani profili DEMO/test na bazie właściciela.

W obsługiwanej instalacji `compose.pc.yaml` dane znajdują się w zewnętrznym wolumenie **`ncleancrm-pc-data`**. Hasła i konfiguracja są w istniejącym `.local`. Przejście z TEST na FINAL w **tej samej instalacji**, z zachowaniem wolumenu i sekretów, pozostawia wszystkie wpisy, także wprowadzone podczas TEST. Git nie przenosi ani nie czyści bazy. Fikcyjne wpisy nie znikną samodzielnie po przejściu na FINAL.

Ta zasada nie przenosi automatycznie danych ze starego `compose.yaml`, innego wolumenu ani innego komputera. Jeżeli obecna instalacja używa innego podłączenia bazy, najpierw ustal je i wykonaj backup. Nie uruchamiaj nowej pustej bazy jako zastępstwa; migracja jest opisana w [DOCKER-PC.md](DOCKER-PC.md#przeniesienie-danych-z-dotychczasowego-lokalnego-developmentu).

Nie usuwaj wolumenu, `.local`, bazy ani kontenera bazy jako sposobu aktualizacji. Nie używaj `down -v`, `volume prune`, `system prune --volumes`, resetu Docker Desktop, `git clean -fdx` ani ponownej inicjalizacji sekretów. Backup kopiuj również poza dysk komputera.

## Aktualizacja istniejącej instalacji PC przez PowerShell

Właściciel korzysta z [krótkiej instrukcji](AKTUALIZACJA-KOMPUTERA.md). Poniżej zasady dla osoby technicznej. Najnowsze wydanie to TEST.15; `main` jest starszy do czasu scalenia.

Wykonuj w **dotychczasowym katalogu instalacji** z oryginalnym `.local`. Sprawdź `git status --short` i zachowaj własne zmiany. Ustal, czy istniejący PostgreSQL rzeczywiście używa `ncleancrm-pc-data` i bazy `nclean_crm`. Nowy skrypt `Update` odrzuca inną konfigurację zamiast podłączać pusty wolumen.

Najpierw wykonaj backup narzędziem obecnie działającej instalacji:

```powershell
.\scripts\CRM-PC.ps1 -Action Backup
```

Sprawdź powodzenie i obecność `.dump` oraz `.sha256`; skopiuj je na inny nośnik. Jeżeli obecna instalacja nie ma tego narzędzia, użyj jej istniejącej procedury backupu. Nie inicjalizuj jej ponownie.

Wybór dokładnego commita wydania:

```powershell
git fetch origin claude/etap-11
$targetSha = 'a8d3db18189348013be977e3f96b6a5fdfd490cc'
Write-Host "Docelowy commit: $targetSha"
git switch --detach $targetSha
$env:CRM_PC_VERSION = (git rev-parse --short=12 HEAD).Trim()
.\scripts\CRM-PC.ps1 -Action Update
.\scripts\CRM-PC.ps1 -Action Status
```

`Update` sprawdza rzeczywisty mount istniejącej bazy i buduje obrazy, gdy poprzednia aplikacja nadal działa. Następnie zatrzymuje zapis, wykonuje kolejny backup i uruchamia przygotowane obrazy z tym samym wolumenem. Jeżeli stop/backup zawiedzie przed uruchomieniem migracji, próbuje wznowić poprzedni kontener bez jego odtwarzania. Po rozpoczęciu migracji nie cofa automatycznie kodu ani schematu.

Po starcie sprawdź logowanie, wcześniejsze zlecenie i zdjęcie, zamknięte dni oraz nowy zapis. Sam restart lub nowa etykieta starego obrazu nie aktualizują kodu. Odłączony HEAD jest zamierzony; nie wykonuj w nim `git pull`.

## Odzyskanie po nieudanej aktualizacji

Nie uruchamiaj starszego kodu na bazie z nowszymi migracjami. Najpierw `CRM-PC.ps1 -Action Rollback -BackupFile <kopia sprzed aktualizacji>` w nowym kodzie, potem `git switch --detach` na poprzednią wersję i jej `Update`. `Rollback` sprawdza sumę kopii, zapisuje kopię obecnego stanu, odtwarza dane do nowej bazy i dopiero wtedy jedną transakcją zamienia nazwy. Dotychczasowa baza zostaje jako `nclean_before_rollback_...`; wolumen i sekrety się nie zmieniają. Brak danych po starcie oznacza konieczność sprawdzenia podłączenia bazy, nigdy ponownej inicjalizacji ani kasowania wolumenu.

Polecenia dotyczą wyłącznie istniejącej instalacji PC. Nie łącz się z produkcyjną bazą nclean.pl. Instrukcje historycznych wydań w Git nie są poleceniem cofnięcia bieżącej instalacji.
