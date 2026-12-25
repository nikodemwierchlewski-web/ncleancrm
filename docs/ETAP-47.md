# Etap 47: mycie auta z ceną, zdjęciami i sealantem

Stan: gotowe w kodzie, bez publikacji. Migracja V43, najbliższa wolna to V44.

## Co potwierdził właściciel 25.12.2026

- Mycie auta z zewnątrz: 150–250 zł, około godziny.
- W cenie: sealant ceramiczny na 3 miesiące oraz nabłyszczenie opon i felg.
- Myje auta średnio zabrudzone, bo pracuje bez węża.
- Przysłał 20 zdjęć umytych aut.
- Szampon: Optimum No Rinse, najwyżej do aut średnio zabrudzonych.
- Myje tylko, gdy na dworze jest powyżej 15°C. Auto stoi w cieniu, żeby chemia nie zaschła.
- Mycie ma być na stronie głównej za reflektorami, a wszystkie kafelki i zdjęcia tej samej wielkości.

To zastępuje zapisy z etapu 46: „cena nieznana”, „90 minut to szacunek” i „strona mycia nie ma zdjęć”.

## Strona

- Strona mycia pokazuje na pierwszym ekranie cenę, czas, sealant i dojazd. Dalej jest 6 zdjęć, cennik, kroki i pytania o czas, sealant i bardzo brudne auto.
- Sealant jest opisany jako ochrona na około 3 miesiące. Strona mówi wprost, że to nie powłoka na lata i nie chroni przed rysami.
- Na stronie głównej mycie jest zaraz za reflektorami. Wszystkie kafelki powstają z jednego szablonu i mają ten sam rozmiar: 2 w rzędzie na telefonie, 4 na komputerze. Ostatnie pole prowadzi do cennika.
- Każdy kafelek pokazuje do 3 cen z góry strony usługi. Cena materaca zniknęła przez to z kafelka mebli, jest w cenniku i na stronach.
- Warunki, czyli powyżej 15°C, cień i średnie zabrudzenie, są na pierwszym ekranie, w cenniku, krokach i pytaniach.
- Wyszukiwarki dostają cenę od 150 zł w danych strony. Opis w Google też ma cenę.
- Wycena i kalendarz pokazują „od 150 zł”, dokładną kwotę właściciel podaje po zdjęciu.

## Czy mycie bezwodne rysuje lakier

Strona nie pisze, że to udowodnione, bo takiego dowodu nie ma. Pokazuje cztery źródła, wszystkie przeczytane w oryginale 25.12.2026:

