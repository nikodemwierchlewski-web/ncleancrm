# Etap 25: cała droga klienta, strona razem z CRM

Stan: gotowe w kodzie, bez publikacji. Migracji bazy nie ma, najbliższa to V38.

Nowa strona z pełną treścią i CRM działały razem na pustych bazach, z atrapą poczty. Sprawdzone na telefonie: wejście z Google, reklamy, Map i bezpośrednie, strona dzielnicy, usługi i wpis, formularz, zapytanie w CRM, wycena, termin, wykonanie i raport sprzedaży.

## Poprawione na stronie

- **„Poproś o wycenę” prowadzi od razu do formularza.** Wcześniej strona przewijała się przez całą główną, ok. 1,5 s. Po wysłaniu od razu widać podziękowanie.
- **Zrozumiałe błędy formularza.** Przy złym telefonie pojawiał się techniczny wzór. Teraz „Podaj numer telefonu, np. 600 700 800.”, a przeglądarka podpowiada to przed wysłaniem.
- **Strona nie skacze przy wczytywaniu.** Przycisk i kalendarz z CRM mają zarezerwowane miejsce, a karuzela wpisów od razu ma właściwy rozmiar. Gdy CRM nie odpowiada, puste miejsce znika.

## Poprawione w CRM

- **Wycena zaczyna się od usług, o które pytał klient.** Reszta cennika jest niżej, pod „Pozostałe usługi”.
- **Dzielnica ze strony, od której klient zaczął**, gdy nie podał jej w wiadomości. CRM pisze, skąd ją wziął, i prosi o potwierdzenie. Wpisy bloga jej nie podpowiadają.
- **Telefon zapisany w dowolny sposób** wygląda tak samo i nie łamie się w środku. Źródło zapytania ma własny wiersz.

## Pomiar

Telefon, wolne łącze, procesor spowolniony czterokrotnie, lokalnie, jedna próba na stronę. LCP zmierzono przed poprawką skoków.

| Strona | LCP | Pobrane |
| --- | --- | --- |
| Główna | 1,3 s | 359 kB |
| Meble | 0,9 s | 174 kB |
| Dzielnica (Krzyki) | 0,8 s | 136 kB |
| Blog | 1,0 s | 376 kB |
| Wpis | 1,2 s | 199 kB |

| Przesunięcie układu (CLS) | Przed | Po |
| --- | --- | --- |
| Główna, telefon | 0,05 | 0,01 |
| Główna, komputer | 0,13 | 0,02 |
| Wejście do formularza, telefon | 0,44 | 0 |
| Wejście do formularza, komputer | 0,43 | 0 |

## Awaria CRM

Z wyłączonym CRM formularz przyjmuje zapytanie i zostawia je w kolejce na stronie. Kalendarz się wtedy nie pokazuje.
