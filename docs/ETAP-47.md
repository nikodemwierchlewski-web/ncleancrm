# Etap 47: mycie auta z ceną, zdjęciami i sealantem

Stan: gotowe w kodzie, bez publikacji. Migracja V43, najbliższa wolna to V44.

## Co potwierdził właściciel 25.12.2026

- Mycie auta z zewnątrz: 150–250 zł, około godziny.
- W cenie: sealant ceramiczny na 3 miesiące oraz nabłyszczenie opon i felg.
- Myje auta średnio zabrudzone, bo pracuje bez węża.
- Przysłał 20 zdjęć umytych aut.

To zastępuje zapisy z etapu 46: „cena nieznana”, „90 minut to szacunek” i „strona mycia nie ma zdjęć”.

## Strona

- Strona mycia pokazuje na pierwszym ekranie cenę, czas, sealant i dojazd. Dalej jest 6 zdjęć, cennik, kroki i pytania o czas, sealant i bardzo brudne auto.
- Sealant jest opisany jako ochrona na około 3 miesiące. Strona mówi wprost, że to nie powłoka na lata i nie chroni przed rysami.
- Kafelek na stronie głównej ma zdjęcie i cenę. Cena jest brana z cennika strony mycia, więc wystarczy zmienić ją tam. Bez pliku zdjęcia zostaje ikona.
- Wyszukiwarki dostają cenę od 150 zł w danych strony. Opis w Google też ma cenę.
- Wycena i kalendarz pokazują „od 150 zł”, dokładną kwotę właściciel podaje po zdjęciu.

## Zdjęcia

Zdjęć aut klientów nie ma w repozytorium. Właściciel ma paczkę `zdjecia-mycia.zip` z 6 plikami. Trzeba ją rozpakować do katalogu zdjęć strony przed `cms_content.py photos`. Bez niej polecenie się zatrzyma, wypisze brakujące pliki i niczego nie skopiuje.

- Tablice rejestracyjne i naklejki są zamazane na stałe, zdjęcia mają opis i autora w EXIF. Lakieru i otoczenia nikt nie poprawiał.
- Pominięte są ujęcia z garażu i hali, bo przeczą dojazdowi do klienta, zdjęcie z wężem ogrodowym w tle, wnętrze bagażnika i podobne ujęcia tych samych aut.

## CRM

V43 ustawia „Mycie samochodu z zewnątrz”: 150 zł, 60 minut, przypomnienie po 3 miesiącach, czyli gdy kończy się sealant. Tylko gdy nikt tej usługi nie zmieniał. Przy samym myciu za 150 zł nie ma rabatu 10%, bo to minimalne zamówienie.

## Czego nie wiadomo

- Cena suszenia.
- Czy wszystkie ponad 100 opinii w Google to 5★.
- Od czego dokładnie zależy kwota między 150 a 250 zł. Strona pisze o wielkości i zabrudzeniu auta. To założenie.
- Gdzie wolno myć auto. Właściciel powinien sprawdzić regulamin Wrocławia.

## Wdrożenie

Jak w `deploy/PUBLIKACJA.md`: najpierw CRM, potem strona, paczka zdjęć i treść. Teksty do wizytówki Google są w `docs/seo/WIZYTOWKA-GOOGLE.md`.
