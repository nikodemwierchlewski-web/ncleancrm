# Etap 43: audyt LEAN, krótsza strona i szybsza droga do wyceny

Stan: gotowe na gałęzi `claude/lean-strona`, bez publikacji. Punkt odniesienia to ostatnia wersja z kalendarzem, `claude/etap-11` na d06cf8a, a nie publiczna strona.

## Co pokazał audyt

- Na stronach mebli, aut i reflektorów cena, dojazd, „uczciwa ocena” i czas schnięcia wracały po 3–5 razy, a wezwanie do kontaktu 4–5 razy.
- Ogólne bloki („Dlaczego warto”, „NCLEAN – profesjonalne…”, punkty pod zdjęciami) nie dawały nowych informacji.
- Opinie na stronie głównej stały za opisem „Jak to działa”, daleko od cen.
- Strony dzielnic miały ogólne bloki o wygodzie dojazdu, które powtarzały wstęp.

## Wynik na telefonie (390 × 844)

| Strona | Słowa widoczne od razu | Ekrany przewijania | Sekcje |
| --- | --- | --- | --- |
| Meble | 1211 → 629 | 15,6 → 9,8 | 15 → 10 |
| Auta | 1342 → 701 | 15,7 → 9,9 | 16 → 10 |
| Reflektory | 974 → 387 | 12,7 → 6,4 | 18 → 10 |
| Kanapy i narożniki | 613 → 370 | 8,3 → 6,4 | 12 → 8 |
| Materace | 393 → 221 | 5,2 → 3,8 | 9 → 6 |
| Dywany i wykładziny | 322 → 273 | 5,1 → 4,6 | 9 → 8 |
| Główna | 1030 → 945 | 10,7 → 9,5 | 11 → 11 |
| Cennik | bez zmian | 5,9 | 7 |

Strona główna była mierzona na próbnych usługach, opiniach i wpisach. Prawdziwa ma inną długość.

Dzielnice zmierzono na prawdziwej treści z publicznej strony po nałożeniu zmian z `zamiany.json`. Na 14 z 21 stron jest o ok. 90–190 słów mniej, a na 20 stronach dzielnic karty „Co najczęściej pierzemy” zwijają się do listy, jeśli strona je ma. Ulice, opisy okolicy i zdjęcia zostały.

## Co zmieniono

- **Usługi:** powtórzenia usunięte. Informacje przydatne tylko części klientów są w zwiniętych pytaniach. Google dostaje je w kodzie strony od razu.
- **Auta:** po namyśle wróciła krótka sekcja „Co dokładnie czyścimy?” z sześcioma nagłówkami, a „tapicerki samochodowej” pada w treści 16 razy. Ta strona ma dziś ruch, więc skrócono ją ostrożniej.
- **Główna:** opinie stoją zaraz za usługami i cenami. „Dlaczego my” to dwa zdania. Ze „Sprzątania domów i firm” zniknęły dwa zdjęcia stockowe.
- **Dzielnice:** dodatkowe wycięcia w `zamiany.json`.
- **`PageLook`:** pytania w rozwijanych listach są nagłówkami H3. Na stronach bez cennika cztery i więcej kart z samym opisem zwija się do listy.
- **Bez zmian:** adresy, tytuły, opisy dla Google, H1, ceny, zdjęcia realizacji, kotwice i formularz.

## Ochrona SEO

- `seo_guard.py porownaj` z wersją d06cf8a: 44 strony, 0 błędów, 7 uwag. Uwagi dotyczą krótszej treści.
- To samo dla prawdziwych tekstów dzielnic: 0 błędów, 13 uwag.
- Kontrola przed wdrożeniem: względem publicznej strony żadna strona usługi ani dzielnicy nie przekracza progu błędu (70% słów, 75% różnych słów). Dlatego nie cięto dalej.
- Strony głównej i bloga nie da się tak porównać lokalnie, bo ich treść jest w bazie na serwerze.

Progi to zasada ostrożności z naszego skryptu, a nie reguła Google. Pozycji nie da się zagwarantować.

## Ryzyko i cofnięcie

| Zmiana | Ryzyko | Cofnięcie |
| --- | --- | --- |
| Auta | średnie, strona ma dziś ruch, a fraza „pranie tapicerki samochodowej” pada rzadziej | `cms_content.py undo KOPIA.json pranie-tapicerki-samochodowej-wroclaw` |
| Pozostałe usługi i dzielnice | małe | `cms_content.py undo` dla jednej lub wszystkich stron |
| Główna i zwijanie kart | małe | poprzednia wersja programu |

## Sprawdzone lokalnie

- 191 testów strony, 0 błędów.
- `scripts/verify-site-browser.py` w Chromium: 534 sprawdzenia, 0 błędów.
- Próba publikacji, cofnięcia, kopii i odtworzenia na jednorazowej bazie.
- Nie sprawdzono: `seo_guard.py zapytania`, bo potrzebny jest eksport z Search Console. Wpływu na liczbę zapytań też nie da się zmierzyć przed publikacją.
