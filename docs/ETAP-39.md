# Etap 39: newsletter PoloNarko w panelu strony

Stan: gotowe w kodzie, bez publikacji. Żadna wiadomość do ludzi nie wyszła, próby szły do atrapy poczty.

## Gdzie to jest

CRM → Więcej → Strona i blog → zakładka **Newsletter**, obok Wpisów, Usług i Podstron. Wcześniej te ekrany miały cztery osobne pozycje w menu „Konto” i otwierało je tylko konto administratora strony.

| Ekran | Co się tam robi | Adres |
| --- | --- | --- |
| Newsletter PoloNarko | lista osób po 50, szukanie po imieniu, adresie i telefonie, usuwanie z potwierdzeniem, lista do Excela | `/manage/narco-clients` |
| Wiadomość powitalna | tytuł i treść maila, który przychodzi zaraz po zapisie na polonarko.com | `/narko-newsletter` |
| Napisz wiadomość | jedna wiadomość do wszystkich z listy | `/narko-mailing` |

Pod listą jest też pobieranie kontaktów z formularza nclean.pl.

## Jak działa wysyłka

- Wiadomość dostają osoby z zapisaną zgodą, każda raz. Nikt nie widzi cudzych adresów.
- Przed wysłaniem trzeba potwierdzić liczbę osób. Enter w polu tytułu niczego nie wysyła.
- Pod treścią dopisuje się informacja, skąd ta wiadomość, z linkami do wypisania się i do zmiany danych na polonarko.com.
- Pierwsza setka idzie od razu. Gdy poczta odmówi, widać to na ekranie, a tekst zostaje do ponownego wysłania. Kolejne setki idą w tle co dwie sekundy.
- Jeden błędny adres nie zatrzymuje pozostałych (`mail.smtp.sendpartial`).

## Poprawione po drodze

- Lista do Excela pobiera się także wtedy, gdy ktoś nie ma telefonu. Doszła kolumna „Data zgody”.
- Lista osób to jedno zapytanie do bazy zamiast trzech na osobę.
- Formularz powitania pokazuje obecną treść, a nie puste pola.
- Usunięte: cztery stare szablony, ich skrypt i styl oraz dwie klasy.

## Uprawnienia

Przełącznik `NCLEAN_CRM_SITE_ENABLED=true` obejmuje teraz także newsletter i obie listy do Excela. Dostęp daje ważna sesja właściciela w CRM i kończy się po wylogowaniu. Zmiany dalej wymagają POST z tokenem. Sam dostęp do bloga (`CRM_BLOG`) i zwykłe konto nie wystarczą. Konto administratora strony działa jak dotąd.

## Bez zmian

- Adresy `/mail/api/polo-*`, z których korzysta polonarko.com, i ich odpowiedzi.
- Baza. Nie ma migracji.
- Adresy trzech ekranów. Dawny ekran `/profile/manage` przenosi na listę.

## Zgody

Ludzie z tej listy zapisali się na newsletter PoloNarko. Ofert ncLEAN nie wysyłaj im bez osobnej zgody.

## Sprawdzone

- 174 testy strony, 180 testów CRM.
- Cała droga od logowania w CRM na próbnej bazie ze zmyślonymi osobami i atrapą poczty: zapis z polonarko.com, powitanie, lista, szukanie, usunięcie, wysyłka, awaria poczty, oba pliki Excel i wejście bez logowania. Chrome i silnik Safari, telefon i komputer, po 45 sprawdzeń, 0 błędów.
- Dostępność i rozmiar przycisków przy szerokości 320, 360 i 1280 px: 0 uwag.
- Scenariusz `scripts/booking-e2e/test.py`: rezerwacja, panel i wylogowanie. Jego serwer próbny nie startował od czasu przebudowy zdjęć, brakowało w nim jednej klasy. Naprawiony, wchodzi też na newsletter.
- Lista 5000 osób otwiera się w ułamku sekundy, Excel pobiera się w 2 sekundy.

## Niesprawdzone

- Prawdziwa poczta i jej limity. Po publikacji zapisz się na polonarko.com własnym adresem i sprawdź, czy przyszło powitanie.
- Program zatrzymany w trakcie wysyłki nie dokończy setek, które czekały w tle.
