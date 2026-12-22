# Etap 33: aktualne biblioteki CRM i strony

Zrobione w kodzie, bez publikacji. Bez nowej migracji i bez zmian w wyglądzie.

## Co się zmieniło

- **Strona** przechodzi na Spring Boot 3.5.16, tę samą linię co CRM. Nowsze są też biblioteki do zdjęć, Excela i czyszczenia treści. Trzy nieużywane biblioteki zostały usunięte.
- **CRM** dostał drobne poprawki: Jackson 2.21.10, Tomcat 10.1.63 i Thymeleaf 3.1.8.
- **Skan znanych luk obejmuje teraz także stronę.** Dotąd sprawdzał tylko CRM. Nowa luka zatrzymuje automatyczne sprawdzenie, dopóki nie trafi do niej poprawka.
- Nowy serwer przyjmował najwyżej 50 zdjęć i pól w jednym formularzu, a większą galerię odrzucał bez komunikatu. Limit wynosi teraz 150.

## Wyjątki w skanie

Zostają te same trzy wpisy w `config/dependency-applicability.json`, ważne do 24 stycznia 2027. Darmowej poprawki dla Spring 6.2 nadal nie ma. Każda z tych luk wymaga funkcji, której nie używa ani CRM, ani strona. Skan pilnuje obu kodów i zatrzyma się, gdy taka funkcja się pojawi.

## Sprawdzone

- Nowa wersja strony startuje na bazie utworzonej przez starą, z włączoną kontrolą struktury. Baza się nie zmienia, więc powrót do starej wersji to sama podmiana obrazu.
- Porównanie starej i nowej wersji na tej samej bazie: 94 publiczne adresy (status, nagłówki, treść), 26 ekranów panelu i 17 zapisów w panelu. Bez różnic.
- 75 testów strony, testy przeglądarkowe zapytania, rezerwacji, źródła i zgody na cookies.
- Wszystkie testy CRM na PostgreSQL i cztery zestawy przeglądarkowe.

## Niesprawdzone

- Wysyłka przez prawdziwą pocztę. Testy używają atrapy.
- Działanie na serwerze produkcyjnym.
