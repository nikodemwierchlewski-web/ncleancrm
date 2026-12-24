# Etap 24: strony dzielnic

Stan: gotowe w kodzie i w przygotowanej treści, bez publikacji. Adresy, ulice i lokalne opisy bez zmian.

## Co się zmienia na 21 stronach

- **Tytuły i opisy dla Google:** jeden wzór, bez błędów i przypadkowych wielkich liter. Opis podaje ulice z danej strony.
- **Nagłówek H1:** krótki, np. „Pranie tapicerki Leśnica”.
- **Usunięte powtórki:** środkowe wezwanie do kontaktu na 20 stronach. Na sześciu starszych stronach (Biskupin, Sępolno, Ołbin, Kleczków, Nadodrze, Plac Grunwaldzki) także „krok po kroku” i ogólne scenariusze.
- **Usunięte pytania o zdjęcie na stronie**, które nie były dla klientów.
- **Zdjęcia:** podpisy bez nazwy dzielnicy tam, gdzie plik wskazuje inne miejsce albo go nie podaje (Leśnica, Grabiszyn, Muchobór Wielki, Kozanów, Psie Pole). Zdjęcia mają podane wymiary, więc strona nie skacze przy wczytywaniu.
- **Lista dzielnic:** krótsza, bez powtórzeń ze stron usług.
- **Stopka:** krótkie nazwy linków, bez dopisku po myślniku.

Biskupin i Sępolno nadal mają najwięcej wspólnego tekstu, ok. 44%. Dalej różnicować je warto tylko prawdziwymi zdjęciami i opisami zleceń.

## Ozonowanie

Znikają dwa teksty o koronawirusie: punkt w „Warto wiedzieć” i pytanie w „Pytania i odpowiedzi”. Pozostałe pytania dostają nowe numery.

## Wgranie i cofnięcie

Bez zmian, według `deploy/PUBLIKACJA.md`: `cms_content.py plan`, `apply`, w razie potrzeby `undo`. Wszystko zapisuje się razem albo wcale. Strona ze zmienionym w panelu tytułem lub opisem zatrzymuje wgranie.

- `handoff/CMS/content/zamiany.json`, część `each`: tytuł, opis, wycięcia (`cut`) i zamiany dla każdej dzielnicy.
- `handoff/CMS/content/uslugi.json`: poprawki opisów usług (`replace`) i pozycje usuwane z ich list (`remove`).

`check_site.py` sprawdza po publikacji nowe tytuły, brak wyciętych części i brak tekstów o koronawirusie.
