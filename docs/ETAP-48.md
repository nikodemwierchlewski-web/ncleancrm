# Etap 48: dopłaty liczone w wycenie i dane firmy z panelu

Stan: gotowe w kodzie, bez publikacji. Bez migracji, najbliższa wolna to V44.

## Wycena sama dolicza dopłaty

Właściciel zdecydował 25.12.2026, że suszenie (+30%) i impregnacja (+70%) mają się doliczać same.

- Procent strona bierze z cennika w treści, z zapisu „+30% ceny prania”. Zmiana w panelu wystarczy, kodu nie trzeba ruszać.
- Dopłata liczy się od ceny prania z tego samego cennika: osobno meble, osobno auto. Narożnik za 250 zł z suszeniem to „od 325 zł”, z suszeniem i impregnacją „od 500 zł”.
- Dopłata jest jedna na zamówienie, więc zamiast ilości ma przycisk „Usuń”. Czyszczenie skóry nie wchodzi do podstawy, bo skóry się nie pierze.
- Bez zaznaczonego prania dopłata zostaje „do wyceny”.
- Założenie: dopłata obejmuje wszystkie prane rzeczy. Gdy klient chce wysuszyć tylko jedną, właściciel poprawia kwotę w odpowiedzi.
- Do CRM idzie wiersz „• Suszenie dmuchawą × 1” i suma z dopłatą. CRM nie ma usługi w procentach, więc pokazuje ją jako pozycję do ręcznego dodania.
- Kalendarz liczy same usługi. Gdy klient wybrał też dodatek, pisze przy cenie, czego nie obejmuje.

## Dane firmy

Dotychczasowy adres był nieaktualny i wpisany w kodzie w czterech miejscach. Teraz dane są w jednym miejscu: panel strony, zakładka „Firma”.

- Nazwa, adres i NIP mają osobne przełączniki. Na początku wszystkie są wyłączone, tak zdecydował właściciel.
- Stary adres był też w treści podstrony `/wroclaw/pranie-tapicerki-dzielnice-wroclawia`, w bazie strony. Paczka treści zmienia go na „Nasza baza jest we Wrocławiu”, a `check_site.py` pilnuje, czy zniknął.
- Włączone dane widać w stopce, przy mapie, w polityce prywatności i w danych dla wyszukiwarek (`legalName`, `streetAddress`, `taxID`).
- Gdy adres jest wyłączony, mapa pokazuje Wrocław, a nie wizytówkę ze starym adresem.
- Panel sprawdza sumę kontrolną NIP i kod pocztowy. Nie da się włączyć pustego pola.
- Dane leżą w bazie strony, w tabeli `nclean_home_most_choosed`, w wierszu `daneFirmy`. Wdrożenie nie zmienia bazy.

**Nie wpisuj tych danych do kodu ani dokumentów.** Repozytorium jest publiczne, więc byłyby widoczne mimo wyłączonego przełącznika.

### Przed publikacją

Strona zbiera dane w formularzach, więc musi podawać, kto za nie odpowiada: RODO art. 13 ust. 1 lit. a oraz art. 5 ustawy o świadczeniu usług drogą elektroniczną (nazwa i adres, za brak grozi grzywna z art. 23). Panel przypomina o tym, dopóki nazwa i adres są wyłączone. To informacja, a nie porada prawna.

## Sprawdzone

- Strona: 204 testy, 0 błędów, w tym zapis i cofnięcie danych firmy na jednorazowej bazie. CRM: testy jednostkowe bez błędów.
- `verify-site-browser.py`: 564 sprawdzenia, 0 błędów.
- `seo_guard.py` względem etapu 47: 46 stron, 0 błędów, 0 uwag.
- Droga właściciela w przeglądarce: wpisanie danych, zły NIP, włączenie i wyłączenie. Po wyłączeniu dane od razu znikają ze strony głównej, cennika i polityki.
- Ekran „Firma” na 320, 360, 390, 768 i 1366 px bez przewijania w bok.

## Czego nie wiadomo

- Czy nowy adres jest już w CEIDG i czy właściciel zmienił go w wizytówce Google. Adres na stronie, w wizytówce i w CEIDG powinien być ten sam.
- Czy klienci będą przychodzić pod ten adres. Jeśli nie, w wizytówce Google trzeba go ukryć i podać obszar działania.
