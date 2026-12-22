# Audyt po etapach 9–10 i etap 11

Punkt startu `ad72583`. Dane fikcyjne, osobne bazy, bez poczty i bez produkcji.

## Ustalenia

| Waga | Problem i skutek | Rozwiązanie i test odbioru |
| --- | --- | --- |
| P1 | CI nie zbudowało scalonego kodu. 29 z 315 testów integracyjnych nie przechodziło, 8 było pomijanych, a cztery zestawy przeglądarki kończyły się przy logowaniu. | Testy odpowiadają nowym zasadom (blokada nakładania, logowanie do „Dzisiaj”). Testy wizyt i kolejki zawsze używają Testcontainers. |
| P1 | Pod `/crm` skrót „+ Wydatek” pobierał formularz bez prefiksu i dostawał 404. | `session.js` ładuje się przed skryptami ekranów. `browser_owner_checks.py`. |
| P1 | Przy 50 zgłoszeniach właściciel nie mógł przygotować wyceny z zapytania. | Limit dotyczy tylko klientów. `DistrictQuotePostgresIT`. |
| P1 | Wycena wymagała pełnego adresu, a dzielnicy nie dało się poprawić. | V35 i „Miejsce wizyty”. `DistrictQuotePostgresIT`, `owner.py`. |
| P2 | Po scaleniu zniknęły skróty ustaleń: piętro, winda, domofon, garaż, prąd i ciepła woda. | Przywrócone. `browser_lean_workflow_checks.py`. |
| P2 | Kartoteka miała dwa zestawy tych samych przycisków i danych. | Jeden zestaw. |
| P2 | Zapis w zgłoszeniu wracał na górę strony. Odrzuconych zgłoszeń nie było nigdzie widać. | Powrót do karty i sekcja w archiwum. |
| P2 | Test startowy CMS `contextLoads` wymaga skonfigurowanej bazy i kończy się błędem bez niej. | Pozostaje do etapu 13. `CrmBridgeTest` i pełny odbiór przechodzą. |

P0 nie znaleziono.

## Pomiar skrzynki, 50 spraw i 21 dni

Lokalnie, 390 px, procesor spowolniony czterokrotnie. To porównanie, nie pomiar serwera docelowego.

| | Przed | Po |
| --- | --- | --- |
| Rozmiar strony | 1436 kB | 35 kB (64 kB z otwartą kartą) |
| Otwarcie | ok. 4,9 s | ok. 0,5 s |
| Wysokość | 57 433 px | 10 393 px |

W „Dzisiaj” na 390 px przycisk startu przesunął się z 776 na 573 px, a „Zadzwoń” z 828 na 625 px. Oba są nad dolnym menu.

## Ograniczenia

- Dzielnicę podpowiada słownik osiedli, nie geokodowanie.
- Bufory dojazdu, przygotowania i pakowania mają domyślnie 0 min.
- Retencja zdjęć klientów, także z odrzuconych zgłoszeń, jest w etapie 17.
