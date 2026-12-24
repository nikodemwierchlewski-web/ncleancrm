# Próba publikacji, cofnięcia i powrotu po awarii

Całą drogę z [deploy/PUBLIKACJA.md](../../deploy/PUBLIKACJA.md) przećwiczono na osobnym serwerze próbnym: Ubuntu 25.04 z prawdziwym systemd, PostgreSQL 17, nginx 1.26 z HTTPS i Java 17. Serwer nie miał dostępu do internetu, a dane były fikcyjne. Na działającej stronie nic nie zmieniono.

## Co przećwiczono

| Krok | Wynik |
| --- | --- |
| Konta baz, usługi, nginx i nocne kopie założone od zera z plików w `deploy/` | działa |
| Aktualizacja CRM ze starej wersji (baza V24 → V40) | 16 s, dane zachowane |
| Nowa strona na bazie w starym układzie | wstaje w 14 s |
| Wgranie nowej treści: 26 podstron, 7 wpisów i 1 usługa | działa, cofnięcie przywraca treść co do znaku |
| Zapytanie z formularza | dochodzi do CRM i do poczty |
| Rezerwacja ze zdjęciem 10,6 MB i wpis na blogu ze zdjęciem 11 MB | przyjęte |
| Panel strony otwarty z CRM bez drugiego logowania | działa |
| Powrót do starego CRM na nowej bazie | otwiera wszystkie ekrany i zapisuje, a po powrocie do nowej wersji nic nie ginie |
| Powrót do starej strony na nowej bazie | działa |
| Nocne kopie CRM i strony uruchomione przez systemd | obie udane, CRM pokazuje datę starszej z nich |
| Nocna kopia na prawie pełnym dysku | ustępują najstarsze kopie nocne, dwie zostają, a bez miejsca nowa kopia nie powstaje i nie psuje poprzednich |
| Ponowne uruchomienie całego serwera | wszystko wstaje samo w 28 s |
| Uszkodzona baza CRM i uszkodzona baza strony: powrót z kopii według instrukcji | działa, następne kopie też |
| Przeniesienie danych z CRM na komputerze na serwer | 109 zleceń, 23 klientów i 64 zdjęcia na miejscu, następna nocna kopia też działa |

## Co ta próba wykryła

Przed poprawkami publikacja zatrzymałaby się albo po cichu zepsuła coś, co widać dopiero po czasie:

- **Aktualizacja CRM zawsze kończyła się wyłączonym programem.** Narzędzie zakładało katalog nowej wersji, do którego konto usługi nie miało dostępu. Błąd był w każdym wydaniu do TEST.10.
- **Kopie strony przestałyby powstawać tej samej nocy.** Konto kopii nie miało prawa do nowej tabeli z zapytaniami. Tak samo po powrocie z kopii: katalog zdjęć wracał zamknięty dla konta kopii.
- **Nocne kopie rosłyby bez końca**, a pełny dysk zatrzymuje też działające bazy. Teraz stare kopie nocne kasują się same.
- **O tym, że kopie przestały powstawać, nikt by się nie dowiedział**, a instrukcja publikacji nie mówiła o ich włączeniu. Teraz jest na to osobny krok, a CRM ostrzega właściciela po 3 dniach bez nowej kopii.
- **Połączenie strony z CRM nie dałoby się włączyć.** Nazwy ustawień z instrukcji nie działały w pliku, z którego czyta je usługa. Teraz działają oba zapisy.
- **Klient nie wysłałby zdjęcia z rezerwacji**, gdyby na serwerze został stary fragment nginx z limitem 9 MB. Jego podmiana jest teraz osobnym krokiem.
- **Kopii z komputera właściciela nie dało się wgrać na serwer**, a instrukcja o tym nie wspominała. Teraz przyjmuje ją to samo polecenie.
- **Po powrocie z kopii klienci na Ć, Ł, Ś i Ż trafiali na koniec listy.** Odtworzona baza znów układa nazwiska po polsku.
- **Strona zbudowana według instrukcji nie miała stylów.** Brakowało kroku, który je tworzy.
- **Pierwsza kopia zrobiona przez administratora zamykała drogę kopiom nocnym**, bo zostawiała plik blokady tylko dla siebie. Teraz konto kopii też może go użyć.
- Konta baz i uprawnienia były opisane słowami. Teraz są gotowe pliki: `deploy/ops/crm-konta.sql`, `crm-uprawnienia.sql` i `strona-uprawnienia.sql`.
- Powrót z kopii nie był opisany krok po kroku. Teraz odtworzona baza dostaje nazwę starej, więc nie zmienia się żadnego ustawienia.

## Co pilnuje tego dalej

- `scripts/test-server-tools.py`: kolejność aktualizacji CRM, prawa plików, zła suma, obca baza, nieudana kopia i wersja, która nie wstaje, porządkowanie nocnych kopii i pełny dysk, a także odtworzenie kopii z serwera i z komputera.
- `scripts/verify-site-publication.py`: wgranie i cofnięcie treści, a potem kopia i odtworzenie strony na ograniczonych kontach.
- Zestawy przeglądarkowe CRM działają na tych samych kontach co serwer. Po każdym zestawie powstaje kopia na koncie tylko do odczytu.

Wszystko uruchamia się w GitHub Actions przy każdej zmianie.

## Czego ta próba nie sprawdziła

- Prawdziwego serwera: jego wersji programów, proxy, miejsca na dysku i kont. Pierwszy krok na nim to kopia i odtworzenie na próbę.
- Prawdziwej poczty i odnawiania certyfikatu.
- Strony w Dockerze na serwerze. Obraz budowany jest w GitHub Actions, a próba używała pliku JAR.
- Fizycznego telefonu. Klikanie sprawdzono w silnikach Chrome i Safari.
