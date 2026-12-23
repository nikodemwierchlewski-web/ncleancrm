# Etap 35: prosty panel strony na telefonie

Zrobione w kodzie, bez publikacji. Bez zmian w bazie.

## Co się zmienia dla właściciela

- **Usługa to jeden krótki formularz z jednym „Zapisz”.** Dotąd nazwa, opis, film, cennik i każde zdjęcie miały osobny zapis. Po zapisaniu ekran wraca w to samo miejsce.
- **Tylko pola, które coś zmieniają.** Usługa z własną podstroną pokazuje zdjęcia i film oraz przycisk do opisu i cen. Pozostałe mają opis, kroki, pytania i cennik na miejscu.
- **Podgląd usługi** otwiera się w nowej karcie i niczego nie zapisuje.
- **Listy na telefonie.** Karty zamiast tabel uciętych z prawej, przyciski na palec, najnowszy wpis na górze. Podstrony mają wyszukiwarkę, też bez polskich liter.
- **Film z YouTube** wkleja się w każdej postaci: link, skrócony link, shorts.
- Pozycja cennika bez ceny albo pytanie bez odpowiedzi zatrzymuje zapis z wyjaśnieniem. Dotąd ginęło po cichu.
- **Logowanie** mówi, że hasło jest złe, i prowadzi od razu na ekran, który był potrzebny.
- Menu ma te same nazwy co panel: Wpisy, Usługi, Podstrony. Edytor ma polskie menu.

## Co zmienia się dla klienta

- Krzyżyk zamykania jest widoczny. W oknach „Ozonowanie” i „Sprzątanie” był biały na jasnym tle, a w galerii wpisu czarny na czarnym.
- Pola i przycisk formularza mają wygodną wysokość 44 px.
- Opis w oknie usługi nie ma już dziur między słowami.
- Zdjęcia na stronie głównej i na blogu ważą o 76 KB mniej. Gdy mniejsza kopia zdjęcia waży więcej niż oryginał, strona podaje oryginał.

## Porządki

Usunięte 23 pliki, których nic już nie używa (szablony, skrypty i style), razem ponad 5600 linii mniej. Ekrany newslettera zostają bez zmian, bo może z nich korzystać drugi serwis. O ich usunięciu decyduje właściciel.

## Sprawdzone

- 100 testów strony, w tym zapis usługi na jednorazowej bazie: jeden zły plik wycofuje wszystkie zmiany.
- Cały panel w przeglądarce telefonu na trzech kontach naraz. Zapis bez zmian zostawia bez różnic 26 z 26 podstron i 6 z 6 usług (znikają tylko spacje na końcu opisu).
- Publiczne adresy: zmieniło się tylko to, co opisano wyżej. Ekrany newslettera są takie same co do piksela.
- Rezerwacja, przejście z CRM do panelu, zgoda na cookies i źródło zapytania na nowej wersji strony z CRM.

## Niesprawdzone

- Polskie menu edytora działa na lokalnej kopii. Serwis, z którego strona pobiera edytor, jest stąd niedostępny. Gdyby nie miał polskiej wersji, menu zostanie angielskie, a reszta zadziała.
- Prawdziwa skrzynka pocztowa i serwer produkcyjny.
