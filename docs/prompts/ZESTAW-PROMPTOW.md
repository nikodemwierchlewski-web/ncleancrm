# Zestaw promptów do pracy nad ncLEAN

Stan na 22.12.2026. Kod: `nikodemwierchlewski-web/ncleancrm`, gałąź `feat/lean-daily-workflow`, commit `8f6052c`.
Każde zadanie zaczynaj od części 1, a potem wklej jeden prompt z części 2.
Informacje oznaczone „do ustalenia” wymagają odpowiedzi właściciela. Nie zgaduj ich.

---

## 1. Stały kontekst

### Firma

- ncLEAN (dawniej NicoDetailing): usługi z dojazdem do klienta. Pranie tapicerki meblowej i samochodowej, dywanów i wykładzin, polerowanie reflektorów, ozonowanie, sprzątanie mieszkań i biur, kabiny ciężarówek.
- Obszar: cały Wrocław i okolice. Adres firmy jest w panelu strony, zakładka „Firma”, nie w kodzie. Strona obiecuje bezpłatny dojazd w obrębie miasta.
- Klienci: prywatni oraz firmy (biura, przedszkola, floty). Firmy mają wycenę indywidualną.
- Przebieg rozmowy z klientem: telefon lub zdjęcie → orientacyjna wycena → termin → ustalenie dojazdu (piętro, winda, klatka, domofon, parking, garaż) → praca → zdjęcia przed i po.
- Meble: potrzebny prąd i ciepła woda klienta. Auto i reflektory: bez prądu i wody klienta. Reflektory: praca tylko bez opadów.
- Czasy ze strony: fotel 30–60 min, kanapa 1–2 h, narożnik 2–3 h, auto 2–7 h. Reflektory: na stronie głównej 45–60 min, na podstronie 1–2 h.
- Nie pierzemy dywanów wiskozowych i jutowych. Nie obiecujemy usunięcia każdej plamy.
- Wizytówka Google: „NCLEAN - mobilne pranie tapicerki”, kategoria „Czyszczenie tapicerki”, ocena 5,0. Adres i telefon 696 857 244 takie jak na stronie. We wtorek 9–20; pozostałych dni nie było widać. Strona podaje pn–sob 9–20 i nd 9–17 oraz „ponad 100 opinii”.
- Ton strony: konkretnie, uczciwie, „najpierw oceniamy, potem dobieramy metodę”.

### Cennik na stronie a startowy katalog CRM

Ceny w CRM pochodzą z migracji V3 i są przykładowe. Właściciel mógł je zmienić w swojej bazie, której nie widać w repozytorium.

| Usługa | Strona (od) | CRM na start |
| --- | --- | --- |
| Krzesło | 15 zł | 30 zł |
| Fotel | 70 zł | 90 zł |
| Kanapa 2/3-os. | 120 zł | 180 zł |
| Narożnik mały / duży / U | 120 / 160 / 180 zł | jedna pozycja: 250 zł |
| Materac | 80 zł | 120 zł (jednostronnie) |
| Poduszka | 10 zł | brak |
| Gondola, wózek, fotelik | 50 zł | brak |
| Fotel samochodowy | 50 zł | 60 zł |
| Komplet tapicerki auta | 200 zł | 250 zł |
| Całe wnętrze auta | 250 zł (główna) lub 300 zł (podstrona) | 400 zł |
| Bagażnik | 80 zł | 80 zł |
| Dywaniki, wykładzina auta, podsufitka, plastiki, drzwi | 25 / 80 / 50 / 50 / 20 zł | brak |
| Ciężarówka | 650 zł | brak |
| Dywan / wykładzina | 12 zł/m² | 20 / 15 zł/m² |
| Reflektory, para | 150/250 zł (główna) lub 200–300 zł (podstrona) | 150 zł |
| Czyszczenie skóry | indywidualnie, w aucie od 200 zł | brak |

Strona daje 10% rabatu na reflektory przy praniu tapicerki auta. CRM nie ma rabatów, ale pozwala wpisać cenę uzgodnioną.

### Aplikacja

- Java 17, Spring Boot 3.5.16, Thymeleaf, zwykły JavaScript, PostgreSQL 17, Flyway V1–V25 (następna: V26). Jedna aplikacja, jeden właściciel (rola OWNER). Bez Reacta i mikroserwisów.
- Działa u właściciela na komputerze przez Docker (`compose.pc.yaml`). Musi działać pod `/` i pod `/crm`.
- Główne ekrany: Dzisiaj, Kalendarz (startowy), Klienci, Więcej. Dalej: zlecenie, zamknięcie dnia, podsumowanie, koszty, tankowania, sprzęt, notatki i cele, cennik i chemia, obszary.
- Moduły: `calendar`, `records`, `work`, `context`, `fuel`, `costs`, `dashboard`, `notes`, `notifications`, `help`, `tycoon`, `removal`, `shared`, `persistence`, `security`, `ui`.
- CRM i strona nclean.pl to osobne aplikacje i bazy. Formularz ze strony nie trafia do CRM.

