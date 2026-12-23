# Etap 33: aktualne biblioteki CRM i strony

Zrobione w kodzie, bez publikacji. Bez nowej migracji i bez zmian w wyglądzie.

## Co się zmieniło

- **Strona** przechodzi na Spring Boot 3.5.16, tę samą linię co CRM. Nowsze są też biblioteki do zdjęć, Excela i czyszczenia treści. Trzy nieużywane biblioteki zostały usunięte.
- **CRM** dostał drobne poprawki: Jackson 2.21.10, Tomcat 10.1.63 i Thymeleaf 3.1.8.
- **Skan znanych luk obejmuje teraz także stronę.** Dotąd sprawdzał tylko CRM. Nowa luka zatrzymuje automatyczne sprawdzenie, dopóki nie trafi do niej poprawka.
- Nowy serwer przyjmował najwyżej 50 zdjęć i pól w jednym formularzu, a większą galerię odrzucał bez komunikatu. Limit wynosi teraz 150.

## Wyjątki w skanie

**Nieaktualne od przejścia na [Spring Boot 4](SPRING-BOOT-4.md): lista wyjątków jest pusta.** Dotyczy wydań do TEST.10.

W `config/dependency-applicability.json` były wyjątki dla siedmiu luk, ważne do 24 stycznia 2027. Dwie ostatnie trafiły do bazy 23 grudnia wieczorem i zatrzymały automatyczne sprawdzenie. Poprawki dla naszej linii Spring są już tylko płatne. Darmowe są dopiero w Spring Boot 4.

| Luka | Kiedy grozi | U nas |
| --- | --- | --- |
| CVE-2026-47889 | aplikacja WebFlux na serwerze Jetty 12 | CRM i strona działają na Tomcacie, bez WebFlux |
| CVE-2026-59414 | reguły dostępu zbudowane przez `PathRequest` lub `EndpointRequest` | obie aplikacje mają adresy wypisane wprost |
| CVE-2026-59276 | logowanie HTTP Digest, hasła liczone przez Password4j, serwer OAuth2 w pamięci albo `KeyBasedPersistenceTokenService` | logowanie formularzem i BCrypt; w uruchomionych aplikacjach żaden z tych składników nie działa |
| CVE-2026-59273 | pole formularza typu `RequestMatcher` | żaden z 18 obiektów przyjmujących dane z formularzy nie ma takiego pola, także zagnieżdżonego |
| Trzy wcześniejsze | funkcje opisane w pliku wyjątków | nieużywane |

Skan pilnuje obu kodów i listy bibliotek. Zatrzyma się, gdy pojawi się którakolwiek z tych funkcji.

Następny krok, czyli przejście na [Spring Boot 4](SPRING-BOOT-4.md), jest już zrobiony.

## Sprawdzone

- Nowa wersja strony startuje na bazie utworzonej przez starą, z włączoną kontrolą struktury. Baza się nie zmienia, więc powrót do starej wersji to sama podmiana obrazu.
- Porównanie starej i nowej wersji na tej samej bazie: 94 publiczne adresy (status, nagłówki, treść), 26 ekranów panelu i 17 zapisów w panelu. Bez różnic.
- 75 testów strony, testy przeglądarkowe zapytania, rezerwacji, źródła i zgody na cookies.
- Wszystkie testy CRM na PostgreSQL i cztery zestawy przeglądarkowe.

## Niesprawdzone

- Wysyłka przez prawdziwą pocztę. Testy używają atrapy.
- Działanie na serwerze produkcyjnym.
