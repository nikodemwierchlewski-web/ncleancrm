# Etap 50: wielki test przed publikacją

Stan: gotowe w kodzie, bez publikacji. Migracja V45, następna wolna to V46.

Test prowadzi [WIELKI-TEST-PRZED-PUBLIKACJA.md](prompts/WIELKI-TEST-PRZED-PUBLIKACJA.md). Wszystko działo się na próbnej kopii ze zmyślonymi danymi.

## Znalezione i poprawione

Klient:

- Kalendarz kazał dodać zdjęcie, zanim przyjął rezerwację. Teraz zdjęcie jest nieobowiązkowe (V45), a właściciel widzi w skrzynce, że go brakuje. **To zmiana dawnej zasady.**
- Gdy CRM nie działa, „Pokaż wolne godziny” prowadziło do strony błędu. Teraz w tym miejscu jest „Zadzwoń i ustal termin”.
- Wybór całego cennika razem z najdłuższym opisem był odrzucany. Limit opisu to teraz 2500 znaków.
- Przy bardzo dużej czcionce w telefonie dolny pasek ucinał słowo „Termin”.
- Otwarte pytanie o cookies zasłaniało element zaznaczony klawiaturą.
- W formularzu rezerwacji pole „Adres wizyty” przyklejało się do telefonu. Ma teraz taki sam odstęp jak reszta.
- SMS z wyceną poniżej minimum pisał „w tej kwocie wyczyścimy coś jeszcze”. Teraz podaje, ile brakuje do 150 zł. Pierwsza wersja tej poprawki podawała na ekranie właściciela złą kwotę. Błąd wyszedł przed zamknięciem etapu, jest poprawiony i pilnuje go test.

Właściciel:

- „Potwierdź wykonanie i kwotę” nic nie robiło, gdy podział ceny na usługi nie zgadzał się z sumą. Powód był w zwiniętej sekcji. Teraz sekcja sama się rozwija.
- Opinie były wpisane w kod. Teraz są w panelu strony, w zakładce „Opinie”: dodawanie, poprawianie i usuwanie. Do każdej potrzebny jest link do oryginału w Google albo na Facebooku.
- Sześć zakładek panelu nie mieściło się na telefonie. Są w dwóch rzędach.
- Hasło do CRM można było zgadywać bez końca. Po 10 błędach z jednego adresu jest 15 minut przerwy.

Google:

- Krótszy opis strony `/cennik` i ścieżka (BreadcrumbList) na `/blog`.

## Sprawdzone, bez błędów

| Obszar | Wynik |
|---|---|
| Linki | 640 adresów, 46 stron w mapie, żadnego martwego linku ani złej kotwicy |
| Klikalność | 13 735 elementów na 147 widokach strony, 34 ekrany CRM w dwóch szerokościach |
| Zapytanie o wycenę | z każdej z 46 stron jednym dotknięciem, z właściwą usługą |
| Psucie formularzy | puste pola, zły numer, brak internetu, dwa dotknięcia, wygasła sesja, bez JavaScriptu |
| Szerokości | 19 rodzajów stron od 320 do 1920 px, czcionka do 200% |
| Dostępność | axe: 0 naruszeń na 98 widokach strony, zamówienie samą klawiaturą działa |
| Szybkość (Lighthouse, telefon) | strona główna 96, osiem innych rodzajów stron (z cennikiem) 100, LCP do 1,8 s, CLS 0 |
| SEO wobec etapu 49 | 47 stron, 0 błędów, 1 uwaga: skrócony opis cennika |
| Panel | 50 zapisów bez zmian nie zmieniło ani jednej strony publicznej |
| Dostęp bez logowania | 192 adresy panelu i CRM, 31 prób obejścia: nic prywatnego nie wychodzi |
| Zdjęcia od klientów | podróbki, „bomba” i pliki ponad 15 MB odrzucone, położenie GPS usuwane |
| Cookies | przed zgodą i po odmowie Google nie dostaje nic |
| Awarie | bez CRM i bez poczty zapytania są przyjmowane i same dochodzą później. Bez bazy strona pokazuje telefon i wraca sama |
| 40 osób naraz | 1418 odpowiedzi w 12 s, 0 błędów, połowa do 0,34 s |
| Testy automatyczne | strona 210, CRM 190, 11 zestawów CRM w przeglądarce |

## Porównanie z konkurencją

Strony główne pięciu firm z Wrocławia: uniclean.pl, klinika-czystosci.pl, pogromcyplam.pl, cleantapi.pl i panda-cleaner.pl. Pomiar z 25–26 grudnia 2026 r., automatyczny, z samego kodu strony.

- Pierwsza kwota jest u nas po ok. 650 znakach tekstu. U czterech firm po 3300–7600 znakach, piąta nie podaje kwot na stronie głównej.
- Strona główna ma u nas 6 plików skryptów. Trzy z tych firm mają ich od 16 do 31, dwie mniej niż my.
- Trzy firmy mają film na stronie głównej. U nas jest tylko link do kanału YouTube. Panel ma już pole „Film z YouTube” przy każdej usłudze, ale żadna podstrona w próbnej kopii go nie używa. Wystarczy 20–30 sekund z telefonu: brudna woda z odkurzacza albo reflektor przed i po.
- Trzy firmy nazywają swój sprzęt lub środki na stronie głównej. U nas nie ma na niej nazwy odkurzacza ani chemii do tapicerki.
- Jedna chwali się 800 opiniami, my ponad 100. Nadrabia się to prośbą o opinię po każdej wizycie. CRM ma do tego przycisk.

Filmu, sprzętu i opinii nie da się wymyślić. Czekają na materiały właściciela.

## Ograniczenia

- Szybkość mierzona na próbnym komputerze, bez drogi przez internet. Na serwerze może być inna.
- Przy 40 osobach naraz 5% odpowiedzi trwało od 0,8 do 2 s. Cel „pół sekundy” spełnia więc typowa odpowiedź, a nie każda. Ten sam komputer udawał wtedy 40 osób i obsługiwał stronę.
- Edytor tekstu w panelu pochodzi z zewnętrznego serwera, którego środowisko prób nie dopuszcza. Po zamknięciu etapu sprawdzono go z tymi samymi plikami z npm (6.8.6), na 390 i 1366 px. Samego pobrania z tamtego serwera nie sprawdzono.
- Firefoksa nie sprawdzono, choć prompt go wymienia. Testy szły w Chromium i w silniku Safari.
- Bez bazy nie działa cała strona, zostaje telefon. Tak było też wcześniej.
- Dwóch klientów może poprosić o tę samą godzinę, dopóki właściciel jednej nie zatwierdzi. To zamierzone.
- Połączenia telefonicznego, prawdziwego SMS-a i WhatsAppa nie da się sprawdzić bez telefonu.

## Do decyzji właściciela

- Publikacja. `main` i działająca strona są nietknięte.
- Repozytorium jest publiczne. Można je ukryć w ustawieniach GitHuba, ale najpierw trzeba dać dostęp osobie z serwerem.
- Pytania o polerowanie lakieru z [ETAP-49.md](ETAP-49.md) są nadal otwarte.