| Źródło | Co z niego wynika | Czego nie mówi |
| --- | --- | --- |
| [Feng i in., Progress in Organic Coatings, 2018](https://pmc.ncbi.nlm.nih.gov/articles/PMC7539636/) | Żeby odtworzyć rysy z myjni (ISO 20566), używa się wody z kwarcem 1,5 g/l i szczotki | Nie bada mycia bez spłukiwania |
| [Woźniak i Gryta, ZUT w Szczecinie, 2024](https://pmc.ncbi.nlm.nih.gov/articles/PMC11547185/) | 8 dni mycia płynem nie dodało rys, robiło je tarcie papierem | Nie bada tego szamponu |
| [The Autopian, 2022](https://www.theautopian.com/if-you-cant-use-a-hose-but-still-want-to-hand-wash-your-car-optimum-no-rinse-is-pretty-awesome-stuff/) | Optimum No Rinse przy dobrej technice nie powinien rysować, do mocnego brudu się nie nadaje | Wersja Wash & Shine, jedno mycie, bez pomiaru |
| [Waxit Auto Spa, 2022](https://www.waxitautospa.com/en/blog/test-optimum-no-rinse-onr) | Po myciu Optimum No Rinse nie widać nowych rys | Wersja Wash & Shine, studio ją sprzedaje, bez pomiaru |

Właściciel używa wersji Wash & Wax. Niezależnego testu rys dla niej nie ma, są tylko opinie z forów i materiały sprzedawców. Strona mówi o tym wprost.

Są też głosy przeciwne, znane tylko z opisów w wyszukiwarce. Użytkownik forum VWvortex po roku mycia tym szamponem miał kilka drobnych rys. Myjnie automatyczne powołują się na badanie z Monachium, w którym ręczne mycie rysowało bardziej niż automat. Dlatego strona nie obiecuje braku rys przy każdym brudzie i nie twierdzi, że mycie ręczne jest lepsze od myjni.

## Biodegradowalność szamponu

- Właściciel potwierdził 25.12.2026: używa wersji **Wash & Wax**.
- [Karta charakterystyki Wash & Wax](https://cleanlab.de/WebRoot/Sage2/Shops/ASVHandelsvertretung/MediaGallery/SDB_Optimum/Optimum_No_Rinse_Wash__Wax.PDF) (2014): wosk carnauba 1–5%, składniki w większości biodegradowalne, w co najmniej 90% w 28 dni.
- Karta charakterystyki Wash & Shine (2020): trwałość i rozkład „inconclusive technical data”, czyli brak wyniku.
- Sprzedawcy piszą „biodegradowalny” przy obu wersjach, ale nie podają badań.

Strona podaje tylko wynik Wash & Wax, z nazwą wersji i linkiem do karty. Samo hasło „biodegradowalny” bez dowodu to ryzyko: według omówień prawnych dyrektywa UE 2024/825 zalicza je do ogólnych haseł ekologicznych, a UOKiK może karać za wprowadzanie w błąd.

## Zdjęcia

Zdjęć aut klientów nie ma w repozytorium. Właściciel ma paczkę `zdjecia-mycia.zip` z 6 plikami. Trzeba ją rozpakować do katalogu zdjęć strony przed `cms_content.py photos`. Bez niej polecenie się zatrzyma, wypisze brakujące pliki i niczego nie skopiuje.

- Tablice rejestracyjne i naklejki są zamazane na stałe, zdjęcia mają opis i autora w EXIF. Lakieru i otoczenia nikt nie poprawiał.
- Pominięte są ujęcia z garażu i hali, bo przeczą dojazdowi do klienta, zdjęcie z wężem ogrodowym w tle, wnętrze bagażnika i podobne ujęcia tych samych aut.

## CRM

V43 ustawia „Mycie samochodu z zewnątrz”: 150 zł, 60 minut, przypomnienie po 3 miesiącach, czyli gdy kończy się sealant. Tylko gdy nikt tej usługi nie zmieniał. Przy samym myciu za 150 zł nie ma rabatu 10%, bo to minimalne zamówienie.

Kalendarz i formularz rezerwacji pokazują przy myciu warunek: powyżej 15°C, cień, najwyżej średnie zabrudzenie. Terminów zimą nie blokują, właściciel i tak potwierdza każdą wizytę. Tekst jest w `PickedServices.CONDITIONS`.

Właściciel potwierdził 25.12.2026, że wszystkie ponad 100 opinii w Google to 5★. Napis na stronie zostaje.

## Czego nie wiadomo

- Cena suszenia mebli i tapicerki auta dmuchawą. Strona pisze: dodatkowo płatne, kwota w wycenie.
- Czy sealant dobrze trzyma się lakieru po szamponie z woskiem. Producenci powłok radzą nakładać je na lakier bez wosku. Od tego zależą obiecane 3 miesiące.
- Od czego dokładnie zależy kwota między 150 a 250 zł. Strona pisze o wielkości i zabrudzeniu auta. To założenie.
- Gdzie wolno myć auto. Właściciel powinien sprawdzić regulamin Wrocławia.

## Wdrożenie

Jak w `deploy/PUBLIKACJA.md`: najpierw CRM, potem strona, paczka zdjęć i treść. Teksty do wizytówki Google są w `docs/seo/WIZYTOWKA-GOOGLE.md`.
