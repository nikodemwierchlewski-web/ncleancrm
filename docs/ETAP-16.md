# Etap 16: skąd przychodzą klienci i ile z tego jest sprzedaży

Zmiany nie zostały opublikowane.

## Dwa osobne źródła

- **Źródło klienta** w kartotece mówi, skąd ktoś pierwszy raz trafił do NClean. Nowe pozycje to „Google, wyszukiwarka”, „Mapy Google” i „Reklama Google”. Dawne wpisy „Google / Mapy” zostają jako „Google, nie wiem skąd”, bo nie wiadomo, której usługi Google dotyczyły.
- **Źródło zapytania** mówi, skąd przyszło to jedno zapytanie. Zapisuje się samo razem z pierwszą otwartą stroną nclean.pl. Stały klient może wrócić przez reklamę, a jego kartoteka się nie zmieni.

Przy zakładaniu nowej kartoteki ze zgłoszenia CRM podpowiada źródło klienta na podstawie zapytania. Można je zmienić.

## Jak strona rozpoznaje źródło

Robi to `static/js/zrodlo.js` w CMS, w tej kolejności:

| Wejście | Źródło |
| --- | --- |
| `gclid`, `gbraid`, `wbraid` albo `utm_source=google` z `utm_medium=cpc` | Reklama Google |
| `utm` z oznaczeniem `mapy`, `maps`, `gbp`, `gmb` lub `wizytowka` | Mapy Google |
| `fbclid` albo adres Facebooka lub Instagrama | Facebook / Instagram |
| Wyszukiwarka Google | Google, wyszukiwarka |
| Bing, DuckDuckGo i podobne | Inna wyszukiwarka |
| Inna strona | Inna strona lub link |
| Brak informacji | Wejście bezpośrednie |

Skrypt nie używa cookies ani pamięci przeglądarki i nie nadaje identyfikatora. Źródło przechodzi w klikniętym linku jako `_z`, od razu znika z paska adresu i jest wysyłane tylko razem z formularzem. Dopisać tę informację do polityki prywatności.

Błędne lub brakujące źródło zapisuje się jako „Nieustalone”. Nigdy nie blokuje zapytania.

## Raport „Wyniki sprzedaży”

- Zgłoszenia online według źródła, strony wejścia, usługi i formularza: liczba, przyjęte, wykonane i przychód.
- Wykonane wizyty mają podział według źródła klienta i osobno według źródła zapytania.
- Zapytanie przekazane do wyceny liczy się raz. Kolejne wersje wyceny nie zwiększają sprzedaży. Przychód to tylko potwierdzona cena wykonanej wizyty, najwyżej raz w każdym podziale.
- Gdy ktoś pisał kilka razy, raport pokazuje liczbę różnych numerów telefonu.
- Usługa w podziale zgłoszeń to ta, którą klient wybrał w zapytaniu.

## Ograniczenia

- Mapy bez oznaczonego linku w wizytówce wyglądają jak zwykła wyszukiwarka Google.
- Telefon nie niesie źródła. Od etapu 26 raport pokazuje kliknięcia numeru, ale nie łączy ich z klientem. Przy ręcznym dodawaniu zlecenia trzeba je wybrać.
- Facebook nie rozróżnia tu postów i reklam.
- Wyszukiwarka bloga, wpisanie adresu ręcznie lub nowa wizyta następnego dnia zaczynają rozpoznawanie od nowa. Zapytania sprzed wdrożenia zostają jako „Nieustalone”.
- Raport nie zna kosztu reklam ani słów kluczowych.

## Wdrożenie

1. Kopia obu baz.
2. Baza CMS: nowa kolejka z `deploy/cms-contact-outbox.sql`. Jeżeli kolejka już istnieje, wykonać tylko `ALTER TABLE` z komentarza w tym pliku. Zrobić to przed uruchomieniem nowych wersji, inaczej formularz zgłosi błąd zapisu.
3. CRM z migracją V36, potem CMS.
4. W wizytówce Google ustawić adres strony `https://nclean.pl/?utm_source=google&utm_medium=mapy`.
5. W Google Ads sprawdzić, czy automatyczne tagowanie jest włączone.

Cofnięcie: starsza wersja CRM nie zna trzech nowych źródeł klienta. Przed jej uruchomieniem wykonać kopię i `UPDATE crm_customer SET source='GOOGLE' WHERE source IN ('GOOGLE_SEO','GOOGLE_MAPS','GOOGLE_ADS')`. Podział na trzy źródła zostanie wtedy utracony. Dodane kolumny mogą zostać.

## Sprawdzone lokalnie

- Testy jednostkowe i testy bazy CRM oraz 60 testów CMS.
- `scripts/booking-e2e/origin.py`: 12 rodzajów wejść, przejście z bloga do formularza, odświeżenie strony, kalendarz, skrzynka, nowa kartoteka i raport.
- Dotychczasowy odbiór CMS + CRM na pustych bazach.
