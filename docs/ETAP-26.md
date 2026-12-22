# Etap 26: telefony ze strony

Stan: gotowe w kodzie, bez publikacji. Migracja V38 dodaje jedną nową tabelę, najbliższa wolna to V39.

CRM liczył tylko formularze i rezerwacje. Nie było widać, które strony i reklamy skłaniają do dzwonienia.

## Co doszło

- **„Wyniki sprzedaży” pokazują kliknięcia numeru telefonu** według źródła (wyszukiwarka, reklama, Mapy) i strony wejścia.
- **Najwyżej jedno kliknięcie na otwartą stronę**, także po jej odświeżeniu. Kliknięcia właściciela zalogowanego do CRM się nie liczą.
- **Bez danych klienta.** Zapisuje się tylko dzienna suma dla źródła i strony. Bez cookies, adresu IP i identyfikatora.
- **Limity:** 200 różnych stron na dzień i 500 kliknięć na pozycję, żeby nikt nie zapchał bazy. Ruch ogranicza też proxy.

## Czego liczba nie mówi

Kliknięcie to nie rozmowa. Kto przepisze numer z ekranu komputera albo zadzwoni prosto z wizytówki Google, nie jest policzony. Gdy CRM akurat nie działa, kliknięcie przepada, a samo dzwonienie działa normalnie.

Zlecenie wpisane po telefonie nadal wymaga ręcznego wyboru źródła klienta.

## Zdarzenia dla Google Ads

Strona zgłasza je do Google Tag Managera (`dataLayer`), bez danych klienta:

| Zdarzenie | Kiedy |
| --- | --- |
| `nclean_telefon` | dotknięcie numeru telefonu |
| `nclean_zapytanie` | formularz przyjęty, tuż po podziękowaniu |

Kontener GTM sprawdzony 22.12.2026: ma tylko podstawowy znacznik Google Ads, bez reguł kliknięć i bez konwersji. Zmiany przycisków na nowej stronie niczego w nim nie psują.

Samo zgłoszenie niczego nie zmienia w reklamach. Po publikacji osoba prowadząca GTM dodaje dwie reguły „Zdarzenie niestandardowe” i podpina do nich konwersje. Wcześniej sprawdza na koncie Google Ads, czy podobne konwersje już tam nie działają, żeby nie liczyć tego samego dwa razy.

Rezerwacja przez kalendarz kończy się na stronie CRM, gdzie GTM celowo nie ma. Widać ją w „Wynikach sprzedaży”, ale nie w Google Ads.

## Wdrożenie

1. CRM z migracją V38 przed nową stroną.
2. W konfiguracji nginx nowy blok `/crm/rezerwacja/telefon` z `deploy/nginx-crm-path.locations.conf.example`.
3. W polityce prywatności dopisać, że strona liczy kliknięcia numeru bez danych osoby.
