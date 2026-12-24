# Etap 37: nowa strona pod szybką sprzedaż, bez ruszania pozycji w Google

Stan: gotowe w kodzie i w przygotowanej treści, bez publikacji. Adresy bez zmian, bez nowej migracji CRM.

## Droga klienta

1. **Pierwszy ekran** mówi, co i gdzie robimy, i od razu pyta „Co mamy wyczyścić?”. Sześć kafelków z ceną od, zielony przycisk „Poproś o wycenę”, telefon, „Sprawdź termin” i link do opinii klientów.
2. **Okno wyceny** otwiera się na tej samej stronie, z już zaznaczoną rzeczą. Klient dodaje kolejne z cennika i widzi sumę. Wymagane są tylko telefon i imię. Dzielnica, opis i e-mail są do rozwinięcia.
3. **Wysłanie** nie przeładowuje strony. Po błędzie albo awarii wpisane dane zostają, a obok jest telefon.
4. **Kalendarz** jest częścią strony głównej i zaczyna od wybranych rzeczy.
5. **Dolny pasek na telefonie** (Zadzwoń, Poproś o wycenę, Termin) pojawia się po minięciu przycisku z pierwszego ekranu i chowa się przy pisaniu.

Tak samo działają strony usług, dzielnic, wpisy i `/cennik`. Bez JavaScriptu przyciski prowadzą do zwykłego formularza.

Na stronach usług najkrótszy argument stoi zaraz pod przyciskami: „Nie potrzebujemy prądu ani wody” przy autach, „12 miesięcy gwarancji” przy reflektorach. Gwiazdki są tylko tam, gdzie obok jest wzmianka o opiniach.

Zdarzenia dla Google Tag Managera, bez danych klienta: `nclean_lejek_start` (wybrana rzecz), `nclean_lejek_kontakt` (zaczęte pole telefonu lub imienia), `nclean_zapytanie` (przyjęte), `nclean_telefon`. Widać po nich, w którym miejscu ludzie odchodzą. Konwersje podpina się tylko do dwóch ostatnich, według `docs/ETAP-26.md`.

## Wygląd

Z dotychczasowej strony zostały logo, niebieski gradient, białe karty i krój pisma. Zielony kolor ma tylko prośba o wycenę. Jedyny ozdobny element to suwak „przed i po” w kształcie domku z logo, na prawdziwych zdjęciach realizacji.

Style są w `handoff/CMS/src/main/resources/scss/site`, wspólne części w `templates/fragments/site.html`, `quote.html`, `houses.html` i `service.html`. Stare szablony i style publicznej strony są usunięte, panel zachował swoje.

Treść podstron i wpisów w bazie pozostaje w dawnym układzie. Nowy wygląd nakłada `PageLook` przy wyświetlaniu, dlatego powrót do poprzedniej wersji programu przywraca też stary wygląd. Test `PageLookTest` pilnuje, żeby nie zgubił słowa, nagłówka, linku, kotwicy ani opisu zdjęcia.

## Co chroni pozycje

