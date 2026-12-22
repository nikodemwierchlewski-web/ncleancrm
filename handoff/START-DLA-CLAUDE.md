# NClean · przejęcie prac 8B

Zacznij od aktualnego main i zachowaj usprawnienia z PR #4–#14. Plik nclean-crm-8b.patch odtwarza lokalne zmiany z 51f9d31 do 8c80b4c. Kod aplikacji i testów w 51f9d31 odpowiada GitHubowemu c78ae71. Próbne scalenie z main na 79fecd3 wykazało 19 konfliktów. Na odrębnej gałęzi zachowaj usprawnienia obu wersji i zweryfikuj zachowanie formularzy, „Dzisiaj”, kalendarza i zamykania wizyty. Patch zawiera kod integracji, migracje V26–V34, dokumentację i poprawki CMS do oryginalnego ZIP-a.

Źródła CMS są w osobnej paczce NClean-CMS-dla-Claude.zip. Do pełnych testów użyj jej katalogu CMS lub nowszej dostępnej kopii xazi0901/NcleanCMS po porównaniu ze źródłami 8B.3. Instrukcje i kolejność poprawek są w docs/integracja-blog.md i docs/skrzynka-zapytan.md po integracji. Użyj osobnych baz, fikcyjnych danych i atrapy poczty.

W CRM zachowaj styl 8-bit i obecne funkcje. Sprawdź wspólne logowanie właściciela, kalendarz z godzinami i dzielnicami, rezerwację oczekującą na akceptację z jednym obowiązkowym zdjęciem, zapytanie o termin bez obowiązku zdjęcia, kolejkę CMS, wyceny, obsługę po wizycie i raporty. W CMS zachowaj blog, URL-e, SEO i formularz. Priorytety SEO we Wrocławiu w kolejności to meble i auta, reflektory oraz wykładziny. Pracuj na danych GSC i Planera, gdy są dostępne. Szczegółowe założenia ma prompt właściciela.

Wynik zostaw na gałęzi roboczej. Testy osobno dla CRM, CMS i integracji, z podaniem wykonanych przypadków i ograniczeń. Wdrożenie i wysyłka wiadomości wymagają osobnej dyspozycji właściciela.
