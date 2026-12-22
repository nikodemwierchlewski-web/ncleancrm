# Etap 17: przygotowanie do publikacji

Zmiany nie zostały opublikowane. Instrukcja publikacji i cofnięcia: [deploy/PUBLIKACJA.md](../deploy/PUBLIKACJA.md).

## Co doszło

- **Dane klientów w CRM.** Ustawienia, „Dane klientów”: usuwanie danych ze starych zamkniętych zapytań i odrzuconych rezerwacji, razem ze zdjęciami. Na dole kartoteki: „Usuń dane klienta”. Obie rzeczy wymagają zaznaczenia zgody i nie da się ich cofnąć. Nic nie dzieje się samo.
- Po usunięciu zostają daty, usługi, kwoty i źródło, więc raporty się nie zmieniają, a zamknięte dni pozostają zamknięte. Dane znikają też z historii zmian zlecenia. Klienta z zaplanowaną wizytą lub otwartym zgłoszeniem CRM nie usunie. Przy wspólnym numerze telefonu zgłoszenia zostają, bo mogą należeć do drugiej osoby.
- Migracja V37: data usunięcia i lista usunięć bez danych osobowych.
- `cms_backup.py check`: odtworzenie kopii strony do nowej bazy i katalogu, z porównaniem plików i listą brakujących zdjęć.
- `cms_content.py`: wgranie przygotowanych podstron jednym poleceniem i ich cofnięcie. Zastępuje ręczne wklejanie z etapów 13B i 14.
- Strona korzysta z HTTPS i adresu gościa podanych przez proxy. Przekierowanie do logowania prowadzi od razu na HTTPS.
- Poprawka `crm_ops.py`: sprawdzenie kopii zrobionej tuż przed aktualizacją z wersji starszej niż V26 kończyło się błędem mimo dobrego odtworzenia.

## Próba na jednorazowym serwerze

Fikcyjne dane klientów, publiczna treść strony, osobne bazy i ograniczone role, nginx z HTTPS według plików z repozytorium.

| Sprawdzenie | Wynik |
| --- | --- |
| Aktualizacja CRM V25 → V37 narzędziem z kopią | Dane i 120 zdjęć bez zmian, około 11 s |
| Odtworzenie kopii V25 i V37 do nowych baz | Zgodne liczby i sumy zdjęć |
| Stary program na nowej bazie | Logowanie, odczyt i zapis działają |
| Kopia i odtworzenie strony | 143 pliki identyczne, brak brakujących zdjęć |
| Wgranie i cofnięcie treści | Po cofnięciu treść identyczna, zmiany z panelu nie są nadpisywane |
| Adresy z mapy strony i ich pliki | 14 adresów i 175 plików, wszystkie 200 |
| Ciasteczka | Secure i HttpOnly w obu aplikacjach |
| Sesje | Nowy identyfikator po logowaniu. Po wylogowaniu stary nie działa w CRM ani w panelu strony |
| Uprawnienia | Zdjęcia i dane tylko po zalogowaniu, adres wewnętrzny 404, rola CRM nie zmienia schematu i nie łączy się z bazą strony |
| Limity logowania | CRM 429 w proxy, strona blokuje adres po 10 próbach |
| Zapytanie przy niedziałającej poczcie | Trafia do CRM, kolejka pusta |

Testy: 117 jednostkowych CRM, 333 na bazie, 60 CMS i pełny odbiór obu aplikacji w przeglądarce.

Nie sprawdzono prawdziwego serwera: jego proxy, certyfikatu, sposobu uruchamiania strony, kopii poza serwerem i wysyłki poczty.