### Reguły biznesowe, których nie wolno zepsuć

1. Wykonane zlecenie oznacza zapłaconą kwotę końcową. Osobnych wpłat nie przywracamy.
2. Zmiana cennika, klienta lub standardu nie zmienia dawnych zleceń.
3. Brak danych to nie zero. Szacunek, pomiar i potwierdzone zero są pokazywane osobno.
4. Paliwo obniża wynik raz, w dniu tankowania. Zakup chemii nie jest kosztem jej zużycia. Zakup sprzętu to inwestycja poza wynikiem. Rachunek „już ujęty miesięcznie” nie liczy się drugi raz.
5. Notatka do zlecenia jest obowiązkowa. Dzień zamyka się po komplecie: status, kwota, chemia, zdjęcia lub powód braku, notatka lub „Bez uwag”.
6. Usuwanie jest odwracalne i zostawia ślad w audycie.
7. Obszar dnia to plan pracy. Nie blokuje terminu i nie zmienia adresu zlecenia.

### Zasady kodu

- Kontroler bez SQL i transakcji. Zapis w usłudze, w jednej transakcji, z `version` (konflikt kart) i tokenem żądania (ponowienie).
- Nie edytuj wykonanych migracji. Nie dodawaj cykli między modułami ani zależności `shared` od domen. `dashboard` tylko czyta.
- Błąd zapisu zachowuje wpisane pola. Interfejs nie ponawia zapisu sam i nie ogłasza zapisu bez potwierdzenia serwera.
- Kwoty jako `BigDecimal`, liczby przez `DecimalInput`, daty przez `BusinessDates` (Europe/Warsaw).
- W JavaScripcie używaj `Nclean.url()` i `textContent`. Nie używaj `innerHTML` ani `th:utext`.
- Na wierzchu tylko codzienne działania, reszta w `details`. Pola dotykowe min. 44 px. Zachowaj pikselowy wygląd.
- Repozytorium jest publiczne: bez danych klientów, haseł, kopii bazy i opisów niezałatanych luk strony.

### Sposób pracy

- Najpierw przeczytaj `CONTRIBUTING.md`, `docs/architecture/ARCHITECTURE.md` i kod modułu, którego dotyczy zmiana.
- Jedna gałąź na zadanie, zwykle jeden commit, bez force push. PR tylko na prośbę właściciela.
- Testy: `./mvnw test`, a przed oddaniem `./mvnw verify` (wymaga Dockera). Zmiana ekranu: przeglądarka przy 360, 390, 768 i 1440 px. Zmiana adresów: `node scripts/test-web-boundaries.cjs`.
- Raport po polsku, krótko: co się zmieniło dla właściciela, co sprawdzono, czego nie sprawdzono.
- Nie loguj się do panelu strony, nie wysyłaj jej formularzy i nie otwieraj adresów, które coś zmieniają lub usuwają.

---

## 2. Prompty zadań

Wykonane 22–23.12.2026 na gałęzi `claude/etap-11`, za zgodą właściciela, bez publikacji. P1 i P2 to szablony na kolejne zadania.

| Prompt | Wynik |
| --- | --- |
| P3 | [Cennik CRM zgodny ze stroną](../ETAP-30.md) |
| P4 | [Zgłoszenia i wyceny](../skrzynka-zapytan.md) |
| P5, P7 | [Codzienna praca na telefonie](../ETAP-31.md) |
| P6 | [Wynik firmy na przykładzie](../ETAP-32.md) |
| P8 | [Biblioteki i skan luk](../ETAP-33.md) |
| P9 | [Wydanie testowe](../verification/2026-12-23-test-7.md) i [aktualizacja na Windows](../AKTUALIZACJA-KOMPUTERA.md) |
| P10 | Klienci wydzieleni z `CrmRecords`, commit `de121ed` |
| P11 | [Zapis wpisów i zdjęć](../ETAP-34.md), [panel strony](../ETAP-35.md) |
| P12 | [Poradnik i brakujące odpowiedzi](../seo/ETAP-36.md) |

### P1. Nowa funkcja w CRM

