# Etap 23: strona główna

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

## Układ

Nagłówek z wyceną i telefonem, usługi z cenami, opinie, „Jak to działa”, „Dlaczego my”, sprzątanie domów i firm, wpisy, formularz, dojazd z mapą.

- **Usługi z cenami:** meble, auta, dywany i reflektory pokazują ceny ze swoich stron i prowadzą prosto do nich. Sprzątanie i ozonowanie nadal otwierają się w oknie.
- **Gdy strony usługi nie ma w panelu**, kafelek otwiera okno jak dawniej.
- **Sekcja „Najczęściej wybierane”** z panelu pokazuje się tylko wtedy, gdy na kafelkach nie ma cen.
- **Dawne linki** `/#czyszczenie-samochodów` i podobne przenoszą na stronę usługi.
- **Formularz:** lista usług zamiast „Oferta indywidualna / dla firm / inne”. Wybrana usługa trafia do CRM razem z zapytaniem.
- **Usunięte:** ukryte nagłówki z frazami, powtórzone opisy i akapit o frazach, z których trafiają klienci.

## Realizacje na stronach usług

Zdjęcia i link do filmu z okien usług są teraz na stronach tych usług. Nadal dodaje się je w panelu, w „Usługi”. Brakujące pliki są pomijane.

## Szybkość

Kod strony głównej zmalał z ok. 990 KB do ok. 130 KB. Wcześniej każde zdjęcie w oknie usługi niosło listę wszystkich pozostałych.

## Naprawione błędy

- Po etapie 22 strona główna urywała się przy karuzeli wpisów, jeśli wpis miał zdjęcie.
- Strona dzielnicy bez wstępu mogła się urwać za ramką z cenami (etap 21).

`check_site.py` sprawdza teraz, czy każda strona wczytuje się do końca, a próba publikacji ma wpisy ze zdjęciami i usługi z panelu.

## Po publikacji

Cztery kafelki usług to teraz zwykłe linki, a nie przyciski okna. W GTM nie ma reguł, które by od nich zależały (sprawdzone w etapie 26).
