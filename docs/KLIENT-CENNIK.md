# Klienci, cennik i szybkie umawianie

Na kalendarzu dodajesz zlecenie przyciskiem **+ Zlecenie**. Klientów otwierasz z głównej nawigacji; cennik znajdziesz w **Ustawienia → Cennik**. Historia zleceń klienta oraz dotychczasowa lista `/orders` pozostają dostępne.

Szczegóły planu tygodniowego, standardów chemii i prognoz: [PLAN-CENNIK-CHEMIA.md](PLAN-CENNIK-CHEMIA.md).

## Cennik

W **Cennik** można dodać kategorię lub zmienić jej nazwę. Dodając i edytując usługę, wybierasz kategorię, własną nazwę, jednostkę (np. szt., m², pakiet), kwotę do zapłaty PLN i orientacyjny czas na jednostkę. Możesz wyłączyć usługę, zachowując ją w starych zleceniach. Zmiany zapisz przyciskiem **Zapisz usługę**. Pierwszy katalog zawiera 17 przykładowych usług; przed użyciem ustaw własne ceny.

Ceny i ilości mogą mieć dwa miejsca po przecinku. Cennik podpowiada cenę; w podsumowaniu rezerwacji można wpisać uzgodnioną cenę jednostkową. Serwer waliduje tę cenę i oblicza wycenę. Zapisane zlecenie przechowuje własne nazwy, jednostki, ilości i ceny. Zmiana cennika oraz terminu lub statusu starego zlecenia nie przelicza jego kwoty. Katalog jest importowany migracją V3 tylko raz; start aplikacji nie nadpisuje zmian w panelu. Kwoty są uzgodnionymi kwotami do zapłaty, bez modułu faktur i rozliczeń VAT.

## Klienci

Kartoteka pozwala dodawać i edytować imię/nazwę, telefon, adres domyślny, notatkę i aktywność. Wyszukiwanie działa po nazwie i telefonie. Polski numer 9-cyfrowy otrzymuje +48; pozostałe numery wymagają prefiksu międzynarodowego. Numer telefonu nie jest unikalny: członkowie rodziny mogą używać jednego numeru. Rekordy nie są automatycznie łączone.

**Historia zleceń** otwiera rezerwacje danego klienta. Edycja kartoteki nie przepisuje kontaktu ani adresu wcześniejszych rezerwacji. Nieaktywnego klienta nie można wybrać przy nowym zapisie. Wersja rekordu chroni przed nadpisaniem zmian wprowadzonych w innym oknie — w razie konfliktu odśwież formularz.

## Szybkie umawianie

1. Wybierz kategorię i ilości usług. Możesz wybierać pozycje z kilku kategorii — podsumowanie i suma obejmują wszystkie wybrane usługi.
2. Wpisz imię albo telefon w jednym polu i wybierz podpowiedź klienta lub uzupełnij dane nowej osoby. Wpisany numer jest wykorzystywany ponownie, bez automatycznego łączenia kontaktów. Adres domyślny zostanie uzupełniony; możesz podać inny adres realizacji. Dla nowego klienta wpisz imię i telefon w tym samym formularzu.
3. Wybierz dzień i godzinę, następnie **Zapisz zlecenie**.

Klient tworzony podczas umawiania i zlecenie zapisują się w jednej transakcji. Ponowienie tego samego zapisu nie tworzy drugiej rezerwacji. Numer wpisany w wyszukiwarkę nie trafia do URL. Wymagane są logowanie OWNER i CSRF.

Na liście zleceń można zmienić dzień, godzinę oraz status (zaplanowane, wykonane, anulowane). Edycja pozycji już zapisanego zlecenia, rabaty, wiele adresów w kartotece i historia każdej zmiany katalogu nie należą do tego etapu. Czas w cenniku jest orientacyjną informacją; nie planuje automatycznie zakończenia ani dojazdu.

## Weryfikacja

`./mvnw clean verify` uruchamia testy MVC i PostgreSQL Testcontainers. Obejmują one migracje, uprawnienia/CSRF, zapis klienta i zlecenia, brak duplikatu przy ponowieniu, zachowanie historycznej wyceny i kontaktu po zmianach oraz po restarcie aplikacji. Baza testowa jest odizolowana; nie używa danych produkcji.

## Ustalenia wizyty

- Po wybraniu klienta formularz pokazuje notatkę z jego ostatniej nieanulowanej i nieusuniętej wizyty, z datą i adresem. Do nowego zlecenia trafia tylko po kliknięciu „Dodaj do notatki wizyty”.
- Szybkie przyciski: parter, piętro, winda, brak windy, domofon, parking, garaż, prąd i ciepła woda. „Piętro…” i „Domofon…” czekają na dopisanie numeru.
- Na ekranie Dzisiaj ustalenia widać na karcie najbliższej wizyty. Dłuższy tekst jest skracany, a całość jest w szczegółach zlecenia.

## Ten sam numer telefonu

- Gdy numer nowego klienta już jest w bazie, formularz pyta „Czy to ta osoba?”, także przy zapisie. Wybór osoby podpina zlecenie pod jej kartotekę i zachowuje wpisany adres oraz notatkę.
- „To inna osoba” pozwala świadomie zapisać drugą kartotekę z tym samym numerem.
- Gdy sprawdzenie się nie uda, zapis działa dalej. Wpisy z trybu historii nie tworzą kartoteki, więc nie są sprawdzane.
- Istniejących podwójnych kartotek program nie łączy.

## Szybkie dodawanie zlecenia

- Zakładka „Najczęstsze” pokazuje do 6 usług najczęściej rezerwowanych w ostatnim roku. Bez historii formularz otwiera się na pierwszej kategorii.
- Godzinę od 8 do 19 wybiera się jednym dotknięciem. Zajęte godziny są oznaczone i opisane, ale nie są zablokowane.
- Adres i termin są przed notatką. Tryb „Wpisuję dawną realizację” jest na końcu formularza.

## Standard chemii prosto z wizyty

Gdy usługa nie ma standardu chemii, przy kończeniu wizyty można zaznaczyć „Zapamiętaj jako standard” obok wpisanych ilości albo „nie użyto chemii”. Ilość jest przeliczana na jedną jednostkę usługi. Nowe zlecenia przyjmą ten standard jako szacunek. Zlecenia już zapisane się nie zmieniają, a istniejącego standardu ta opcja nie nadpisze: zmienisz go w cenniku.
