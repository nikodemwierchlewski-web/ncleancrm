# Etap 18: audyt wyglądu, obsługi i działania

Sprawdzone na fikcyjnych danych: ponad 30 ekranów CRM i 7 stron nclean.pl w szerokościach 320, 390, 768 i 1280 px, z automatyczną kontrolą dostępności, oraz główne ścieżki z celowymi błędami (podwójne kliknięcie, kolizja terminu, zły telefon, brak sieci). Produkcja nie została zmieniona.

## Poprawione w CRM

- **Litery w stylu 8-bit.** W kroju Pixelify litery C, Z, E, e i j czytały się jak O, 2, Є i J („NOLEAN”, „2amkniJ”). Krój „NCLEAN Pixel” zmienia tylko te litery. Buduje go `scripts/build_fonts.py`, źródła i licencje są w `scripts/fonts`.
- **Szybsze pierwsze wejście.** Oba kroje mają teraz 67 KB zamiast 473 KB. Cały ekran kalendarza: 160 KB zamiast 557 KB.
- **Jeden zapis danych.** Kwoty „250,00 zł”, daty „22.12.2026”, telefony „500 005 204”, ilości „1 szt.”. W szablonach służy do tego `#pl` (`ui/PolishText.java`). Nieczytelną wartość pokazuje bez zmian, nigdy nie przerywa strony.
- **Szukanie bez polskich znaków i w dowolnej kolejności słów.** „przykladowa” znajduje „Przykładowa”, „zrodlo anna” znajduje „Anna Źródło” (`shared/SearchText.java`). Działa też na liście klientów, w wydatkach i notatkach.
- **Czytelność.** Najmniejszy tekst ma 12 px (był 9 px). Linki w treści mają 44 px wysokości.
- **Koszty na komputerze** nie wychodzą już poza ekran.
- **Wycena** mieści usługi w zwartych wierszach. Korekta ceny pojawia się po wpisaniu ilości.
- **Karta klienta** ma cztery równe przyciski. Sekcje w Podsumowaniu mają ten sam znak + i −.
- **Zły telefon w nowym zleceniu** przenosi od razu do pola telefonu.
- **Ncleanek** nie prześwituje przez przyciski w otwartym oknie.
- **Rezerwacja online:** główny przycisk znów jest niebieski. Wcześniej wyglądał na nieaktywny.

## Poprawione na stronie

- Ciemniejszy niebieski i zielony, żeby biały tekst był czytelny. Przyciski bloga mają biały tekst.
- Opinie na telefonie bez pustego miejsca, strzałki pod opiniami zamiast na nich. „Zobacz opinię” zamiast „Czytaj więcej”.
- Zalety na telefonie w dwóch kolumnach, mniejsze odstępy między sekcjami, większe linki w stopce i pytania FAQ.
- Formularz podpowiada imię, e-mail i telefon zapisane w telefonie klienta. Pytanie w polu wiadomości mówi, co wpisać.
- Polskie daty wpisów („9 stycznia 2026” zamiast „09 Jan”), poprawione literówki.
- Nazwy dla czytników ekranu przy strzałkach opinii i mapie.

## Bez zmian, celowo

- Format daty w polach wyboru ustala telefon lub przeglądarka.
- Przypomnienie „Dokończ dzień” pokazuje się dopiero od 18:00 albo gdy wszystkie wizyty mają wynik.
- Nagłówki artykułów bloga i odstępy w tytułach podstron zgłasza automat jako drobne uwagi. Nie wpływają na obsługę.

## Sprawdzenie

| Sprawdzenie | Wynik |
| --- | --- |
| Testy CRM | 123 jednostkowe i 339 na PostgreSQL, bez błędów |
| Testy strony | 62, bez błędów |
| Scenariusze w przeglądarce z CI | 4 z 4 |
| Zapytanie ze strony do CRM, wycena, termin, źródło | bez błędów |
| Otwarcie wszystkich linków CRM | 165 adresów, bez błędów strony i JavaScript |

Migracji nie ma, najbliższa to V38. Skrypt `cms_content.py` wgra też nowy odcień zielonego w treści podstron.
