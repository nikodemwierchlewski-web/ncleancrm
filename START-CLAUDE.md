# NClean po etapie 10 — prompt dla Claude Code

Zacznij od audytu aktualnego GitHuba. Pracuj w repozytorium nikodemwierchlewski-web/ncleancrm, gałąź integration/etap-9. Sprawdź HEAD, status, różnice z origin/main oraz nowsze prace innych osób. Zachowaj ich zmiany. Użyj gałęzi roboczej. Bez wdrażania, scalania do main, wiadomości do klientów, dostępu do produkcyjnej bazy i tworzenia podglądu dla właściciela. Oszczędzaj tokeny, raportuj zwięźle po polsku.

## Stan po etapie 11

Gałąź `claude/etap-11`, start z `ad72583`. Audyt scalenia i etap 11 opisuje `docs/audit/ETAP-11.md`. Najbliższa migracja to V40. Etap 12 wykonany, plan i mapa przekierowań są w `docs/seo/ETAP-12.md`. Etap 13a wykonany w kodzie, bez publikacji, opis w `docs/seo/ETAP-13A.md`. Etap 13b wykonany w kodzie, bez publikacji, opis i instrukcja wgrania treści w `docs/seo/ETAP-13B.md`. Etap 14 wykonany w kodzie, bez publikacji, opis w `docs/seo/ETAP-14.md`. Etap 15 wykonany w kodzie, bez publikacji, opis w `docs/seo/ETAP-15.md`. Etap 16 wykonany w kodzie, bez publikacji, opis w `docs/ETAP-16.md`. Etap 17 wykonany w kodzie, bez publikacji, opis w `docs/ETAP-17.md`, instrukcja w `deploy/PUBLIKACJA.md`. Etap 18, audyt wyglądu i obsługi, wykonany w kodzie, bez publikacji, opis w `docs/ETAP-18.md`. Etap 19, strona tapicerki samochodowej i dojazd gratis, bez publikacji, opis w `docs/seo/ETAP-19.md`. Etap 20, automatyczna próba publikacji strony, bez publikacji, opis w `docs/ETAP-20.md`. Etap 21, ceny i wycena na stronach dzielnic, bez publikacji, opis w `docs/seo/ETAP-21.md`. Etap 22, blog, bez publikacji, opis w `docs/seo/ETAP-22.md`. Etap 23, strona główna, bez publikacji, opis w `docs/seo/ETAP-23.md`. Etap 24, strony dzielnic i usunięte obietnice o koronawirusie, bez publikacji, opis w `docs/seo/ETAP-24.md`. Etap 25, cała droga klienta na stronie i w CRM, bez publikacji, opis w `docs/seo/ETAP-25.md`. Etap 26, kliknięcia numeru telefonu w wynikach sprzedaży, bez publikacji, opis w `docs/ETAP-26.md`. Etap 27, zgoda na cookies i polityka prywatności, bez publikacji, opis w `docs/ETAP-27.md`. Etap 28, strona prania materacy, bez publikacji, opis w `docs/seo/ETAP-28.md`. Etap 29, cennik z liczeniem i lista w wycenie CRM, bez publikacji, opis w `docs/seo/ETAP-29.md`. Etap 30, brakujące usługi ze strony w cenniku CRM, bez publikacji, opis w `docs/ETAP-30.md`. Następny krok to publikacja, wyłącznie po decyzji właściciela. Etap 31 (szybsza praca na telefonie: zdjęcia, zamknięcie dnia, wydatek, dzielnica z adresu) wykonany w kodzie, bez publikacji i bez migracji, opis w `docs/ETAP-31.md`.

## Punkt startu

W 8a8a6d0 połączono main 79fecd3 z CRM 8B, rozwiązując 19 konfliktów. CRM jest w korzeniu, osobny CMS w handoff/CMS. Nie nakładaj ponownie patchy. ETAP-9-CLAUDE.md opisuje starszy stan. Stos to Spring Boot, Thymeleaf, Java 17, Sass i dwie bazy PostgreSQL. Migracje CRM V26–V34, osobny deploy/cms-contact-outbox.sql w CMS. Blog i media produkcyjne pozostają poza repozytorium.

Etap 10 obejmuje zapis wycen bez multipart, powrót do właściwej karty, komunikaty godzin pracy, pełne okno 21 dni w panelu, ostrzeżenie od 40 z 50 spraw, filtr usług, mobilny przycisk zapisu i testy. Sprawdź to niezależnie.

## Audyt przed zmianami