> Dodaj do CRM: **[funkcja]**. Sytuacja z pracy, w której jest potrzebna: **[opis]**.
> Sprawdź najpierw, czy istniejący ekran lub pole już to załatwia. Wskaż moduł, do którego należą dane, i wprowadź najmniejszą zmianę, która rozwiązuje problem.
> Zapis ma mieć wersję, token żądania i test na PostgreSQL. Test obejmuje: poprawny zapis, błąd, konflikt dwóch kart i ponowienie.
> Gotowe, gdy funkcja działa na telefonie, dawne dane się nie zmieniły, a `./mvnw verify` przechodzi.

### P2. Naprawa błędu

> Objaw: **[co widać]**. Ekran i kroki: **[kroki]**. Oczekiwanie: **[co powinno być]**.
> Odtwórz błąd testem, który nie przechodzi. Znajdź przyczynę i popraw ją w miejscu powstania. Sprawdź, czy ten sam wzorzec nie występuje na innych ekranach.
> Jeśli błąd mógł zapisać złe dane, opisz skutek i zaproponuj sposób naprawy. Nie zmieniaj danych bez zgody właściciela.

### P3. Cennik CRM zgodny ze stroną

> Porównaj aktualny cennik nclean.pl z katalogiem CRM. Pokaż różnice w tabeli: usługa, strona, CRM, propozycja.
> Do ustalenia z właścicielem: które ceny obowiązują, czy narożnik dzielimy na mały, duży i U, które brakujące usługi dodać.
> Właściciel może wprowadzić zmiany w Ustawienia → Cennik i chemia. Migrację przygotuj tylko na jego prośbę. Nie może ona nadpisać cen zmienionych ręcznie ani dawnych zleceń.
> Gotowe, gdy nowe zlecenie proponuje uzgodnione ceny, a stare zlecenia mają te same kwoty co wcześniej.

### P4. Zapytania klientów przed umówieniem wizyty

> Dziś CRM zna tylko zlecenia zaplanowane, wykonane i anulowane. Zaprojektuj prosty zapis zapytania: kontakt, usługa, dzielnica, orientacyjna wycena, źródło, następny krok.
> Zapytanie zamienia się w zlecenie bez przepisywania danych. Zapytanie bez terminu nie liczy się do planu ani przychodu. Odrzucone ma krótki powód.
> Najpierw pokaż układ ekranu i model danych. Koduj po akceptacji. Połączenie z formularzem strony to osobne zadanie.

### P5. Ustalenia dojazdu

> Strona obiecuje ustalenie piętra, windy, klatki, domofonu, parkingu i garażu. W CRM te informacje są w notatce, z przyciskami szybkiego wstawiania.
> Sprawdź na scenariuszu z telefonu, czy to wystarcza: rozmowa z klientem, dojazd, kolejna wizyta pod tym samym adresem.
> Jeśli nie, zaproponuj najmniejsze usprawnienie, np. lepsze przyciski lub przypomnienie ustaleń z poprzedniej wizyty. Nie dodawaj obowiązkowych pól. Pokaż, ile kliknięć dochodzi lub ubywa.

### P6. Wynik firmy i statystyki

> Sprawdź lub zmień: **[wskaźnik lub raport]**.
> Policz ręcznie mały przykład i porównaj z ekranem dla dnia, tygodnia i miesiąca. Sprawdź, że paliwo, chemia, inwestycje i koszty miesięczne nie liczą się dwa razy.
> Niepełne dane muszą być widoczne jako niepełne. Nie nazywaj wyniku zyskiem netto, bo nie obejmuje podatków.
> W raporcie podaj przykład liczbowy, który właściciel może sam sprawdzić.

### P7. Przegląd codziennej pracy

> Przejdź przez prawdziwą aplikację jak właściciel na telefonie: rozmowa i nowe zlecenie → plan dnia → wykonanie → zdjęcia → chemia → zamknięcie dnia → tankowanie → wynik.
> Zapisz miejsca, w których trzeba szukać, wpisywać coś drugi raz albo można się pomylić. Podaj najwyżej 5 problemów, od najważniejszego: skutek, dowód, najmniejsza poprawka.
> Niczego nie poprawiaj przed wyborem właściciela.

### P8. Bezpieczeństwo i biblioteki

> Sprawdź skan luk w ostatnim przebiegu CI. Dla każdej luki ustal, czy warunki ataku występują w kodzie, i podaj dowód.
> Kolejność rozwiązań: darmowa poprawka, potem wyjątek z datą i blokadą w `config/dependency-applicability.json`. Wyjątek wymaga zgody właściciela.
> Nie wyłączaj skanu i nie podnoś samego Springa do wersji 7 bez osobnego zadania.

