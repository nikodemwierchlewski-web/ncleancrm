# Etap 36: poradnik i brakujące odpowiedzi

Zrobione w kodzie, bez publikacji. Bez zmian w bazie.

## Dlaczego

Ludzie trafiają na stronę z pytaniami, na które nie było odpowiedzi: ile trwa pranie, czy czyścicie skórę, całe auto w środku, ozonowanie, wózki. Wszystkie fakty są od właściciela, ze strony i z okien usług. Nie ma nowych cen, liczb ani obietnic.

## Co się zmieniło

- **Nowy wpis „Ile trwa pranie tapicerki, ile schnie i co przygotować”** (`/blog/ile-trwa-pranie-tapicerki-i-ile-schnie`): tabela czasów, przygotowanie w domu i przy aucie, czego pranie nie zrobi, pytania i linki do usług. Ten link można wysłać klientowi przed wizytą.
- **Strona tapicerki samochodowej**: pięć pytań (całe auto w środku, czas prania, skóra i alcantara, ozonowanie, kabiny ciężarówek) i pozycja „Czyszczenie skórzanej tapicerki” od 200 zł. Ta cena była dotąd tylko w starym oknie usługi. Pozycja sama pojawia się w `/cennik`, a w CRM trafia do „Dodaj ręcznie”.
- **Strona mebli**: co przygotować (prąd i ciepła woda), skórzane kanapy, wózki i foteliki.
- **Strony materacy i dywanów**: link do poradnika.
- **Opisy zdjęć we wpisach** mówią, co widać na zdjęciu. Dotąd były listą haseł, takich samych przy każdym zdjęciu.
- **Galerie** otwierają się też z klawiatury, a każde zdjęcie ma swój numer.
- **Drobiazgi dostępności**: przycisk „Wycena” na telefonie ma zgodną nazwę dla czytników, kropki pod wpisami na stronie głównej są szerzej rozstawione, a strzałki mają polskie opisy.

## Wgranie

Razem z pozostałą treścią, krok z `cms_content.py apply` w `deploy/PUBLIKACJA.md`. Skrypt umie teraz dodać nowy wpis. Podpisuje go autor najnowszego wpisu, data to dzień wgrania. Polecenie `undo` usuwa ten wpis i przywraca dawne opisy zdjęć. Gdy ktoś zmieni go wcześniej w panelu, skrypt niczego nie cofnie.

## Sprawdzone lokalnie

- Wgranie i cofnięcie na kopii treści: baza po cofnięciu identyczna jak przed wgraniem. Zmiana zrobiona w międzyczasie w panelu zatrzymuje skrypt.
- Próba publikacji na pustej bazie: 55 z 55 sprawdzeń z treścią, 43 z 43 bez niej.
- 100 testów strony bez błędów.
- 360, 390 i 1440 px: nic nie wystaje, wszystkie linki działają, galerie działają z klawiatury.
- Automatyczny test dostępności na 8 adresach, telefon i komputer: bez uwag.

## Do decyzji właściciela

Czy czyścicie też łóżka tapicerowane (rama i zagłówek)? Klienci tego szukają, a strona o tym milczy. Jeśli tak, wystarczy dopisać pytanie i cenę.
