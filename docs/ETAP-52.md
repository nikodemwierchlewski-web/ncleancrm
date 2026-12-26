# Etap 52: porządek w kodzie i szybkość

Stan: gotowe w kodzie, bez publikacji. Bez migracji bazy, następna wolna to V46. Dla klienta i właściciela nic nie zmienia się w wyglądzie, cenach ani działaniu.

Pytanie właściciela: czy w kodzie jest „spaghetti”? Odpowiedź po pomiarze: podział na moduły był dobry i pilnują go testy, ale wewnątrz modułów było kilkadziesiąt metod-ścian i wiersze po kilkaset znaków.

## Kod przed i po

Ta sama miara (`lizard`, `jscpd`) na obu wersjach, CRM i strona razem.

| Co | Przed | Po |
| --- | --- | --- |
| Najbardziej splątana metoda, liczba rozgałęzień | 75 | 33 |
| Metody powyżej 15 rozgałęzień | 50 | 21 |
| Metody powyżej 20 rozgałęzień | 28 | 3 |
| Metody z ponad 7 parametrami | 36 | 21 |
| Wiersze Javy dłuższe niż 200 znaków | 493 | 13 |
| Wiersze skryptów dłuższe niż 200 znaków | 193 | 1 |
| Powtórzone fragmenty | 1,64% | 1,01% |

- Najpierw osobny commit z samym formatowaniem. Z 248 skompilowanych klas 227 wyszło identycznych co do bajtu, a 21 różni się tylko odstępami w SQL.
- Potem podział: zakup paliwa, rezerwacja, zapis kosztu i notatki, podsumowanie, zamknięcie dnia, zakończenie wizyty, wygląd podstron. Nowe klasy mają po jednym zadaniu, na przykład `BookingRecords`, `SummaryCalculator`, `RequestInbox`, `PageCards`.
- Skrypty CRM są zapisane czytelnie i rozdzielone na małe funkcje. Kontrola drzewa składni potwierdziła, że samo formatowanie nic nie zmieniło.
- Usunięte: metody używane tylko przez testy i 236 selektorów CSS po dawnych ekranach (13,7 KB).

## Szybkość

CRM mierzony na danych jak po trzech latach pracy, stara i nowa wersja na zmianę na tej samej maszynie. Ekrany spoza tabeli zmieniły się w granicach szumu, ±9%.

| Ekran | Przed | Po |
| --- | --- | --- |
| CRM: Zlecenia | 61 ms | 28 ms |
| CRM: Sprzęt | 17 ms, 45 zapytań | 13 ms, 13 zapytań |
| Strona główna | 45 ms, 50 zapytań | 38 ms, 28 zapytań |
| Cennik | 19 ms | 15 ms |
| Strona usługi | 16 ms | 12 ms |
| Strona dzielnicy | 21 ms, 19 zapytań | 16 ms, 14 zapytań |
| Mapa strony | 13 ms | 6 ms |

To czas samego serwera. Klient odczuje głównie sieć i zdjęcia, więc zysk na stronie jest mały. Większy zapas jest przy wielu wejściach naraz.

Przyczyna na stronie: stopka na każdej podstronie wczytywała z bazy całą treść wszystkich podstron, żeby pokazać same tytuły. Listy kategorii, cech i zdjęć każdej usługi były osobnymi zapytaniami.

## Logo jako wektor

`logo.svg` narysowane od nowa z wymiarów starego pliku, kształt i kolory bez zmian. Klient pobiera 1,2 KB zamiast 7,6 KB, a znak jest ostry na każdym ekranie. Style nie muszą już ucinać pustych marginesów obrazka. `logo.webp` zostaje w CMS, bo używa go działająca dziś strona. Podgląd linku na Facebooku nadal bierze `logoM.webp`, bo SVG tam nie działa.

## Ikony z domkiem

Zamiast napisu „Nclean” i liter „NC” jest domek z logo: na stronie na niebieskim tle, w CRM na ciemnym, żeby nie myliły się na telefonie. Do karty przeglądarki domek jest większy i grubszy.

- Strona podaje ikonę 48 px i SVG. Wcześniej największa miała 32 px, a wyszukiwarka woli co najmniej 48.
- Ikona CRM ma wersję `maskable`, więc Android wypełnia nią całe kółko.
- Formularz rezerwacji, który otwiera klient, ma ikonę strony, a nie CRM.
- Google wymienia ikonę w wynikach samo, zwykle po kilku dniach lub tygodniach od publikacji. Na telefonie właściciela nowa ikona CRM może wymagać usunięcia skrótu i dodania go od nowa.

## Jak sprawdzono

- CRM: 443 testy, w tym na prawdziwym PostgreSQL. Strona: 212 testów, w tym nowy test kolejności „innych wpisów”.
- CRM w przeglądarce: 11 zestawów, tych samych co w CI, od logowania po rozliczenie wizyty. Bez błędów skryptów.
- CRM: 32 ekrany w dwóch szerokościach (390 i 1280 px), stara i nowa wersja na tych samych danych. Obrazy zgodne punkt po punkcie. Wyjątek: w pojedynczym przebiegu kilka punktów na krawędzi przycisku menu różni się o 1 stopień na 255, za każdym razem na innym ekranie. To zaokrąglenie przeglądarki.
- Strona: 55 adresów porównanych co do znaku z wersją sprzed etapu, bez różnic. Wcześniej tak samo porównano 930 wyników klas odpowiedzialnych za wygląd.

## Co zostawiono i dlaczego

- `ImageOrientation.read` (33) czyta zapis binarny zdjęcia krok po kroku. Podział utrudniłby porównanie ze specyfikacją.
- Pozostałe metody z 16–22 rozgałęzieniami to listy prostych sprawdzeń formularza, czytane z góry na dół.
- Zdjęć i czcionki strony, których nowa wersja nie używa (około 1,2 MB), nie usunięto. Korzysta z nich działająca dziś strona, a klienci nowej ich nie pobierają.
- CRM i strona mają kilka podobnych plików. To dwa osobne programy, wspólna biblioteka byłaby większym kłopotem niż powtórzenie.
- Ustawienia usług w CRM otwierają się w około 74 ms. Ten ekran służy do rzadkich zmian.
- Wiele wyników w CRM to nadal mapy zamiast typów. To dług opisany w [ARCHITECTURE.md](architecture/ARCHITECTURE.md), do spłacania przy zmianie danego ekranu.
