# Usprawnienia Lean — wdrożenie w kodzie

Gałąź: `feat/lean-daily-workflow`, baza: `6b5a5f6` z kodem aplikacji `1432e2a`. Zakres odpowiada sześciu priorytetom z podsumowania audytu.

- **Czytelne akcje:** Realizacja zamiast „Wykonanie i płatności”, usunięte polecenia osobnego rozliczania wpłat. Zapis zależny od wybranego wyniku: status, przełożenie, anulowanie albo potwierdzenie wykonania i kwoty. Archiwum dawnych wpłat pozostaje tylko do odczytu.
- **Kontekst pracy:** edycja otwiera formularz wybranego klienta, z zachowaniem danych po błędzie i ochroną wersji. Umawianie rozpoczęte z Dzisiaj wraca do wybranego dnia; Umów ponownie wraca do kartoteki. Nawigacja po zapisie korzysta wyłącznie z dozwolonych ekranów, nie z dowolnego URL-a przesłanego przez klienta. Starsze formularze bez kontekstu zachowują dotychczasowe przekierowanie.
- **Dzisiaj:** wyróżniona kolejna niezakończona wizyta, telefon, mapa i Zakończ. Zakończenie otwiera istniejący formularz z wybraną intencją wykonania; GET nie zmienia statusu ani ceny. Potwierdzony zapis wraca do Dzisiaj. Zakończone i anulowane wizyty są w zwijanej grupie. Przy nierozstrzygniętych wizytach głównym zadaniem jest realizacja, nie zamknięcie dnia.
- **Historia:** jawny tryb serii, Zapisz i dodaj kolejne, zachowana data, nowy token dopiero po potwierdzonym zapisie, czyste pola następnego wpisu i wyjście z serii. Można od razu podać znaną zapłaconą kwotę końcową. Braki ceny, czasu, pomiaru chemii i tożsamości pozostają brakami, nie zerami ani fikcyjnymi danymi. Dla jednej pozycji cena końcowa przypisana jest tej pozycji; przy wielu nie zgadujemy podziału.
- **Notatki:** obowiązkowy własny wpis przy tworzeniu pozostaje. Przyciski dodają wyłącznie wybrane przez użytkownika fakty, bez automatycznych ogólników. Powtórne kliknięcie tego samego fragmentu nie dubluje go; obowiązuje limit długości.
- **Dane klienta:** stałe uwagi widoczne przy umawianiu i realizacji jako aktualne dane kartoteki. Kopiowanie do notatki wizyty jest świadomą akcją. Rodzaj klienta ma szybki wybór radiowy, a źródło nowego klienta nie wymaga rozwijania dodatkowej sekcji. Nie przepisujemy dawnych notatek, źródeł ani cen.

Wykorzystano obecne modele i pola; bez React, nowych migracji, zmian `compose.pc.yaml`, połączenia z instalacją właściciela i zmian tagów. Nie dodawano automatycznej komunikacji z klientami ani odrębnych wpłat. Pozostałe pomysły z audytu, np. przebudowa analiz i personalizacja startu, nie należą do tego etapu.

## Weryfikacja

**268 unikalnych testów:** 78 jednostkowych/MVC/architektury i 190 integracyjnych PostgreSQL, ostatecznie 0 błędów i pominięć. Pełne `verify` zakończyło się jednym błędem uruchomienia kontenera CustomerSourcePostgresIT z powodu zajętego losowego portu rootless Docker; cała ta klasa została ponowiona oddzielnie i przeszła. Nowe testy obejmują bezpieczne powroty, cenę historyczną i identyczne ponowienia, obowiązkową notatkę, zachowanie nieznanych danych, celowaną edycję i konflikty wersji, priorytet wizyty, potwierdzenie wykonania i OWNER/CSRF.

Przeglądarka Chromium na rzeczywistym Spring/PostgreSQL: nowe obiegi w `/` i `/crm`, w tym utrata zapisanej odpowiedzi, zmienione ponowienie odrzucone kodem 409, identyczne ponowienie bez duplikatu oraz nowy token następnego wpisu historii. Dodatkowo regresja standardów, statystyk i poprawek audytu. Łącznie 96 sprawdzeń widoków w szerokościach 360/390/768/1440 px, bez błędów JS i przewijania poziomego; oględziny zrzutów telefonu. Sprawdzone granice URL/PWA i składnia zmienionego JS/Python. To test Chromium, nie fizycznej klawiatury telefonu ani pomiar oszczędzonego czasu właściciela.

Wyniki: [implementation-validation.json](implementation-validation.json). Dane QA i zrzuty pozostały poza Gitem. CI obejmuje teraz także nowy scenariusz Lean.

## Aktualizacja Docker PC

**Wymagana przebudowa obrazu aplikacji.** Ten etap nie dodaje migracji ponad V25. Jeżeli obecna instalacja nadal działa na TEST.6 sprzed poprawek audytu, aktualizacja zawiera także wcześniejszą V25. Użyć dotychczasowego katalogu, oryginalnego `.local` i istniejącego wolumenu, po backupie. Nie inicjalizować instalacji ponownie. Lokalnej budowy obrazu w tym zadaniu nie wykonywano; sprawdzenie obrazu pozostaje krokiem CI.

Instrukcja: [wybór aktualnego kandydata](../WYDANIA-TEST-FINAL.md).
