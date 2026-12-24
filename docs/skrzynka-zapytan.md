# 8B.3 • Wyceny z formularzy NClean

Właściciel widzi wyceny na ekranie `/online` obok rezerwacji i pytań o termin. Nowe i oczekujące wyceny wchodzą do licznika „Dzisiaj”. Archiwum pozwala przywrócić kartę. Zmiana statusu nie wysyła wiadomości i nie blokuje terminu.

## Włączenie

1. Wykonaj kopie obu baz i sprawdź odtworzenie na środowisku testowym. W CMS po zmianach 8B zastosuj kolejno `git apply --check <ścieżka-do-pliku>` oraz `git apply <ścieżka-do-pliku>` dla pliku `deploy/nclean-cms-8b3.patch`. Pomiń ten krok w CMS z już naniesioną zmianą.
2. W bazie CMS wykonaj raz `deploy/cms-contact-outbox.sql`, a potem `deploy/ops/strona-uprawnienia.sql`. Drugi plik zakłada osobne konto importera bez dostępu do bloga i użytkowników oraz pozwala kontu kopii czytać nową tabelę. Bez tego nocne kopie strony przestają powstawać. Na jego początku wpisz konto, którym strona łączy się z bazą.
3. W `/etc/nclean-crm/secrets.properties` ustaw cztery wiersze i uruchom CRM ponownie. Dane dostępu trzymaj poza repozytorium.
   ```properties
   crm.contact.enabled=true
   crm.contact.url=jdbc:postgresql://127.0.0.1:5432/nclean_cms
   crm.contact.username=crm_contact_reader
   crm.contact.password=…
   ```
   Gdy baza strony jest na innym serwerze, dopisz do adresu `?sslmode=verify-full` i skonfiguruj zaufany certyfikat.
4. Sprawdź brak ostrzeżenia synchronizacji w CRM. Uruchom CMS z `NCLEAN_CRM_CONTACTS=true` i dotychczasową konfiguracją poczty. Oba przełączniki domyślnie są wyłączone. Na środowisku testowym z atrapą poczty sprawdź oba formularze i zgodność liczby kart.
5. Przed produkcją ustal okres przechowywania danych i uwzględnij CRM w informacji o przetwarzaniu danych. Archiwizacja nie usuwa danych. Właściciel usuwa je w Ustawieniach, „Dane klientów”.

## Obsługa awarii

Po włączeniu kolejki CMS potwierdza przyjęcie po zapisie lokalnym. Poczta jest dodatkowym powiadomieniem bez automatycznych ponowień. Brak zapisu powoduje błąd formularza albo HTTP 503. Nie ma importu historycznych e-maili.

CRM pobiera do 50 zgłoszeń na cykl z przerwą 20 s. Usuwa z kolejki tylko po zatwierdzeniu transakcji CRM. Ponowienie tego samego UUID nie nadpisuje statusu. Ponowne ręczne wysłanie formularza tworzy nowe zgłoszenie. Przy ostrzeżeniu sprawdź łączność i uprawnienia. Monitoruj zaległości w CMS przez `SELECT count(*), min(submitted_at) FROM nclean_contact_outbox`. Nie opróżniaj kolejki ręcznie.

Przy wycofaniu wyłącz najpierw zapis w CMS, sprawdź obsługę poczty, pozwól CRM pobrać zaległości i dopiero wtedy wyłącz importer. Zachowaj obie tabele.

## 8B.5 • Od zapytania do zlecenia

Po migracji Flyway V33 w otwartym zapytaniu wybierz „Przygotuj wycenę”. CRM przenosi imię, telefon i treść zapytania oraz pokazuje e-mail, jeśli klient go podał (na stronie jest nieobowiązkowy). Sprawdź telefon, potwierdź dzielnicę i opcjonalnie podaj adres albo pobierz go z kartoteki. Do zapisu wyceny z formularza kontaktowego potrzebny jest adres wizyty. Usługi i ilości wybiera właściciel. Korekta zmienia cenę jednej jednostki.

Zapis w jednej transakcji przenosi źródło do archiwum i tworzy zgłoszenie z wyceną. W archiwum widać numer powiązanego zgłoszenia. Ten sam wpis można przekazać tylko raz. Osobne wysłania formularza są osobnymi zapytaniami.

W sekcji terminów wybierz godzinę, otwórz „Wiadomość do klienta” i skopiuj wycenę. Zmiana godziny aktualizuje tekst przy włączonym JavaScript. Sprawdź treść przed wysłaniem. CRM nie wysyła jej automatycznie. Propozycja nie blokuje godziny.

Po uzgodnieniu ceny i godziny sprawdź kartotekę. CRM wstępnie zaznaczy ją przy jednym dopasowaniu telefonu oraz zgodnym imieniu i adresie. Przy wspólnym numerze wskaż osobę albo utwórz nową kartotekę. Wybierz „Akceptuj i wpisz do kalendarza”. CRM jeszcze raz sprawdzi dostępność i wersję wyceny, zapisze zlecenie z uzgodnionymi kwotami i otworzy jego kartę.

## 8B.6 • Dzisiaj

Na ekranie bieżącego dnia kliknij liczniki pod datą. W każdej grupie zobaczysz maksymalnie trzy sprawy. Nowe zgłoszenia i sprawy oczekujące są ułożone od najstarszej daty wpływu. Cena pojawia się przy zapisanych pozycjach wyceny. Możesz zadzwonić, otworzyć wycenę lub zgłoszenie oraz zmienić status. Zmiana statusu nie wysyła wiadomości do klienta.

Ponowny kontakt obejmuje przypomnienia z kartotek przewidziane na dziś i wcześniejsze. Zaległe są pierwsze. Przycisk „Odłóż do jutra” przesuwa przypomnienie bez rejestrowania rozmowy. Rozmowę zapisz w kartotece.

Wolne okna są szacunkiem według zaplanowanych wizyt i godzin pracy w strefie Europe/Warsaw. CRM uwzględnia aktywne obszary, przygotowanie, pakowanie i czas na przejazd między wizytami. Pokazuje okna na co najmniej 30 minut z początkiem na siatce co pół godziny od otwarcia. Przed przyjęciem zlecenia sprawdź czas wybranych usług i ewentualne opóźnienie bieżącej wizyty. Kliknięcie okna otwiera formularz z datą i godziną. Samo otwarcie formularza nie zajmuje terminu.

## Krótkie karty i miejsce wizyty

Zwinięta karta pokazuje status, klienta, dzielnicę, usługę, kwotę, telefon i następne działanie: „Uzupełnij adres”, „Ustal termin” lub „Zatwierdź termin”. Rozwinięta jest jedna karta naraz (`/online?open=<numer>#request-<numer>`), więc lista godzin z 21 dni powstaje tylko dla niej. Zapis wraca do tej samej karty i tam pokazuje komunikat.

Wycena działa z samą dzielnicą. W „Miejscu wizyty” uzupełnisz adres i zmienisz dzielnicę bez utraty wyceny. Bez adresu nie można zatwierdzić terminu. Pilnuje tego formularz, serwer i baza (migracja V35).

Odrzucone zgłoszenia o termin są w archiwum. „Przywróć” zwraca je do nowych. Lista pokazuje 20 ostatnich.

## Cofnięcie V35

Starsza wersja CRM nie obsługuje zgłoszeń bez adresu. Przed jej uruchomieniem uzupełnij brakujące adresy, wykonaj kopię bazy, a potem usuń ograniczenia `online_request_address` i `online_request_address_required` oraz przywróć `NOT NULL` w kolumnie `address`. Nowa migracja nie zmienia istniejących danych.
