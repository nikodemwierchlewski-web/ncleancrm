# Etap 46: w pełni mobilni, mycie auta, okolice Wrocławia i nowe ceny

Stan: gotowe w kodzie, bez publikacji. Migracja V42, najbliższa wolna to V43.

## Co potwierdził właściciel 25.12.2026

- Prąd i woda: do auta i reflektorów zawsze własne. W domu wystarczy gniazdko i ciepła woda, a gdy ich nie ma, przywozi własne.
- Mycie auta z zewnątrz bez spłukiwania (No Rinse), około 10 litrów wody. Cena nieznana, więc wszędzie jest „do wyceny”.
- Narożnik 3-osobowy od 250 zł, duży od 300 zł, w kształcie U od 350 zł. Minimalne zamówienie 150 zł.
- Impregnacja +70% ceny prania. Suszenie dmuchawą dodatkowo płatne, kwota nieznana.
- Polisa OC, faktury, BLIK, bez kart. WhatsApp na 696 857 244.
- Dojazd we Wrocławiu gratis. Poza miastem koszt jest w wycenie. Obszar: okolice Muchoboru aż po Ślężę.

## Pozycjonowanie

- **Mycie auta**: nowa strona `/wroclaw/mobilne-mycie-samochodu-wroclaw`. Celuje w „mobilna myjnia Wrocław” i „mycie auta z dojazdem”. NCLEAN nie miał na to żadnej strony.
- **Okolice**: nowa strona `/wroclaw/pranie-tapicerki-okolice-wroclawia`: Smolec, Kąty Wrocławskie, Bielany, Kobierzyce, Sobótka i sąsiednie miejscowości. Jedna strona z treścią, a nie kilkanaście prawie takich samych, bo takie Google traktuje jak spam.
- **Auta**: wrócił tytuł z żywej strony „bez prądu i wody” i „mobilne czyszczenie wnętrza” w nagłówku. Strona z tym tytułem była pierwsza w użytej wyszukiwarce. To nie to samo co polski Google, pewność da Search Console.
- **Wyróżnik** „własny prąd i woda” jest na pierwszym ekranie strony głównej i aut, w sekcji „Dlaczego my? Jesteśmy w pełni mobilni”, w pytaniach usług i osiedli. Zniknęły prośby o gniazdko do auta z 8 stron osiedli.
- **Dane dla wyszukiwarek**: ceny „od” z cennika każdej usługi, obszar działania z miejscowościami, BLIK.
- Do nowych stron prowadzą menu, karty na stronie głównej, stopka i strony usług. Gdy ich treść zostanie cofnięta, adresy przekierowują tymczasowo (302) na auta i na listę dzielnic.

`seo_guard.py` względem żywej strony: 0 błędów na stronie głównej, usługach, cenniku i osiedlach. Błędy przy wpisach na blogu wynikają z próbnej bazy, która nie ma ich prawdziwej treści.

## Sprzedaż

- Okno wyceny, cennik i kalendarz nie pokazują sumy niższej niż 150 zł. Zachęcają, żeby coś dołożyć.
- Przy zamówieniu do 150 zł kalendarz nie obiecuje rabatu 10%, bo klient i tak płaci minimum.
- Po wysłaniu zapytania klient może od razu wysłać zdjęcie przez WhatsApp.

## CRM

- V42 zmienia ceny trzech narożników tylko wtedy, gdy nikt ich nie ruszał (120, 160 i 180 zł). Dodaje kategorię „Mycie samochodów” i usługę „Mycie samochodu z zewnątrz” bez ceny, 90 minut. **Czas to szacunek**, popraw go w Ustawieniach.
- W zgłoszeniach pojawia się „Poniżej minimum 150 zł. Dolicz … albo zaproponuj coś jeszcze”. Gdy właściciel sam wpisze cenę, CRM jej nie podważa.
- Kwota minimum jest w trzech miejscach: `Offer.MINIMUM` (CRM), `LEAST` w `wycena.js` i w tekstach strony. Zmiana wymaga poprawienia wszystkich.

## Czego nie wiadomo

- Cena i czas mycia auta, cena suszenia.
- Czy wszystkie ponad 100 opinii w Google to 5★. Tak mówi napis na stronie.
- Gdzie wolno myć auto. Regulaminy miast ograniczają mycie poza myjniami. Strona nie udziela porad prawnych, prosi tylko o zgodę zarządcy parkingu. Właściciel powinien sprawdzić obecny regulamin Wrocławia.
- Strona mycia nie ma zdjęć, bo nie ma żadnych z tej usługi.

## Wdrożenie

Jak w `deploy/PUBLIKACJA.md`: najpierw CRM, potem strona i treść. Po publikacji poproś w Search Console o zindeksowanie trzech nowych stron. Wizytówka Google ma nowe teksty w `docs/seo/WIZYTOWKA-GOOGLE.md`, obszar działania można zmienić od razu.
