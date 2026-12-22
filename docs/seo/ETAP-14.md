# Etap 14: reflektory, dywany i dane dla wyszukiwarek

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

## W kodzie CMS

- Dane strukturalne: firma na stronie głównej, usługa i ścieżka na podstronach, artykuł na wpisach. Bez ocen i cen. Kod: `ServicePages`. Dane firmy są takie same jak w stopce, przy zmianie poprawić oba miejsca.
- Pod wpisem na blogu jest link do pasującej usługi i „Poproś o wycenę”. Wpisy o reflektorach wzmacniają jedną stronę usługi.
- Linki do strony reflektorów: kafelek, opis na dole strony głównej, stopka.
- Linki do strony dywanów pojawiają się same, gdy strona o adresie `pranie-dywanow-i-wykladzin-wroclaw` istnieje w panelu. Wtedy stare adresy dywanów zmieniają przekierowanie z tymczasowego (302) na stałe (301).
- Formularz przyjmuje też `usluga=auta`, `reflektory` i `dywany`.
- Brakujące zdjęcie daje 404 zamiast 500.

## Treść z panelu, po publikacji kodu

Od etapu 17 zamiast wklejania można użyć `deploy/ops/cms_content.py`, zobacz `deploy/PUBLIKACJA.md`.

Wklejanie przez „Kod źródłowy” w edytorze, tak jak w `ETAP-13B.md`. Pliki są w `handoff/CMS/content`.

**Reflektory**, istniejąca strona, plik `Polerowanie-reflektorow-wroclaw.html`:

- Tytuł: `Polerowanie reflektorów i lamp Wrocław z dojazdem | NCLEAN`
- Opis: `Polerowanie reflektorów i lamp we Wrocławiu z dojazdem. Usuwamy zmatowienia i zabezpieczamy klosze. Bez prądu i wody, 12 miesięcy gwarancji. Poproś o wycenę.`
- Powrót: plik `Polerowanie-reflektorow-wroclaw-przed.html`. Poprzedni tytuł: `Polerowanie reflektorów Wrocław i okolice, dojazd za darmo, 12 miesięcy gwarancji`. Poprzedni opis: `Polerowanie reflektorów Wrocław z dojazdem do klienta. Usuwamy zmatowienia, poprawiamy widoczność i zabezpieczamy lampy powłoką ceramiczną. Bez prądu i wody. Gwarancja 12 miesięcy. Zadzwoń: 696 857 244`

**Dywany i wykładziny**, nowa podstrona o adresie `pranie-dywanow-i-wykladzin-wroclaw`, plik `pranie-dywanow-i-wykladzin-wroclaw.html`:

- Tytuł: `Pranie dywanów i wykładzin Wrocław – od 15 zł/m² | NCLEAN`
- Opis: `Pranie dywanów od 20 zł/m² i wykładzin od 15 zł/m² we Wrocławiu, na miejscu u klienta. Mieszkania, biura i lokale. Podaj wymiary i poproś o wycenę.`

## Sprawdzone lokalnie

- 54 testy CMS i odbiór CMS + CRM na pustych bazach, bez błędów.
- Obie strony od 320 do 1280 px, bez uciętych elementów.
- Wybrana usługa z linku trafia do formularza, stare adresy dywanów przed i po utworzeniu strony.
- Pełny test `contextLoads` nadal wymaga bazy i nie jest objęty tym sprawdzeniem.

## Do potwierdzenia przez właściciela przed wgraniem

Potwierdzone 22 grudnia 2026:

- Reflektory 200–300 zł.
- Dywany 20 zł/m², wykładziny 15 zł/m², tak jak w cenniku CRM.
- Adres i godziny ze stopki zgodne z wizytówką Google.

Podstrona dywanów rusza bez zdjęć realizacji. Właściciel może je dodać później. Zdjęcia z obecnego kafelka nie zostały użyte, bo nie ma pewności, że pokazują własne realizacje.
