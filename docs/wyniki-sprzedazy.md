# 8B.8 • Wyniki sprzedaży

Raport otworzysz przez „Dzisiaj” → „Sprzedaż” albo „Zgłoszenia” → „Wyniki sprzedaży”. Domyślny zakres to ostatnie 30 dni razem z dzisiejszym. Możesz wybrać do 366 dni włącznie.

## Zgłoszenia online

Pierwsza część odpowiada na pytanie, ile zapytań otrzymanych w danym okresie zamieniło się w zlecenia. Datą początkową jest wpływ do CMS lub kalendarza w strefie Europe/Warsaw. Po przekazaniu zapytania do wyceny CRM nadal liczy je raz, w dniu pierwszego zgłoszenia. Liczone są dane dostępne w CRM. Zaległy import z CMS może zmienić wynik.

Obie konwersje dzielą liczbę przyjętych lub wykonanych zleceń przez wszystkie zgłoszenia z okresu. Przyjęcie pozostaje w historii po anulowaniu lub usunięciu wizyty. Do wykonanych wliczają się tylko nieusunięte zlecenia oznaczone jako wykonane. Przychód obejmuje ich potwierdzone kwoty końcowe, także gdy wizytę wykonano po wybranym okresie.

Licznik oczekujących wycen wymaga statusu „Czekam na odpowiedź” i zapisanych pozycji bieżącej wyceny. CRM nie sprawdza, czy klient odczytał wiadomość lub odpowiedział poza systemem. Zamknięte zapytania bez zlecenia pozostają w mianowniku.

## Kliknięcia numeru telefonu

Liczba dotknięć numeru na nclean.pl według źródła i strony wejścia. To nie jest liczba rozmów i nie wlicza się do zgłoszeń ani odsetków. Opis w `ETAP-26.md`.

## Wykonane wizyty

Druga część ujmuje wszystkie nieusunięte wykonane wizyty według dnia usługi, także wpisane ręcznie i historyczne. Tej sumy nie dodawaj do przychodu z pierwszej części. Ta sama wizyta może wystąpić w obu częściach.

- Jedna usługa otrzymuje pełną potwierdzoną kwotę. Przy wielu usługach wszystkie ceny końcowe pozycji muszą sumować się do kwoty wizyty. W przeciwnym razie wizyta trafia do grupy „Bez podziału ceny”.
- Ranking dzielnic używa obszaru zapisanego przy zleceniu. Adres bez przypisanej dzielnicy trafia do „Bez dzielnicy”.
- Źródło klienta pochodzi z bieżącej kartoteki, a źródło zapytania ze zgłoszenia, z którego powstała wizyta. Przy akceptacji zgłoszenia możesz ustawić je dla nowego klienta. Wybór istniejącej osoby zachowuje jej źródło. Zmiana źródła w kartotece wpływa także na wcześniejsze okresy.
- Nowy klient pierwszy raz skorzystał z usługi w okresie raportu. Powracający miał wykonaną wizytę jeszcze przed początkiem okresu. Identyfikatorem jest kartoteka. Nie sumuj liczby klientów z poszczególnych usług lub dzielnic.

## Interpretacja wyniku

Przychód pomija zlecenia bez potwierdzonej ceny. Wynik po chemii jest dostępny wyłącznie dla grup z pełnymi cenami i danymi zużycia. Raport oznacza użycie norm. Źródła z policzonym wynikiem są sortowane malejąco według kwoty po chemii. Przy brakach pokazujemy dostępny przychód.

Paliwo, czas pracy, wydatki na pozyskanie klienta, utrzymanie i podatki nie są dzielone między źródła. Google ma osobne źródła dla wyszukiwarki, Map i reklam, opis w `ETAP-16.md`. Raport nie przypisuje sprzedaży do konkretnego słowa kluczowego ani nie mierzy zwrotu z SEO lub reklam.
