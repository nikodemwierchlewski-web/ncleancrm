# NClean · przejęcie prac 8B

Zacznij od aktualnego main i zachowaj usprawnienia z PR #4–#14. Plik nclean-crm-8b.patch odtwarza lokalne zmiany z 51f9d31 do 8c80b4c. Kod aplikacji i testów w 51f9d31 odpowiada GitHubowemu c78ae71. Próbne scalenie z main na 79fecd3 wykazało 19 konfliktów. Na odrębnej gałęzi zachowaj usprawnienia obu wersji i zweryfikuj zachowanie formularzy, „Dzisiaj”, kalendarza i zamykania wizyty. Patch zawiera kod integracji, migracje V26–V34, dokumentację i poprawki CMS do oryginalnego ZIP-a.

Źródła CMS znajdziesz w handoff/CMS. To najświeższa dostępna kopia lokalna c55ab76 z poprawkami do 8B.3. Zachowano pełne źródła z archiwum, w tym pliki poza selektywnym Gitem CMS. Poprawki CMS wymienione w późniejszej dokumentacji są już uwzględnione. Użyj osobnych baz, fikcyjnych danych i atrapy poczty. Skrypt deploy/cms-contact-outbox.sql z poprawki CRM dotyczy bazy CMS. Produkcyjna baza bloga, magazyn obrazów użytkowników i sekrety są poza repozytorium.

W CRM zachowaj styl 8-bit i obecne funkcje. Sprawdź wspólne logowanie właściciela, kalendarz z godzinami i dzielnicami, rezerwację oczekującą na akceptację z jednym obowiązkowym zdjęciem, zapytanie o termin bez obowiązku zdjęcia, kolejkę CMS, wyceny, obsługę po wizycie i raporty. W CMS zachowaj blog, URL-e, SEO i formularz. Priorytety SEO we Wrocławiu w kolejności to meble i auta, reflektory oraz wykładziny. Pracuj na danych GSC i Planera, gdy są dostępne. Szczegółowe założenia ma prompt właściciela.

Wynik zostaw na gałęzi roboczej. Testy osobno dla CRM, CMS i integracji, z podaniem wykonanych przypadków i ograniczeń. Wdrożenie i wysyłka wiadomości wymagają osobnej dyspozycji właściciela.
