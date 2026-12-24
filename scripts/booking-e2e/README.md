# Test przeglądarkowy rezerwacji i bloga

Uruchamiaj lokalnie, wyłącznie na pustej bazie testowej. Test zapisuje zgłoszenia i wizyty. Zakłada katalogi crm i cms obok siebie oraz poprawkę deploy/nclean-cms.patch w CMS. Potrzebne są Chromium, Python z Playwright, Node i Java 17.

1. Uruchom CRM na 127.0.0.1 z SERVER_PORT=19002, SERVER_SERVLET_CONTEXT_PATH=/crm, SERVER_SERVLET_SESSION_COOKIE_PATH=/, CRM_CMS_ENABLED=true i CRM_ONLINE_PUBLIC=true. Ustaw osobny testowy login właściciela, hash BCrypt i bazę PostgreSQL. Po migracji w tej bazie wykonaj `UPDATE online_hours SET enabled = weekday <= 5`. Test korzysta z domyślnych rekordów usługi 3 i obszaru 1.
2. Skopiuj Stage7hIT.java do cms/src/test/java/com/example/Ncleanblogapp/. Usuń poprzedni znacznik target/stop7h w CMS. W katalogu cms wykonaj `sh mvnw -Dspring.config.name=isolated-test -Dtest=Stage7hIT test`. Poczekaj na READY-7H. Serwer używa rzeczywistych kontrolerów i filtrów bezpieczeństwa z atrapami usług danych CMS i poczty. Nie włącza harmonogramów ani produkcyjnego źródła danych.
3. Z katalogu nadrzędnego uruchom `TEST_CSS=/ścieżka/do/katalogu/css node crm/scripts/booking-e2e/proxy.cjs`. W katalogu mają być skompilowane arkusze strony i panelu (`npm run build` w handoff/CMS). Proxy nasłuchuje tylko na 127.0.0.1 na porcie 19004 i przekazuje żądania do dwóch lokalnych serwerów.
4. W osobnym terminalu przekaż login i hasło testowe w TEST_LOGIN i TEST_PASSWORD. Z katalogu nadrzędnego wykonaj `python crm/scripts/booking-e2e/test.py`. Test blokuje ruch do innych domen. Sprawdza wybór terminu, walidację, poufność zdjęcia, akceptację, konflikt równoległych decyzji, zapytanie bez terminu i sesję bloga.
5. Utwórz plik cms/target/stop7h i sprawdź wynik testu CMS. Wyłącz proxy oraz testowy CRM. Usuń wyłącznie utworzoną na tę próbę bazę i tymczasową kopię Stage7hIT.java.

Nie weryfikuje prawdziwych wpisów, działania produkcyjnego TLS, poczty ani integracji z zewnętrznymi usługami.

## Test wycen 8B.3

W osobnej, pustej bazie demo83cms na 127.0.0.1 port 55432 wykonaj deploy/cms-contact-outbox.sql. Przekaż Stage7hIT hasło lokalnej roli postgres w TEST_CMS_PASSWORD oraz parametr Maven `-Dnclean.crm.contacts=true`. Użyj wyłącznie atrapy poczty z tego testu. Włącz proxy jak wyżej.

- Przy wyłączonym CRM wykonaj `python crm/scripts/booking-e2e/contact.py submit`. Sprawdź obecność dwóch wierszy w kolejce.
- Włącz CRM z pustą skrzynką oraz importerem zgodnie z docs/skrzynka-zapytan.md. Możesz najpierw przyznać tylko SELECT i po pierwszym imporcie dodać DELETE. Po opróżnieniu kolejki uruchom `python crm/scripts/booking-e2e/contact.py verify` z TEST_LOGIN i TEST_PASSWORD.
- W jednorazowej bazie demo83cms tymczasowo zmień nazwę tabeli kolejki. Uruchom `python crm/scripts/booking-e2e/contact.py offline` i przywróć nazwę tabeli. Zakończ test jak w kroku 5.

## Regresja właściciela po integracji

Na jednorazowej bazie włącz dni robocze 09–17. Użyj początkowego cennika z aktywną usługą nr 3 i dzielnicą nr 1. Po teście `contact.py verify` i przed wyłączeniem środowiska uruchom `python crm/scripts/booking-e2e/owner.py` z tym samym kontem testowym. Skrypt tworzy wycenę z jednego aktywnego zapytania i zmienia godziny poniedziałku. Powtórz z drugim zapytaniem po dodaniu 13 przykładowych usług do testowego cennika liczącego 17 pozycji. Test sprawdza widoczność przycisku na telefonie, filtr usług, zapis, zmianę ilości, ochronę przed starszą wersją i wybór dnia.

Scenariusz rezerwacji test.py sprawdza też ostatni wolny start dnia. Używa dwóch różnych fikcyjnych numerów. Każde pełne uruchomienie wymaga pustej bazy testowej.

## Źródło zapytania

Na tej samej jednorazowej bazie, po `contact.py verify`, uruchom `python crm/scripts/booking-e2e/origin.py` z TEST_LOGIN i TEST_PASSWORD. Test sprawdza rozpoznanie wejścia z Google, Map, reklam i Facebooka, przejście przez formularz i kalendarz, kartotekę oraz raport sprzedaży. Uruchom go raz na bazę.
