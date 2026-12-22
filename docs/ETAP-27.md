# Etap 27: zgoda na cookies i polityka prywatności

Stan: gotowe w kodzie, bez publikacji. Bez migracji, najbliższa to V39.

## Zgoda

- **Google Tag Manager wczytuje się dopiero po „Zgadzam się”.** Bez odpowiedzi i po odmowie strona nie łączy się z Google.
- Oba przyciski wyglądają tak samo. Na telefonie okno nie zasłania „Poproś o wycenę” ani „Zadzwoń”.
- Decyzję pamięta przeglądarka gościa przez 180 dni. Można ją zmienić w stopce, w „Ustawienia cookies”. Cofnięcie usuwa cookies Google z nclean.pl.
- Po zgodzie znacznik dostaje sygnały Consent Mode, których Google wymaga w Europie.
- **Mapa Google** ma przycisk „Pokaż mapę” i do kliknięcia nic nie pobiera. Film w opisie usługi używa `youtube-nocookie.com`.

Formularz, telefon, kalendarz i źródło zapytania w CRM działają tak samo bez zgody.

## Polityka prywatności

Nowa strona `/polityka-prywatnosci`, z linkiem w stopce, przy formularzu wyceny i w kalendarzu rezerwacji. Opisuje to, co strona i CRM naprawdę robią. Tekst jest w `templates/polityka-prywatnosci.html`.

Przed publikacją właściciel sprawdza w niej:

1. Nazwę administratora. Przy jednoosobowej działalności powinno tam być też imię i nazwisko właściciela.
2. Listę firm: serwer strony i poczta (OVH, Google) oraz biuro rachunkowe.
3. Okres 12 miesięcy dla starych zapytań. CRM nie usuwa ich sam, trzeba to zrobić w Ustawieniach, „Dane klientów”.

To opis działania strony, a nie porada prawna. Najlepiej, żeby przeczytał go prawnik.

## Skutki dla reklam

Google zobaczy tylko osoby, które się zgodziły, więc konwersji w Google Ads będzie mniej niż zapytań. Pełne liczby są w CRM, w „Wynikach sprzedaży”.

## Uwagi techniczne

- Nowe narzędzie śledzące dodane w GTM wymaga dopisania w polityce. Gdy zmienia się cel, trzeba zmienić nazwę klucza w `zgoda.js`, żeby zapytać od nowa.
- Treść wklejana w panelu nie jest pilnowana. Osadzony tam film lub mapa wczyta się bez pytania. `check_site.py` zgłasza to na sprawdzanych stronach.
- Test w przeglądarce: `scripts/booking-e2e/consent.py`.
