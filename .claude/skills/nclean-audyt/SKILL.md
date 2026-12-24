---
name: nclean-audyt
description: Audyt NClean po zmianach Claude lub Codexa, kontrola regresji i priorytetów CRM, CMS, SEO i integracji.
---

# Audyt NClean

Zakres podany przez właściciela — $ARGUMENTS

1. Bez zmian w kodzie ustal punkt odniesienia przez `git status -sb`, `git log -8 --oneline` i `git branch -vv`. Sprawdź świeżość zdalnych referencji. Dla ostatnich zmian użyj ostatniego zweryfikowanego commitu lub bazy PR. Porównanie całej wieloetapowej gałęzi z main służy wyłącznie do orientacji. Nie przełączaj gałęzi w brudnym katalogu.
2. Przeczytaj dokumenty dotyczące zmienionych funkcji. Punkt odniesienia stanowią docs/audit/2026-12-24-wyglad.md, docs/verification/2026-12-24-test-12.md i docs/seo/ETAP-36.md. Szukaj też nowszych wpisów. Rozdziel kod, wersję przetestowaną i faktycznie publiczną.
3. Dla każdego problemu przejdź od kliknięcia przez formularz, JS, kontroler i transakcję do wyniku po odświeżeniu. Odtwórz na izolowanych danych. Sprawdź też cofnięcie, dwuklik, błąd sieci i starą kartę. W pełnym audycie zbadaj ścieżkę Google → usługa → kontakt lub termin → wycena → akceptacja → realizacja → rozliczenie → powrót klienta.
4. Użyj kryteriów właściwych procedur nclean-crm, nclean-cms, nclean-terminy, nclean-seo, nclean-sprzedaz i nclean-testy. Przeczytaj tylko potrzebne SKILL.md z .claude/skills. Nie powtarzaj dawnych usterek jako bieżących bez reprodukcji.
5. Oddaj tabelę priorytet, skutek, kroki, plik i linia, dowód, oczekiwany wynik. P0 oznacza zagrożone dane, sprzedaż lub wdrożenie, P1 utrudnienia codzienne, P2 usprawnienia. Oznacz braki dowodów. Wskaż jedną następną zmianę. Przy poleceniu dalszej pracy przetestuj ją i wykonaj w osobnym kroku.
