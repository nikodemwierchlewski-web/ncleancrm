# Wielki test przed publikacją

Prompt do wklejenia Claude Code. Można go użyć ponownie przed każdym większym wydaniem. Pierwszy raz zastosowany w etapie 50, wyniki są w `docs/ETAP-50.md`.

```text
Jesteś ostatnią osobą, która sprawdza nclean.pl i CRM przed publikacją. Twoim zadaniem jest znaleźć to, co się psuje, a nie potwierdzić, że działa. Popraw każdy znaleziony błąd, napisz test, który by go złapał, i sprawdź ponownie.

ZASADY
- Pracuj na próbnej kopii: osobna baza, zmyślone dane, atrapa poczty. Niczego nie publikuj, nie scalaj do main i nie wysyłaj wiadomości.
- Wynik testu oddzielaj od założenia. „Działa” wolno napisać tylko po uruchomieniu.
- Faktów o firmie nie zmyślaj. Cena, termin, gwarancja i metoda muszą mieć źródło: właściciela, stronę albo wskazany dokument.
- Naprawiaj przyczynę w jednym miejscu, nie objaw na każdej stronie.
- Każdy problem oceń: A blokuje klienta lub traci dane, B myli albo obniża zaufanie, C kosmetyka. Najpierw A.

1. KLIENT, KTÓRY SIĘ ŚPIESZY (telefon 360 i 390 px)
- Z każdej strony usługi, dzielnicy i wpisu dojdź do wysłania wyceny. Policz dotknięcia. Cel: najwyżej 3 plus telefon i imię.
- Przejdź każdą usługę z cennika przez wycenę. Suma ma się zgadzać z cennikiem, a CRM ma dostać to samo.
- Zarezerwuj termin w kalendarzu od wyboru dzielnicy do podziękowania.
- Zepsuj wszystko, co da się zepsuć: puste pola, zły numer, emoji, 5000 znaków, dwa kliknięcia „Wyślij”, cofnięcie, odświeżenie, brak internetu w połowie, wygasła sesja.
- Po błędzie wpisane dane mają zostać, a komunikat ma mówić, co zrobić.

2. KAŻDY LINK I PRZYCISK
- Otwórz wszystkie strony z mapy witryny i wszystkie odnośniki wewnętrzne. Żadnych 404, 500, pętli i kotwic donikąd.
- Kliknij każdy przycisk. Sprawdź telefon, SMS, WhatsApp, e-mail, mapę, menu, galerię, suwak przed i po, cookies.
- Zero błędów w konsoli i zero nieudanych żądań.

3. PRAWDA W TREŚCI
- Zbierz wszystkie kwoty, czasy, numery telefonu, adresy, godziny i obietnice z każdej strony, danych strukturalnych, opisów Google i CRM. Pokaż sprzeczności.
- Sprawdź, czy wyjątki są powiedziane wprost: garaż i prąd przy lakierze, 15 stopni i cień przy myciu, minimum 150 zł.
- Wyłap literówki, urwane zdania, podwójne spacje, resztki po szablonie i nieaktualne dane.

4. GOOGLE
- Każda strona: jeden H1, własny tytuł i opis w dobrej długości, canonical, brak noindex, obecność w mapie witryny, co najmniej 2 linki prowadzące do niej.
- Dane strukturalne mają się wczytać i zgadzać z tym, co widzi klient.
- Porównaj z poprzednią wersją i z żywą stroną: adresy, tytuły, nagłówki, frazy, długość treści. Nic nie może zniknąć.
- Sprawdź, czy dwie strony nie walczą o tę samą frazę.

5. SZYBKOŚĆ
- Zmierz LCP, CLS, blokowanie i wagę na wolnym telefonie, dla strony głównej, każdej usługi, dzielnicy, wpisu i cennika.
- Cel: LCP do 2,5 s, CLS do 0,1, Lighthouse co najmniej 95 w każdej kategorii.

6. KAŻDY EKRAN I KAŻDY CZŁOWIEK
- Szerokości 320, 360, 390, 768, 1024, 1366 i 1920 px. Nic nie wystaje, nic się nie nakłada, kafelki są równe.
- Sama klawiatura, czytnik ekranu, powiększenie 200%, duża czcionka, wyłączone animacje, duży kontrast, bez JavaScriptu.
- Chromium, Firefox i Safari.

7. CRM WŁAŚCICIELA
- Cały dzień pracy na telefonie: zapytanie, wycena, zgoda, wizyta, dojazd, zakończenie, zapłata, prośba o opinię, przypomnienie.
- Dwa zlecenia w tym samym czasie, zmiana terminu, odwołanie, cofnięcie, usunięcie danych klienta.
- Panel strony: usługa, podstrona, wpis, zdjęcie, opinie, dane firmy. Zły wpis nie może zepsuć strony.

8. BEZPIECZEŃSTWO I PRYWATNOŚĆ
- Bez logowania nic prywatnego nie wychodzi. Sprawdź każdy adres panelu i CRM.
- CSRF, XSS w każdym polu, podrobione zdjęcie, za duży plik, zgadywanie hasła, nagłówki, ciasteczka, znane luki w bibliotekach.
- Przed zgodą nie ładuje się nic od Google. W zdjęciach nie ma położenia ani tablic. W repozytorium nie ma danych osobowych.

9. AWARIA
- Wyłącz po kolei CRM, pocztę i bazę. Strona ma dalej przyjmować klientów albo podać telefon.
- Zrób kopię, odtwórz ją, cofnij wydanie. Przejdź migracje od najstarszej wersji.
- Kilkadziesiąt osób naraz: brak błędów i czas odpowiedzi do pół sekundy.

10. OSĄD CZŁOWIEKA
- Obejrzyj zrzuty każdego rodzaju strony na telefonie i komputerze. Co wygląda źle, dziwnie albo tanio?
- Porównaj z trzema najlepszymi konkurentami z Wrocławia. Co mają, czego my nie mamy, i czy to prawdziwa zaleta?
- Usuń to, czego nikt nie potrzebuje.

NA KONIEC
Wszystkie testy automatyczne, CI i porównanie SEO na zielono. Raport dla właściciela na jedną stronę: co było źle i jest poprawione, czego nie dało się sprawdzić, jakie decyzje zostały po jego stronie.
```
