# NClean w Claude Code

Skills są zainstalowane w projekcie. W Claude Code połączonym z GitHubem wybierz repozytorium `nikodemwierchlewski-web/ncleancrm` i gałąź `claude/etap-11` lub jej nowszą kopię zawierającą katalog `.claude/skills`. Uruchom nową sesję. Nie są potrzebne wtyczki, klucze API w repozytorium ani instalacja globalna. Zwykła rozmowa na claude.ai z załączonym repozytorium nie zapewnia obsługi komend Claude Code.

## Pierwsze uruchomienie

Wpisz `/skills` lub zacznij pisać `/nclean-`. Sprawdź obecność ośmiu komend. Zacznij od jednego polecenia.

```text
/nclean-audyt Sprawdź zmiany od TEST.12 i najnowszy stan obu aplikacji. Priorytety to utrata zapytania, podwójna rezerwacja, rozliczenie, obsługa telefonu oraz ochrona ruchu z Google. Podaj tylko potwierdzone problemy i braki dowodów. Na tym etapie niczego nie zmieniaj.
```

| Komenda | Przykładowy zakres |
| --- | --- |
| /nclean-audyt | Sprawdź ostatni PR i ryzyko regresji. |
| /nclean-crm | Sprawdź liczbę dotknięć od Dzisiaj do zamknięcia wizyty. |
| /nclean-cms | Sprawdź formularz z cennika i edycję wpisu ze zdjęciem. |
| /nclean-terminy | Zweryfikuj dwie akceptacje tej samej godziny i odtworzenie po awarii. |
| /nclean-seo | Porównaj stronę aut z wersją publiczną i oceń ryzyko zmiany tytułu. |
| /nclean-sprzedaz | Rozlicz fikcyjne zlecenie z dwiema usługami i rabatem. |
| /nclean-testy | Dobierz i uruchom izolowane testy zmienionych funkcji. |
| /nclean-wydanie | Przygotuj raport gotowości oraz plan cofnięcia. Tylko na ręczne wywołanie. |

Właściciel decyduje o publikacji. Procedury są instrukcjami dla Claude, a nie mechanizmem egzekwowania uprawnień. Raport wydania nie wdraża strony.

## Lokalna kopia i inne gałęzie

Jeśli pracujesz lokalnie, sprawdź `git status -sb`. Przy czystej kopii na gałęzi claude/etap-11 zaktualizuj ją przez `git pull --ff-only origin claude/etap-11`. Otwórz Claude Code w katalogu projektu. W przypadku równoległej pracy użyj nowego katalogu i poleceń poniżej.

```sh
git clone --branch claude/etap-11 https://github.com/nikodemwierchlewski-web/ncleancrm.git nclean-skills
cd nclean-skills
claude
```

Jeżeli brakuje komend, sprawdź gałąź, aktualność kopii, zaufanie do projektu i ustawienia organizacji. Przy pracy na innej gałęzi przenieś wyłącznie commit instalujący Skills po przeglądzie różnic. Nie nadpisuj istniejącego CLAUDE.md. Nie kopiuj katalogu do profilu użytkownika, jeśli zestaw ma dotyczyć tylko NClean.

[Dokumentacja Claude Code](https://code.claude.com/docs/en/skills)
