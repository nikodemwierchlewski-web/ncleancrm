# Aktualizacja CRM na komputerze z Windows

Dla CRM uruchomionego przez `scripts\CRM-PC.ps1`. Zlecenia, klienci, zdjęcia i hasło zostają. Zapomniane hasło, skasowany folder albo nowy komputer: [osobna instrukcja](GDY-STRACISZ-DOSTEP.md). Nowa wersja: TEST.15. Kto ma już TEST.12, TEST.13 lub TEST.14, dostanie na komputerze dwie małe poprawki godzin. Opis zmian: [TEST.15](verification/2026-12-25-test-15.md) oraz zawarte w nim [TEST.14](verification/2026-12-24-test-14.md), [TEST.13](verification/2026-12-24-test-13.md), [TEST.12](verification/2026-12-24-test-12.md), [TEST.11](verification/2026-12-24-test-11.md), [TEST.10](verification/2026-12-23-test-10.md), [TEST.9](verification/2026-12-23-test-9.md), [TEST.8](verification/2026-12-23-test-8.md) i [TEST.7](verification/2026-12-23-test-7.md).

## Zanim zaczniesz

1. Uruchom Docker Desktop i poczekaj, aż pokaże, że działa.
2. Otwórz folder CRM w Eksploratorze, wpisz `powershell` w pasku adresu i naciśnij Enter.
3. Wklej:

```powershell
Test-Path .local
git status --short
```

Pierwsze polecenie ma odpowiedzieć `True`, drugie nic nie wypisać. Jeśli jest inaczej, zatrzymaj się: to inny folder albo są w nim niezapisane zmiany.

Gdy Windows nie pozwala uruchomić skryptu, wpisz w tym samym oknie `Set-ExecutionPolicy -Scope Process RemoteSigned -Force`. Działa tylko do zamknięcia okna.

## 1. Zapisz obecną wersję

```powershell
git rev-parse HEAD > .local\poprzednia-wersja.txt
```

Ten plik jest potrzebny tylko do powrotu.

## 2. Zrób kopię bazy

```powershell
.\scripts\CRM-PC.ps1 -Action Backup
```

Pojawi się `Backup verified:` i nazwa pliku. Skopiuj plik `.dump` i leżący obok `.sha256` z folderu `.local\pc-backups` na pendrive albo inny dysk. W kopii są dane klientów, więc nie wysyłaj jej nikomu i nie wrzucaj do GitHuba.

## 3. Zaktualizuj

```powershell
git fetch origin claude/etap-11
git switch --detach a8d3db18189348013be977e3f96b6a5fdfd490cc
.\scripts\CRM-PC.ps1 -Action Update
```

Długi ciąg znaków to dokładny numer sprawdzonej wersji TEST.15. Budowanie pobiera biblioteki z internetu, a CRM w tym czasie działa. Potem na chwilę się zatrzymuje, robi drugą kopię i uruchamia nową wersję. Na końcu ma być `Update completed`.

**Zapisz nazwę pliku z drugiego `Backup verified:`.** To stan tuż przed aktualizacją, potrzebny do ewentualnego powrotu.

## 4. Sprawdź

```powershell
.\scripts\CRM-PC.ps1 -Action Status
```

Linie `app` i `postgres` mają mieć `healthy`, a `backup` ma działać (`Up`). To ona robi codzienną kopię. Otwórz http://127.0.0.1:8081, zaloguj się tak jak dotąd i sprawdź:

- ostatnie zlecenie i zdjęcie w nim,
- Finanse za ostatni miesiąc,
- ceny w Ustawienia → Cennik i chemia,
- zapis jednego nowego zlecenia.

## Powrót do poprzedniej wersji

Tylko gdy coś nie działa. Kolejność jest ważna: **najpierw dane, potem program**, bo stara wersja nie zna polecenia `Rollback`.

```powershell
.\scripts\CRM-PC.ps1 -Action Rollback -BackupFile NAZWA-PLIKU.dump
git switch --detach (Get-Content .local\poprzednia-wersja.txt)
.\scripts\CRM-PC.ps1 -Action Update
```

W miejsce `NAZWA-PLIKU.dump` wpisz nazwę zapisaną w kroku 3, bez folderu.

Wracają dane z chwili tuż przed aktualizacją. Zlecenia dodane później nie giną, ale stara wersja ich nie pokaże. Zostają w świeżej kopii i w bazie `nclean_before_rollback_...`. Najprościej spisać je przed powrotem i wpisać ponownie.

Do nowej wersji można potem wrócić, powtarzając krok 3.

## Gdy pojawi się komunikat

| Komunikat | Co to znaczy |
| --- | --- |
| `Local secrets are missing` | To nie ten folder albo brakuje `.local`. Znajdź właściwy folder, a gdy go już nie ma: [folder CRM zniknął](GDY-STRACISZ-DOSTEP.md#folder-crm-zniknął-komputer-jest-ten-sam). |
| `Cannot identify the existing PostgreSQL container` | CRM nie był uruchomiony. Wpisz `.\scripts\CRM-PC.ps1 -Action Start` i powtórz. |
| `not attached to ncleancrm-pc-data` | CRM korzysta z innej bazy. Nic nie zostało zmienione. Zatrzymaj się i poproś o pomoc. |
| `Update failed before migration` | Stara wersja uruchomiła się z powrotem, dane są bez zmian. |
| `Startup/migration began` | Nowa wersja nie wystartowała. Zrób powrót opisany wyżej. |
| `Backup checksum mismatch` | Plik kopii jest uszkodzony. Nic nie zostało zmienione. Użyj innej kopii. |
| `Rollback did not finish` | Żadna baza nie została usunięta. Wpisz `.\scripts\CRM-PC.ps1 -Action Start`. |

## Czego nie robić

Te rzeczy kasują dane:

- `docker compose down -v` i `docker volume prune`,
- w Docker Desktop „Reset to factory defaults” i „Clean / Purge data”,
- usunięcie folderu `.local`, `git clean -fdx` i ponowne `Init`.

## Sprawdzenie

Tę samą kolejność przechodzi automatycznie `scripts/verify-pc-update.py`: stara wersja z wpisami, aktualizacja, powrót, ponowna aktualizacja i odzyskanie danych z kopii automatycznej, na prawdziwym Dockerze i PowerShell 7 w Linuksie. Na prawdziwym Windows tych poleceń jeszcze nie sprawdzono.
