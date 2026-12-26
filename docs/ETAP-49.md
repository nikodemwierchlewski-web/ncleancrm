# Etap 49: polerowanie i korekta lakieru

Stan: gotowe w kodzie, bez publikacji. Migracja V44, następna wolna to V45.

## Oferta od właściciela (25.12.2026)

- Polerowanie w jednym etapie 800–1500 zł, korekta lakieru 1500–3000 zł. Każde auto ma wycenę indywidualną.
- Ceramika lub wosk są w cenie obu wersji.
- Klient musi mieć garaż i dostęp do prądu. To wyjątek od zasady „własny prąd i woda”, więc strona mówi o tym w pierwszym ekranie, w cenniku i w pytaniach.

## Na stronie

- Nowa podstrona `/wroclaw/polerowanie-lakieru-wroclaw`: różnica między jednym etapem i korektą, ceny, przebieg, pytania.
- Kafelek na stronie głównej stoi za myciem auta. Kafelków jest teraz osiem, więc „Cały cennik” przeszedł pod nie i wszystkie pola są równe.
- Usługa jest też w cenniku, oknie wyceny, menu, stopce i na kartach usług. Pojawia się tam dopiero, gdy treść strony jest w bazie.
- W wycenie klient sam wybiera jeden etap albo korektę. Suma pokazuje cenę „od”.
- Linki prowadzą do niej ze strony mycia auta, reflektorów, tapicerki w aucie i z wpisu o sprzedaży auta.
- Po cofnięciu treści adres prowadzi do reflektorów.

Treść nie podaje rzeczy, których właściciel nie potwierdził: czasu pracy, trwałości ceramiki, nazw past ani procentu usuniętych rys.

## Zdjęcia

Sześć zdjęć aut w garażu, innych niż na stronie mycia. Tablice są zamazane, pliki mają nazwy i opisy EXIF. Nowszy wybór i opisy są w [ETAP-53.md](ETAP-53.md). Nie ma ich w repozytorium: są w paczce `zdjecia-aut.zip` razem ze zdjęciami mycia. Zastępuje ona `zdjecia-mycia.zip`.

## W CRM

- V44 dodaje kategorię „Polerowanie lakieru” i dwie usługi, od 800 i od 1500 zł. Gdy w katalogu jest już coś z lakierem, także usunięte, nic nie dodaje.
- Zapytanie ze strony samo wypełnia wycenę właściwą usługą.
- Tych usług nie ma w kalendarzu do samodzielnej rezerwacji, bo cena i czas zależą od lakieru. Klient najpierw dostaje wycenę, a termin ustala właściciel. Gdy taki klient otworzy kalendarz, zobaczy to wyjaśnienie. Lista jest w `PickedServices.QUOTED_FIRST`.
- Czas (5 i 9 godzin) był założeniem. Prawdziwy wpisuje V46, opis w [ETAP-53.md](ETAP-53.md).
- Przypomnienie o kolejnej wizycie po 12 miesiącach, tak jak przy reflektorach. To też założenie.

## Rynek

- Otomoto podaje dla całej Polski orientacyjnie 300–700 zł za jeden etap, 600–1200 zł za dwa i 1200–2000 zł za pełną korektę ([ceny polerowania](https://www.otomoto.pl/news/ile-kosztuje-polerowanie-samochodu-cena-polerki-auta)). Ceny właściciela są wyższe, więc strona mówi, co jest w nich zawarte: dojazd i ochrona lakieru.
- Przejrzane strony wrocławskich studiów zapraszają do siebie. Naszym wyróżnikiem jest praca w garażu klienta.

## Sprawdzone

- Strona: 208 testów, 0 błędów. CRM: 187 testów jednostkowych, a migracja V44 i kalendarz także na prawdziwym PostgreSQL.
- `verify-site-browser.py`: 575 sprawdzeń, 0 błędów. `check_site.py`: 66 z 66.
- `seo_guard.py` względem etapu 48: 46 stron, 0 błędów, 0 uwag. Nowa strona niczego nie zabrała pozostałym.
- Dostępność (axe, 3 szerokości ekranu): 0 naruszeń.
- Kafelki i zdjęcia na stronie głównej równe od 320 do 1366 px.
- Droga klienta w przeglądarce: kafelek, wybór korekty, wysłanie, gotowa wycena w CRM.
- Przy okazji: podpisy zdjęć nie zamieniają już „Q5” na „q5”.

## Do ustalenia z właścicielem

Czasy i zdjęcia właściciel podał 26.12.2026, opis w [ETAP-53.md](ETAP-53.md). Zostało:

- Jaka to ceramika i na ile miesięcy wystarcza. Na razie strona o tym nie pisze.
- Zdjęcia przed i po. Byłyby najlepszym dowodem na tej stronie.