1. Przeczytaj docs/rezerwacje-online.md, skrzynka-zapytan.md, integracja-blog.md, podpowiedzi-terminow.md, po-wizycie.md, wyniki-sprzedazy.md oraz scripts/booking-e2e/README.md. Sprawdź CI i działanie z czystej instalacji. Użyj oddzielnych pustych baz, atrap SMTP, fikcyjnych danych i zdjęć. W części IT adres bazy jest stały, sprawdź go przed uruchomieniem.
2. Uruchom testy Maven obu projektów, JS i Chromium. Powtórz cały końcowy test.py od początku na świeżej bazie. Dotychczas scenariusz standardowy i ostatni start dnia sprawdzono w osobnych przebiegach. Zweryfikuj właściciela z 17 i 30 usługami, stare wersje, dwa kliknięcia, błędne godziny, odmowę, oczekiwanie, brak sieci, wygasłą sesję, dwie akceptacje tego samego terminu i archiwum. Sprawdź 360, 390 i 1366 px, klawiaturę i faktyczne kliknięcia pod dolną nawigacją. Bez JS musi pozostać działający formularz.
3. Po scaleniu dokładnie sprawdź Dzisiaj, dodawanie zlecenia z kalendarza i kartoteki, duplikaty telefonu, notatki poprzedniej wizyty, timer, zdjęcia, chemię, przychód, koszty, paliwo, rozliczenie i zamknięcie dnia. Sprawdź wspólne logowanie właściciela i wylogowanie z CMS. Nie zakładaj poprawności na podstawie samych testów jednostkowych.
4. Podaj krótko problemy P0/P1/P2 z dowodem, skutkiem i testem odbioru. Napraw potwierdzone blokery i przejdź do etapu 11 bez oczekiwania na zgodę na odwracalne zmiany w kodzie.

## Etap 11 — ergonomia i sprzedaż

Zachowaj 8-bit Tycoon, Ncleanka i usprawnienia Claude’a z PR 4–14. Skróć karty zgłoszeń. Na wierzchu status, klient, usługa, kwota, telefon i następne działanie. Szczegóły rozwijane, zachowane położenie po zapisie. W Dzisiaj priorytet ma najbliższa wizyta, telefon, nawigacja i start. Sprawdź przypadki kolejki 39/40/49/50/51 i wydajność pełnych 21 dni przy 50 sprawach. Zachowaj ochronę przed nadużyciami. Wycena wstępna powinna działać z samą dzielnicą, pełny adres wymagany przed zatwierdzeniem wizyty. Zaplanuj migrację i testy integralności.

Właściciel sam ustala godziny. CRM pokazuje zajętość, plan dzielnic, wyjątki i bufory. Sugestie według lokalizacji z ręczną korektą. Nie traktuj słownika osiedli jako pełnego geokodowania. Klient wybiera termin z jednym wymaganym zdjęciem JPG/PNG do 8 MB albo pyta o termin bez obowiązku zdjęcia. Tylko ręczna akceptacja blokuje termin. Bez automatycznej wysyłki SMS. Zdjęcia klientów prywatne. Zachowaj przypomnienia, obsługę po wizycie, raporty i jedno logowanie właściciela.

## Dalszy plan po odbiorze etapu 11

- 12. Audyt SEO Wrocław na świeżych GSC i Planerze. TOP1 meble i ochrona pozycji aut, potem reflektory i wykładziny. Zmierz stan wyjściowy dla zapytania, URL, urządzenia i konwersji. Nie deklaruj pozycji bez danych.
- 13–15. Mobile first w obecnym CMS, spójny nagłówek, stopka, usługi, dzielnice, blog i edytor. Zachowaj 32 dotychczasowe adresy i treści, pisownię URL, logo oraz telefon 696857244. Główne CTA Poproś o wycenę, łatwy telefon i Sprawdź termin. Przekazuj wybraną usługę. Popraw sitemap, canonical, link Instagram, ID, publiczne kontrolki administracyjne i wagę galerii. Tylko autentyczne realizacje i potwierdzone opinie. ImageGen wyłącznie do ilustracji. Zmierz LCP i CLS przed i po.
- 16. Oddziel źródła klienta i zapytania, Google organiczne, Mapy, Ads, usługę i stronę wejścia. Licz wykonaną sprzedaż bez podwójnego zaliczania wycen.
- 17. Kopie, odtworzenie, test migracji treści i mediów, HTTPS, sesje, uprawnienia, retencja danych, procedura wycofania. Publikacja wyłącznie po decyzji właściciela.

Zakończ bieżącą sesję po audycie, naprawach i spójnym, przetestowanym fragmencie etapu 11. Zapisz postępy na GitHubie. Podaj commit, testy, ograniczenia i następny krok. Nie rozpoczynaj przebudowy publicznej strony w tej sesji.