### P9. Wydanie i aktualizacja komputera właściciela

> Przygotuj wydanie z commita **[SHA]**. Warunek: całe CI zielone, łącznie ze skanem luk, przeglądarką i obrazem Docker.
> Wypisz nowe migracje i zmiany widoczne dla właściciela. Nadaj nowy tag, nie przesuwaj starych.
> Podaj instrukcję krok po kroku dla Windows: kopia bazy, aktualizacja (`scripts/CRM-PC.ps1`), sprawdzenie, powrót do poprzedniej wersji. Wolumen i katalog `.local` zostają. Nigdy nie używaj `docker compose down -v`.

### P10. Porządki w kodzie

> Wydziel z `CrmRecords` jeden przypadek użycia: **[klient / katalog / rezerwacja]**. Zachowaj obecną fasadę, adresy i zachowanie ekranów.
> Najpierw upewnij się, że testy opisują obecne działanie. Bez zmian reguł, migracji i masowego formatowania.
> Gotowe, gdy testy przechodzą bez zmiany oczekiwań, a `ArchitectureTest` nie dostał wyjątków.

### P11. Strona nclean.pl (CMS)

> Warunek: właściciel udostępnił aktualny kod CMS. Zacznij od `AUDYT-NcleanCMS.md` i sprawdź, które ustalenia nadal są prawdziwe.
> Pierwszy etap to wyłącznie bezpieczeństwo, w kolejności z audytu. Wygląd i treści w osobnym etapie.
> Testuj na lokalnej kopii z danymi testowymi. Nie sprawdzaj luk na działającej stronie. Szczegółów niezałatanych luk nie umieszczaj w publicznym repozytorium.

### P12. Treści strony

> Przygotuj **[wpis / podstronę dzielnicy / opis usługi]** dla nclean.pl w tonie obecnych podstron: konkretnie i uczciwie, bez obietnicy usunięcia każdej plamy.
> Używaj tylko faktów od właściciela lub ze strony. Nie wymyślaj realizacji, opinii, liczb ani gwarancji. Ceny, godziny i telefon weź z ustaleń właściciela, bo strona podaje sprzeczne wartości.
> Zdjęcia klientów tylko za zgodą, bez tablic rejestracyjnych, adresów i twarzy.
> Oddaj: tytuł, opis do Google, treść, pytania i odpowiedzi oraz linki do podstron usług.

---

## 3. Do poprawy na stronie i wizytówce (zauważone 22.12.2026)

1. Wśród opinii jest wpis wyglądający na przykładowy: „Jan Kowalski, Wczoraj: Świetna obsługa Google, bardzo czysto!”.
2. Różne ceny tej samej usługi: całe wnętrze auta od 250 lub 300 zł, reflektory 150/250 lub 200–300 zł.
3. W opisie kontaktu na stronie głównej jest inny telefon (573 379 778) niż w reszcie strony (696 857 244) oraz stary adres Instagrama.
4. Adresy `/uslugi/czyszczenie-samochodu` i `/uslugi/pranie-tapicerki-meblowej` są w wynikach wyszukiwania, ale pokazują „Nie znaleziono”. Potrzebne przekierowania.
5. Brakuje pliku `robots.txt`.
6. Na wizytówce Google sprawdź udogodnienia: „pętla indukcyjna” i „toaleta dla osób na wózkach” wyglądają na pomyłkę przy usłudze z dojazdem.

## 4. Do ustalenia z właścicielem

- Obowiązujący cennik, godziny pracy i numer telefonu.
- Zasady dojazdu poza Wrocław: zasięg i dopłata.
- Czy rabat 10% na reflektory ma być widoczny w CRM.
- Czy zapytania z formularza strony mają trafiać do CRM.

## 5. Źródła

- Przeczytane: 32 adresy z mapy strony nclean.pl oraz kod aplikacji CRM (Java, SQL, szablony, JavaScript, konfiguracja). Testy, style i starsze raporty przejrzane tylko częściowo.
- Wizytówka Google: przeczytana w ograniczonym widoku bez logowania. Nie było widać treści i liczby opinii ani godzin na cały tydzień.
- YouTube: kanał nadal nazywa się NicoDetailing, widoczne 5 filmów sprzed 4 lat (reflektory, fotele, lakier, powłoka).
- Facebook i Instagram: nieprzeczytane, wymagają zalogowania. Uzupełnić po otrzymaniu zrzutów ekranu.