- **Te same adresy**, także wielka litera w `/wroclaw/Polerowanie-reflektorow-wroclaw` i polskie znaki we wpisach.
- **Te same słowa.** `seo_guard.py porownaj` porównuje każdą stronę z zapisem sprzed zmiany: adres, tytuł, H1, frazy usług, ilość treści, linki i dane strukturalne.
- **Te same zapytania.** `seo_guard.py zapytania` sprawdza na eksporcie z Search Console, czy słowa, których ludzie szukają, nie zeszły z tytułu i nagłówków. Pierwsza próba pokazała, że skrócone tytuły zgubiły „czyszczenie” i „mobilne”. Wróciły.
- **Pytania i opisy usług** ze strony głównej są teraz w rozwijanych częściach. Google dopuszcza taki układ, gdy treść jest w kodzie strony od razu, a nie doczytuje się po kliknięciu ([zalecenia dla telefonów](https://developers.google.com/search/docs/crawling-indexing/mobile/mobile-sites-mobile-first-indexing)). Tak jest tutaj.
- Dane strukturalne strony głównej podają [nazwę witryny](https://developers.google.com/search/docs/appearance/site-names). Bez ocen i opinii.

| Adres | Czego szuka klient | Dowód | Ryzyko | Co zrobiono | Pomiar | Cofnięcie |
| --- | --- | --- | --- | --- | --- | --- |
| `/` | pranie i czyszczenie tapicerki, auta, kanapy | najwięcej kliknięć w Search Console | największe: krótszy tytuł i mniej tekstu | tytuł z usługą, miastem, „mobilne” i „czyszczenie”, H1 bez zmian | kliknięcia i pozycja fraz o autach i kanapach | poprzednia wersja programu |
| `/wroclaw/pranie-tapicerki-meblowej-wroclaw` | meble, kanapy, narożniki | daleka średnia pozycja | małe | „czyszczenie kanap i narożników” w tytule, cennik i zdjęcia wyżej | wyświetlenia i pozycja | `cms_content.py undo` |
| `/wroclaw/pranie-tapicerki-samochodowej-wroclaw` | tapicerka i wnętrze auta | jw. | małe | „czyszczenie wnętrza auta” w tytule | jw. | jw. |
| `/wroclaw/Polerowanie-reflektorow-wroclaw` | polerowanie i regeneracja lamp | kliknięcia mimo dalekiej pozycji | małe | „lampy” i „regeneracja” w tytule | jw. | jw. |
| `/wroclaw/pranie-dywanow-i-wykladzin-wroclaw`, `/wroclaw/pranie-materacy-wroclaw`, `/cennik` | dywany, wykładziny, materace, ceny | zapytania bez własnej strony | brak, to nowe adresy | osobne strony z ceną | czy Google je zaindeksował | `undo`, `/cennik` znika z programem |
| 20 stron dzielnic i ich lista | usługa z nazwą dzielnicy | pojedyncze kliknięcia | małe | początek tytułu i H1 z nazwą dzielnicy, słowa z dawnych tytułów | jw. | `undo` |
| wpisy na blogu | ciężarówki, lampy, narożnik po dzieciach | jeden wpis ma stałe kliknięcia | średnie przy zmianie tytułu | frazy z dawnych tytułów zostały | jw. | `undo` |

Liczby z Search Console są prywatne i nie trafiają do repozytorium.

## Szybkość

Laboratorium, telefon na wolnym łączu z czterokrotnie spowolnionym procesorem, mediana z trzech przebiegów na zmianę. „Przed” to nowa strona sprzed tego etapu, w tym samym środowisku, a nie działające nclean.pl. To nie są dane prawdziwych użytkowników.

| Strona | LCP przed | LCP po | CLS po | Pobrane przed | Pobrane po |
| --- | --- | --- | --- | --- | --- |
| Główna | 1,39 s | 1,28 s | 0 | 325 kB | 364 kB |
| Meble | 1,02 s | 1,04 s | 0 | 184 kB | 208 kB |
| Auta | 1,03 s | 0,97 s | 0 | 173 kB | 107 kB |
| Reflektory | 1,03 s | 0,90 s | 0 | 167 kB | 103 kB |
| Krzyki | 1,02 s | 1,04 s | 0 | 132 kB | 86 kB |
| Cennik | 0,91 s | 0,98 s | 0 | 133 kB | 98 kB |
| Blog, lista | 1,91 s | 0,98 s | 0 | 202 kB | 78 kB |

Wcześniejszy pomiar tej samej strony głównej dał 1,49 s, więc różnice do około 0,2 s to rozrzut. Wniosek jest jeden: strona nie zwolniła, a lista bloga przyspieszyła. Główna i meble pobierają trochę więcej przez zdjęcia realizacji na pierwszym ekranie.

## Sprawdzone lokalnie

- `scripts/verify-site-browser.py`: droga od pierwszego ekranu do wysłanego zapytania w Chromium i w silniku Safari, telefon i komputer, awaria, brak JavaScriptu, zgoda na cookies. Ponad 450 sprawdzeń, bez błędów. Test działa też w CI, na stronie po próbnej publikacji.
- Test sam został sprawdzony siedmioma celowymi usterkami, na przykład: „Wstecz” wychodzi ze strony, zła suma, pola znikają po awarii, dolny pasek zasłania „Wyślij” albo stopkę. Wykrył wszystkie.
- 155 testów strony, wspólny scenariusz strona i CRM, próbna publikacja z cofnięciem całości i jednej strony.
- Dostępność (axe) na 40 adresach i w otwartych oknach, klawiatura na 7 stronach, szerokości 320, 360, 768 i 1024 px.
- Porównanie z publiczną stroną: 31 stron, bez błędów.

## Znalezione przy próbach cofania

Kroki „Jak czyścimy”, „Warto wiedzieć”, pytania, cennik i zdjęcia usługi nie mają w bazie zapisanej kolejności. Strona pokazuje je tak, jak leżą w tabeli, a baza wstawia nowe wiersze w wolne miejsca, czasem przed pozostałe. Działo się to także przy zwykłym zapisie usługi w panelu: w próbie 51 pomieszanych list na 400 zapisów. Po wgraniu treści skutkiem była też odmowa `undo`, bo narzędzie brało inną kolejność za ręczną zmianę.

Teraz panel i `cms_content.py` po zapisie sprawdzają kolejność i układają wiersze ponownie, aż będzie dobra. Budowa bazy się nie zmienia. Pilnują tego test panelu (120 zapisów) i próba publikacji (12 wgrań i cofnięć). Oba testy bez poprawki się nie udają.

## Do decyzji właściciela

- **12 miesięcy gwarancji na polerowanie reflektorów.** Dotąd obiecywał ją tylko tytuł i opis w Google, na stronie nie było o niej ani słowa. Teraz jest w obu miejscach. Jeśli już nie obowiązuje, trzeba usunąć ją z opisu i ze strony.

## Czego to nie obiecuje

Pozycji nie da się zagwarantować. Po zmianie tytułów wyniki mogą się wahać przez kilka tygodni. Dlatego po publikacji jest kontrola po 7, 14 i 28 dniach, a każdą część można cofnąć osobno. Kroki są w `deploy/PUBLIKACJA.md`.
