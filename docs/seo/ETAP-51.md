# Etap 51: tytuły i nagłówki według prawdziwych haseł z Google

Stan: gotowe w kodzie, bez publikacji. Bez migracji bazy, następna wolna to V46.

Właściciel dał prywatny eksport z Google Search Console. Pliki i liczby zostają poza repozytorium. Tu jest tylko to, co z nich wynikło.

## Co zmieniono

| Strona | Tytuł w Google | Reszta |
| --- | --- | --- |
| Główna | Pranie tapicerki samochodowej i meblowej Wrocław – czyszczenie kanap i narożników | opis zaczyna się od cen, dalej opinie i dojazd |
| Meble | Pranie tapicerki meblowej Wrocław – czyszczenie foteli i krzeseł | różni się teraz od strony kanap, w opisie krzesła i opinie |
| Kanapy i narożniki | Pranie kanapy, sofy i narożnika Wrocław – czyszczenie od 120 zł | sofa i cena w tytule, opinie w opisie |
| Auta | bez zmian, chroniony | „Czyszczenie auta w środku” w nagłówku, sprzątanie i ozonowanie w pytaniach |
| Reflektory | bez zmian | „lamp” w głównym nagłówku, regeneracja lamp samochodowych i naprawa w treści, cena i czas w opisie |
| Dywany i wykładziny | Pranie wykładzin i dywanów Wrocław – czyszczenie od 15 zł/m² | wykładziny na początku, bo to cel właściciela |
| Materace | Pranie materacy Wrocław – czyszczenie materaca od 80 zł | cena w tytule |

Nie ruszono adresów, wpisów na blogu ani stron dzielnic. Główne nagłówki strony głównej, mebli, kanap, aut i materacy zostały.

Usług, których firma nie robi, nie dopisano. Przy naprawie reflektorów strona mówi wprost, kiedy polerowanie nie wystarczy.

## Jak sprawdzono

- `seo_guard.fit` policzył, ile słów z każdego prawdziwego hasła jest w tytule, nagłówkach i treści. Porównano trzy wersje: działającą dziś, z etapu 50 i obecną. Obecna wypada najlepiej w całości i na samej stronie głównej.
- Pierwszy wariant tytułów kanap i strony głównej tracił hasła ze słowem „czyszczenie”. Został odrzucony.
- Strona główna straciła w tytule słowo „mobilne”. Zostało w nagłówku i opisie.
- 210 testów strony przechodzi. Siedem zmienionych stron obejrzano na 390 i 1366 px: bez błędów skryptów, nic nie wystaje.

To miara dopasowania słów, a nie obietnica pozycji.

## Po publikacji

- Z CMS wgrać treść poleceniem `cms_content.py apply`, jak w [PUBLIKACJA.md](../../deploy/PUBLIKACJA.md). Bez tego zmieni się tylko strona główna.
- Google sam decyduje, czy pokaże nasz tytuł i opis.
- Po 28 dniach porównać eksport z poprzednim. Jeśli hasła na auta spadną, najpierw cofnąć tytuł strony głównej.
