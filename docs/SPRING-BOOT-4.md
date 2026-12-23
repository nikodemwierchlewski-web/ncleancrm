# Przejście CRM i strony na Spring Boot 4

Gałąź `claude/spring-boot-4`, odgałęziona od `claude/etap-11`. Nic nie jest scalone
ani wdrożone. Decyzję o przyjęciu podejmuje właściciel.

## Po co

Do linii 3.5 nie wychodzą już darmowe poprawki bezpieczeństwa. Siedem znanych luk
ma dziś w skanie wyjątek, bo nie dotyczą naszego kodu. Dwie z nich doszły
23 grudnia 2026 i zatrzymały CI z dnia na dzień. Wyjątki są ważne
**do 24 stycznia 2027**. Potem skan w CI zaświeci się na czerwono.
Na tej gałęzi wyjątki nie są potrzebne i lista jest pusta.

## Co się zmienia dla użytkownika

Nic na ekranach. Baza zostaje taka sama, nie ma nowej migracji.
Aktualizacja i powrót wyglądają jak zwykle: [instrukcja](AKTUALIZACJA-KOMPUTERA.md).

## Co się zmienia w programie

| Element | Było | Jest |
| --- | --- | --- |
| Spring Boot | 3.5.16 | 4.2.1 |
| Zapis JSON | Jackson 2 (`com.fasterxml.jackson`) | Jackson 3 (`tools.jackson`) |
| Startery | `web`, `flyway-core` | `webmvc`, `flyway`, testowe `webmvc-test` i `security-test` |
| Ręczne wersje Jacksona i Tomcata | wpisane w `pom.xml` | usunięte, dobiera je Spring Boot |
| Testcontainers | `junit-jupiter`, `postgresql` | `testcontainers-junit-jupiter`, `testcontainers-postgresql` |
| Obraz CRM | usuwał `spring-jcl` | usuwa `commons-logging` |

Zostają wpisane na stałe wersje Thymeleafa, Log4j2 i sterownika PostgreSQL.

## Drobne różnice w odpowiedziach

- Czas w błędach JSON kończy się na `Z` zamiast `+00:00`.
- Pliki stylów i skryptów nie mają zbędnego nagłówka `Vary: Origin`.
- Pola w JSON są ułożone alfabetycznie. Program i strona czytają je po nazwie.
- Przekierowania strony są względne (`/login` zamiast pełnego adresu).
  Przeglądarki i roboty rozumieją oba zapisy.
- Zapytanie `TRACE` na stronie dostaje 405 zamiast 400.
- `java.sql.Date` w JSON byłoby teraz znacznikiem czasu. Sprawdziliśmy, że nigdzie
  nie trafia do JSON. **W nowym kodzie zamieniaj datę na `LocalDate` przed wysłaniem.**

## Co sprawdzono

- CRM: 147 testów bez bazy i 229 na PostgreSQL.
- CRM w przeglądarce: wszystkie zestawy z CI, także przejście po wszystkich ekranach na telefonie.
- CRM stary i nowy na trzech bazach próbnych, największa z 3700 zleceniami: razem ponad
  5700 adresów, w tym 2400 ekranów. Treść identyczna, różnice tylko z listy wyżej.
- Zapisane wcześniej polecenia formularzy (ponowienie po zerwanym połączeniu)
  odczytują się tak samo w obu wersjach.
- Komputer: aktualizacja z TEST.7, powrót i ponowna aktualizacja z zachowaniem danych.
- Strona: 101 testów, 141 zapytań do starej i nowej wersji na tej samej bazie,
  zapis wpisów, zdjęć i usług w panelu, obraz Docker.
- Obie aplikacje razem: zapytanie ze strony trafia do CRM ze źródłem, rezerwacja
  ze zdjęciem i jej zatwierdzenie, wejście do panelu strony po zalogowaniu do CRM.

Niesprawdzone: prawdziwy Windows, serwer produkcyjny, prawdziwa poczta i chmura edytora.

## Jak przyjąć

1. Scalić gałąź do `claude/etap-11`. Poprawki z tamtej gałęzi są tu dołączane na bieżąco.
2. Poczekać na zielone CI i nadać kolejny numer wydania.
3. Zaktualizować komputer zwykłą instrukcją. Powrót nie wymaga cofania danych,
   bo baza się nie zmienia, ale kopię przed aktualizacją i tak robimy.
