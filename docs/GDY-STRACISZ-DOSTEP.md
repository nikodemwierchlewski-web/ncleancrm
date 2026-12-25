# Gdy stracisz dostęp do CRM na komputerze

Zapomniane hasło, skasowany folder CRM albo nowy komputer. Dla CRM uruchamianego przez `scripts\CRM-PC.ps1` na Windows. Żadne z tych poleceń nie kasuje danych.

Skrypt poprosi dwa razy o nowe hasło. Ma mieć co najmniej 12 znaków, a podczas wpisywania nic się nie pokazuje. Login to zawsze `local-owner`.

Gdy Windows nie pozwala uruchomić skryptu, wpisz w tym samym oknie `Set-ExecutionPolicy -Scope Process RemoteSigned -Force`.

## Za dużo błędnych haseł

Po 10 błędnych hasłach z jednego adresu CRM przyjmuje logowanie dopiero po 15 minutach, także z dobrym hasłem. Chroni to przed zgadywaniem. Ponowne uruchomienie CRM zeruje licznik.

## Nie pamiętam hasła

1. Uruchom Docker Desktop i poczekaj, aż pokaże, że działa.
2. Otwórz folder CRM w Eksploratorze, wpisz `powershell` w pasku adresu i naciśnij Enter.
3. Wklej i wpisz dwa razy nowe hasło:

```powershell
.\scripts\CRM-PC.ps1 -Action Password
```

Na końcu ma być `The new password works now`. Zapamiętana przeglądarka też poprosi o nowe hasło.

Skrypt odpowiada, że nie zna `Password`? Masz starszą wersję. Zrób [aktualizację](AKTUALIZACJA-KOMPUTERA.md), hasło nie jest do niej potrzebne, i wróć tutaj.

## Folder CRM zniknął, komputer jest ten sam

Zlecenia, klienci i zdjęcia leżą w Dockerze, nie w tym folderze. Wystarczy pobrać program jeszcze raz. Uruchom Docker Desktop, otwórz PowerShell z menu Start i wklej:

```powershell
cd $HOME\Documents
git clone https://github.com/nikodemwierchlewski-web/ncleancrm.git
cd ncleancrm
git switch --detach a8d3db18189348013be977e3f96b6a5fdfd490cc
.\scripts\CRM-PC.ps1 -Action Reconnect
```

Na końcu ma być `Your data is back`. Poprzednie kopie zniknęły razem z folderem, więc skrypt zrobił nową. Skopiuj oba jej pliki z `.local\pc-backups` na pendrive.

## Nowy komputer albo uszkodzony dysk

Potrzebna jest kopia z pendrive'a: plik `.dump` i leżący obok `.sha256`. Może pochodzić ze starszej wersji CRM.

1. Zainstaluj [Docker Desktop](https://www.docker.com/products/docker-desktop/) i [Git](https://git-scm.com/download/win), uruchom Docker Desktop.
2. Otwórz PowerShell z menu Start i wklej:

```powershell
cd $HOME\Documents
git clone https://github.com/nikodemwierchlewski-web/ncleancrm.git
cd ncleancrm
git switch --detach a8d3db18189348013be977e3f96b6a5fdfd490cc
.\scripts\CRM-PC.ps1 -Action Init
```

3. Skopiuj oba pliki z pendrive'a do folderu `.local\pc-backups` w nowym folderze CRM.
4. Wpisz nazwę swojego pliku w miejsce `NAZWA-PLIKU.dump`:

```powershell
.\scripts\CRM-PC.ps1 -Action ImportEmpty -BackupFile NAZWA-PLIKU.dump
.\scripts\CRM-PC.ps1 -Action Start
```

5. Otwórz http://127.0.0.1:8081, zaloguj się i sprawdź ostatnie zlecenie oraz jego zdjęcie.

Wraca stan z chwili zrobienia kopii.

## Coś zniknęło przez pomyłkę

Usunięte zlecenie albo klient wracają z kopii na tym samym komputerze: [Odzyskanie danych z kopii](DOCKER-PC.md#odzyskanie-danych-z-kopii).

## Gdy pojawi się komunikat

| Komunikat | Co to znaczy |
| --- | --- |
| `A CRM database already exists on this computer` | Na tym komputerze są już dane CRM. Wróć do pierwotnego folderu, a gdy go nie ma, użyj `-Action Reconnect`. |
| `There is no CRM database on this computer` | Nie ma tu danych do podłączenia. To przypadek „Nowy komputer”. |
| `Import refused` | CRM był już tu uruchomiony. Użyj `-Action Rollback -BackupFile NAZWA-PLIKU.dump`, a potem `-Action Start`. |
| `Backup or SHA-256 sidecar missing` | Brakuje jednego z dwóch plików kopii. Skopiuj też ten z końcówką `.sha256`. |
| `Backup checksum mismatch` | Plik kopii jest uszkodzony. Nic nie zostało zmienione. Użyj innej kopii. |
| `Passwords do not match` | Hasła się różniły. Nic nie zostało zmienione, powtórz polecenie. |

## Żeby zawsze było do czego wrócić

Raz w tygodniu skopiuj na pendrive najnowszy plik `.dump` i jego `.sha256` z folderu `.local\pc-backups`. Bez kopii poza komputerem awaria dysku oznacza utratę wszystkich danych. W kopii są dane klientów, więc nie wysyłaj jej nikomu.

## Sprawdzenie

Wszystkie trzy przypadki przechodzi przy każdej zmianie `scripts/verify-pc-update.py`, na prawdziwym Dockerze i PowerShell 7 w Linuksie. Na prawdziwym Windows tych poleceń jeszcze nie sprawdzono.
