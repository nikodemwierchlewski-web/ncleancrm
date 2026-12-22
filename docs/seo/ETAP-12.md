# Etap 12: audyt SEO Wrocław

Źródła: eksporty Google Search Console (ostatni dzień 9 sierpnia 2026) i odczyt publicznej strony 22 grudnia 2026. Liczby kliknięć i pozycji nie trafiają do publicznego repozytorium. Danych z Planera słów kluczowych brak, więc priorytety wynikają z wyświetleń w Search Console.

## Kolejność celów

1. Pranie mebli (kanapy, narożniki, tapicerka meblowa): największa widoczność i najsłabsza klikalność.
2. Tapicerka samochodowa: najwięcej kliknięć spoza marki. Ochrona pozycji.
3. Reflektory.
4. Wykładziny i dywany: brak własnej strony usługi.

## Ustalenia techniczne

| Waga | Problem | Poprawka | Test odbioru |
| --- | --- | --- | --- |
| P1 | `https://www.nclean.pl` zwraca pełną kopię strony, a strona główna nie ma `canonical`. | 301 z `www` na `https://nclean.pl` z zachowaniem ścieżki, `canonical` na stronie głównej i `/blog`. | Każdy wariant adresu daje jedno 301 do właściwej strony. |
| P1 | Dawne adresy usług, które miały ruch, kończą się 404, także po przekierowaniu ze starej subdomeny. | Mapa przekierowań poniżej. | Każdy stary adres daje 301 do strony z kodem 200. |
| P1 | Tytuł strony głównej ma 232 znaki i nie wyróżnia oferty. | Krótki tytuł z usługą, Wrocławiem i dojazdem. | Ok. 60 znaków, zgodny z treścią. |
| P2 | Brak `robots.txt` (404). Mapa strony ma kotwice `#` i zawsze dzisiejszą datę zmiany. | Plik z adresem mapy. W mapie tylko strony z kodem 200 i prawdziwą datą. | Brak `#` w mapie, wszystkie adresy 200. |
| P2 | Nieistniejący adres w `/wroclaw/` daje 500, a w `/blog/` 200 ze stroną błędu. | Kod 404 w obu przypadkach. | 404 dla losowego adresu. |
| P2 | Strony logowania i profilu pojawiają się w wynikach. | `noindex` i brak w mapie. | Nagłówek lub znacznik `noindex`. |
| P2 | Brak danych strukturalnych. | `LocalBusiness`, `Service` i `BreadcrumbList` z prawdziwymi danymi. Bez własnych ocen w gwiazdkach. | Test wyników z elementami rozszerzonymi bez błędów. |
| P2 | Wpisy blogowe mają po dwa nagłówki H1 lub więcej, jeden bywa pusty. | Jeden H1. | Jeden niepusty H1 na stronę. |

## Mapa przekierowań 301

| Stary adres | Cel |
| --- | --- |
| `/uslugi/pranie-tapicerki-meblowej`, `/uslugi/pranietapicerkimeblowej` | `/wroclaw/pranie-tapicerki-meblowej-wroclaw` |
| `/uslugi/czyszczenie-samochodu`, `/uslugi/czyszczeniesamochodu` | `/wroclaw/pranie-tapicerki-samochodowej-wroclaw` |
| `/uslugi/polerowaniereflektorow`, `/wroclaw/polerowanie-reflektorow-wroclaw` | `/wroclaw/Polerowanie-reflektorow-wroclaw` |
| `/uslugi/pranie-dywanow`, `/uslugi/praniedywanow` | nowa strona dywanów i wykładzin, do tego czasu strona główna |

Adresy testowe zwracają 404. Przekierowanie dywanów jest tymczasowe (302) do czasu powstania własnej strony. Ukośnik na końcu istniejącego adresu przekierowuje na wersję bez ukośnika.

## Treść

- Meble: jedna główna strona usługi. Strona główna prowadzi do niej linkami „pranie kanapy” i „pranie narożnika”. Ceny od, czas schnięcia, zdjęcia przed i po oraz dojazd w pierwszym ekranie.
- Zapytania o cenę mają dobre pozycje i prawie brak kliknięć. Ceny powinny być w opisie strony i w tabeli zgodnej z cennikiem CRM.
- Reflektory: wpisy o realizacjach linkują do strony usługi, która zbiera to zapytanie.
- Dzielnice: zostają wszystkie obecne strony. Mają różne teksty, ale mały ruch, więc nie dodawać kolejnych. Wzmocnić je realizacjami i linkami z mapy dzielnic.
- 32 istniejące adresy pozostają bez zmian, razem z wielkością liter.

## Szybkość, punkt odniesienia

Emulacja telefonu, wolne łącze, procesor spowolniony czterokrotnie, bez plików z jednego zablokowanego CDN. Wynik orientacyjny, nie dane użytkowników.

| Strona | LCP | CLS | Pobrane |
| --- | --- | --- | --- |
| Główna | 3,9 s | 0,01 | 1092 kB |
| Meble | 3,4 s | 0 | 910 kB |
| Samochody | 3,0 s | 0 | 911 kB |
| Dzielnica Krzyki | 3,0 s | 0 | 908 kB |

Cel: LCP do 2,5 s na telefonie.

## Kolejność wdrożenia

1. Etap 13a: jeden adres, przekierowania, kody błędów, `robots.txt`, mapa, `canonical`, tytuł strony głównej.
2. Etap 13b: strona mebli i linki ze strony głównej.
3. Etap 14: strona dywanów i wykładzin, reflektory, dane strukturalne.
4. Etap 15: szybkość, wspólny nagłówek i stopka, blog.

Po publikacji etapu 13a porównać pełne 28 dni przed i po, osobno dla grup usług i urządzeń.
