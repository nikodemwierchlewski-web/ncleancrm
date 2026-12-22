# Etap 32: wynik firmy sprawdzony na przykładzie

Zrobione w kodzie, bez publikacji. Bez nowej migracji. Sposób liczenia wyniku się nie zmienił.

## Co się zmieniło

- **Zamiast ogólnego „Wynik niepełny” widać, czego brakuje**, z przyciskiem do właściwego miejsca. Na przykład: „Koszty stałe do potwierdzenia · grudzień 2026 → Potwierdź”. Tak samo na ekranach Dzisiaj, Zamknij dzień i Podsumowanie.
- **Szacunek nie jest już brakiem.** Gdy chemia pochodzi ze standardu, a reszta jest uzupełniona, ekran pokazuje „Dane kompletne, chemia według standardu”.
- **Nowy miesiąc podpowiada koszty stałe z ostatniego miesiąca.** Wystarczy sprawdzić kwoty i zapisać. Do wyniku wchodzą dopiero po zapisie.
- Formularz kosztów miesięcznych jest na telefonie o około jedną trzecią krótszy.

## Przykład do sprawdzenia na kartce

Miesiąc ma 30 dni. Telefon kosztuje 60 zł, a reklama 300 zł miesięcznie, więc na każdy dzień przypada 2 + 10 = 12 zł.

| Dzień | Co się wydarzyło | Rachunek | Wynik |
| --- | --- | --- | --- |
| Wtorek | Usługa 300 zł, chemia 12,50 zł, ulotki 40 zł. Zakup odkurzacza 1000 zł i zapasu chemii 150 zł | 300 − 12,50 − 40 − 12 | **235,50 zł** |
| Środa | Tankowanie 200 zł | 0 − 200 − 12 | **−212,00 zł** |
| Czwartek | Usługa 250 zł bez chemii, serwis sprzętu 80 zł | 250 − 80 − 12 | **158,00 zł** |
| Piątek | Wizyta tylko zaplanowana | 0 − 12 | **−12,00 zł** |
| Cały tydzień | Poniedziałek i weekend po −12 zł | 235,50 − 212 + 158 − 4 × 12 | **133,50 zł** |
| Cały miesiąc | Do tego usługa 400 zł z chemią za 20 zł | 950 − 32,50 − 200 − 340 − 60 − 80 | **237,50 zł** |

Czego nie widać w wyniku:

- **Odkurzacz za 1000 zł** to inwestycja. Jest w Kosztach, poza wynikiem.
- **Zapas chemii za 150 zł.** Kosztem jest dopiero chemia zużyta w zleceniu.
- **Rachunek za telefon 60 zł** oznaczony jako ujęty miesięcznie. Ta kwota jest już w kosztach stałych.
- **Wizyty zaplanowane i anulowane.**

Wynik jest przed podatkami.

## Sprawdzone

- Ten przykład jest testem na prawdziwym PostgreSQL. Dzień, tydzień i miesiąc dają te same kwoty na ekranach Dzisiaj, Zamknij dzień, Podsumowanie i Koszty.
- Każdy przycisk przy brakach otwiera istniejący ekran.
- Ekrany o szerokości 360, 390, 768 i 1440 px.

## Ograniczenie

Zakończonego miesiąca nie da się już potwierdzić. Tak działało to wcześniej i zostaje. Jeśli koszty stałe nie zostaną zapisane do końca miesiąca, jego wynik zostanie oznaczony jako niepełny.
