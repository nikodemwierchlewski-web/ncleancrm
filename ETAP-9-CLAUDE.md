# NClean — kontynuacja po integracji 9

Pracuj na integration/etap-9. Porównaj z aktualnym origin/main przed dalszą pracą. Baza tej gałęzi zawiera main 79fecd3, CMS w handoff/CMS oraz zastosowany trójstronnie patch CRM 8B. Rozstrzygnięto 19 konfliktów. Nie nakładaj ponownie patchy z handoff ani deploy. Starszy START-DLA-CLAUDE opisuje stan sprzed integracji.

## Najpierw odbiór etapu 9

CRM jest w katalogu głównym. Spring Boot, Thymeleaf, Java 17, PostgreSQL, Flyway V26–V34. CMS ma osobną bazę, kompilację Sass i deploy/cms-contact-outbox.sql. Blog i pliki użytkownika pozostają poza GitHubem. Testuj tylko na pustych bazach, z fikcyjnymi danymi i atrapą poczty. Bez publikacji, scalania do main, generowania podglądu dla właściciela ani wysyłania wiadomości.

Przeszło 115 testów CRM z wybranymi IT na PostgreSQL i 8 skryptów JS. Ostatnie przesunięcie godzin w booking.html sprawdź ponownie. Test kalendarza strony używał wcześniejszego HTML testowego CMS. Brak pełnego odbioru przeglądarkowego po integracji. Uruchom świeżą kompilację obu aplikacji i testy opisane w scripts/booking-e2e/README.md. Sprawdź dostępność Docker i właściwe nazwy tymczasowych baz przed IT. Zachowaj usprawnienia Claude’a z PR 4–14, 8-bit Tycoon i Ncleanka. Sprawdź zwłaszcza ekrany Dzisiaj, wyszukiwanie na żywo, powtórzenie zlecenia, notatki klienta, ostrzeżenia o duplikacie, wybór dzielnicy, skróty daty, timer, zdjęcia, chemię i rozliczenia. Porównaj obsługę przy 360, 390 i 1366 px. Popraw regresje, nie usuwaj funkcji.

## Etap 10 — najpierw trzy regresje z audytu 8B

1. Przy 17 usługach edycja wyceny wysyła 53 części multipart. Tomcat zwraca 400 i mylący błąd zdjęcia. W session.js i online/quote.html zapewnij zwykłą wysyłkę danych bez plików. Zachowaj CSRF, wersję, szkic i powrót do karty. Sprawdź 17 i 30 usług, utworzenie i edycję, konflikt starej wersji i kilkukrotne kliknięcie.
2. Przy zmianie godzin fetch podąża za przekierowaniem, a druga nawigacja gubi komunikat. Zapewnij jedno przejście. Sprawdź 09–08 i 09–17 z JS i bez, status zgłoszenia i odrzucenie.
3. W scripts/booking-e2e/test.py wskaż jednoznacznie przycisk akceptacji. Testuj blokowanie przecięć dostępnych startów, także ostatniego startu dnia. Potwierdź dokładnie jedną wizytę przy równoczesnej akceptacji.

Dalej usuń ograniczenie widoku do 60 godzin przez wybór dnia z pełnych 21 dni. Ostrzegaj przed limitem 50 spraw. Wycena wstępna powinna działać bez pełnego adresu. Właściciel sam ustala godziny. Jedno zdjęcie JPG lub PNG do 8 MB wymagane przy wyborze terminu, opcjonalne przy pytaniu. Zajętość z CRM, dojazdy i dzielnice, ręczna akceptacja. Jedno logowanie właściciela do bloga i CRM. Zachowaj kopie, prywatność zdjęć i ręczną wysyłkę kontaktu po wizycie.

## Późniejsze etapy

Najpierw stabilność i krótsze karty CRM. Następnie SEO Wrocław i konwersja. Priorytet TOP1 meble i ochrona aut, dalej reflektory i wykładziny. Przed zmianami zbierz GSC i Planer. Zachowaj 32 istniejące adresy, polskie znaki, wielkość liter, artykuły, dzielnice, telefon 696857244 i oryginalne logo. Spójny layout mobilny wszystkich stron. Przekazuj wybraną usługę z CTA do formularza i CRM. Autentyczne realizacje, wyłącznie potwierdzone deklaracje. Obrazy generowane tylko jako ilustracje. Zmierz LCP i CLS przed i po. Rozdziel Google organiczne, Mapy, Ads oraz źródło klienta i zapytania. Nie deklaruj pozycji bez danych.

Zakończ po odbiorze integracji i trzech naprawach etapu 10. Podaj commit, wykonane testy, ograniczenia i następny krok. Nie wdrażaj produkcji.
