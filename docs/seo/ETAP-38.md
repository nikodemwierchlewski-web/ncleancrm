# Etap 38: audyt SEO, strona o praniu kanapy i narożnika, lżejsze zdjęcia

Stan: gotowe w kodzie i w przygotowanej treści, bez publikacji. Dotychczasowe adresy bez zmian, doszedł jeden.

## Publiczna strona a nowa

Laboratorium, 24.12.2026. Lighthouse 13 z ustawieniami PageSpeed Insights dla telefonu, mediana z trzech przebiegów. Obie wersje na tym samym komputerze: publiczna jako lokalna kopia jej plików z tymi samymi nagłówkami, nowa jako działający program za próbnym Nginx Proxy Managerem. To nie są dane prawdziwych użytkowników.

| Strona | Publiczna: wynik | LCP | CLS | Pobrane | Nowa: wynik | LCP | CLS | Pobrane |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Główna | 93 / 81 / 96 / 100 | 2,8 s | 0,024 | 1117 kB | 100 / 100 / 100 / 100 | 0,9 s | 0 | 362 kB |
| Meble | 97 / 88 / 96 / 100 | 2,1 s | 0 | 1110 kB | 100 / 100 / 100 / 100 | 0,8 s | 0 | 172 kB |
| Auta | 96 / 88 / 96 / 100 | 2,3 s | 0 | 919 kB | 100 / 100 / 100 / 100 | 0,8 s | 0 | 359 kB |
| Reflektory | 97 / 88 / 96 / 100 | 2,1 s | 0 | 908 kB | 100 / 100 / 100 / 100 | 0,8 s | 0 | 336 kB |
| Kanapy i narożniki | nie ma takiej strony | | | | 100 / 100 / 100 / 100 | 0,8 s | 0 | 294 kB |
| Krzyki, blog | | | | | 100 / 100 / 100 / 100 | 0,8 s | 0 | 71 i 179 kB |
| Wpis o lampach | | | | | 99 / 100 / 100 / 100 | 2,0 s | 0 | 277 kB |

Liczby to kolejno: wydajność / dostępność / dobre praktyki / SEO. LCP to czas do pokazania głównej treści, CLS to skakanie strony (0 oznacza brak).

| Technika | Publiczna | Nowa |
| --- | --- | --- |
| `robots.txt` | brak (404) | jest, wskazuje mapę strony |
| `www.nclean.pl` | druga kopia strony | 301 na adres bez www |
| Kanoniczny adres strony głównej | brak | jest |
| Tytuł strony głównej | bardzo długi, Google go ucina | usługa i miasto na początku |
| Dane strukturalne | brak | firma, usługi, okruszki, wpisy |
| Nagłówek H1 | wpisy mają po 2–3 | zawsze jeden |
| Stare adresy `/uslugi/…` | 404 | 301 na właściwą usługę |
| Nieistniejąca podstrona | błąd 500 | 404 z telefonem i menu |
| Cennik | brak strony | `/cennik` |

## Strona `/wroclaw/pranie-kanapy-i-naroznika-wroclaw`

Zapytania o kanapy, sofy i narożniki to duża grupa z daleką pozycją i małą liczbą kliknięć. Odpowiadała na nie strona główna, a konkurencja ma na nie osobne podstrony. Dlatego powstała jedna strona o kanapach, narożnikach i wersalkach.

- **Fakty** pochodzą ze strony mebli, poradnika o schnięciu i wpisu o narożniku. Bez nowych obietnic, ocen i opinii.
- **Ceny** strona bierze z cennika na stronie mebli. W treści służą do tego elementy `data-cena="nazwa pozycji"`. Po zmianie ceny w panelu zmienia się też tu. Wyjątek: „od 120 zł” w tytule i opisie dla Google jest wpisane na stałe, tak jak „od 80 zł” przy materacach.
- **Zdjęcia** to realizacje z galerii mebli, bez foteli i krzeseł.
- **Linki** z menu, stopki, strony głównej, mebli, materacy, dzielnic, poradnika i wpisu o narożniku pojawiają się same, gdy strona jest w bazie. Bez niej prowadzą jak dotąd do mebli.
- **Wycena** otwiera się na kanapach i narożnikach. „Dodaj” zaznacza tylko tę jedną pozycję.

| Adres | Czego szuka klient | Dowód | Ryzyko | Co zrobiono | Pomiar | Cofnięcie |
| --- | --- | --- | --- | --- | --- | --- |
| `/wroclaw/pranie-kanapy-i-naroznika-wroclaw` | kanapa, sofa, narożnik, wersalka, cena | duża grupa zapytań bez własnej strony, konkurencja ma osobne podstrony | przez kilka tygodni może się zamieniać w wynikach ze stroną główną | nowa strona z cennikiem, mierzeniem narożnika, plamami, schnięciem i pytaniami | fraza i strona w Search Console po 14 i 28 dniach | `cms_content.py undo PLIK pranie-kanapy-i-naroznika-wroclaw` |
| `/wroclaw/pranie-tapicerki-meblowej-wroclaw` | meble ogólnie | jw. | małe, treść została cała | linki do szczegółów o kanapach | pozycja „pranie tapicerki meblowej” | `undo` |
| `/`, `/blog`, dzielnice | bez zmian | jw. | znikome | linki do nowej strony, lżejsze zdjęcia | jw. | poprzednia wersja programu |

Po cofnięciu adres nowej strony nie daje błędu, tylko prowadzi na stronę mebli (302). Tak samo działa teraz strona materacy.

Kolejnych takich stron na razie nie dokładaj. Najpierw trzeba zobaczyć po 28 dniach, czy ta pomogła.

## Zdjęcia i skakanie strony

- Każde zdjęcie ma trzy rozmiary: 320, 560 i 800 pikseli. Telefon pobiera najmniejszy, który wystarcza na jego ekran.
- Zdjęcia wstawione w panelu dostają szerokość i wysokość przy wyświetlaniu, także te obrócone przez telefon. Tekst pod nimi nie ucieka w dół.
- Okienko cookies i kreska suwaka przesuwają się bez zmiany układu strony.

## Sprawdzone lokalnie

- `seo_guard.py porownaj`: 37 dotychczasowych stron, 0 błędów i 0 uwag.
- `seo_guard.py zapytania` na eksporcie z 12 miesięcy: żadne zapytanie nie ma gorzej, część ma lepiej.
- `check_site.py`: cennik na nowej stronie zgadza się z cennikiem mebli, linki i zdjęcia działają.
- `scripts/verify-site-browser.py` w Chromium i w silniku Safari, telefon i komputer, razem z nową stroną i pomiarem skakania.
- 167 testów strony i 178 testów CRM, próba publikacji z cofnięciem nowej strony i odtworzeniem kopii.
- Nginx Proxy Manager w osobnym kontenerze, z certyfikatem i CRM w ustawieniach serwera: kalendarz, rezerwacja, logowanie, limity. Kroki są w `deploy/PUBLIKACJA.md`. Przy okazji ciasteczko „nie wylogowuj mnie na tym urządzeniu” jest na serwerze zawsze oznaczone jako tylko dla https.

## Dla właściciela

- Wersalka ma tę samą cenę co kanapa 2/3-osobowa, a narożnik mierzy się po obu bokach, od rogu do końca. Jeśli robisz to inaczej, popraw te dwa miejsca w treści strony.
- Pozycji nie da się obiecać. Dopóki nowa wersja nie jest opublikowana, Google widzi tylko starą.
