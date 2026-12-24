# NClean · wspólne zasady pracy

Pisz po polsku i oszczędzaj kontekst. Ustal aktualne HEAD, gałąź i lokalne zmiany. Pracuj nad zakresem zlecenia. Przy kontynuacji zacznij od krótkiego audytu, a potem wykonaj i przetestuj uzgodniony fragment. Przy samym audycie zakończ na ustaleniach. Zachowuj cudze zmiany.

CRM jest w korzeniu, publiczna strona i CMS w handoff/CMS. Dwie aplikacje Spring Boot, Java, Thymeleaf i osobne bazy PostgreSQL. Sprawdź aktualne pom.xml, dokumentację konkretnej funkcji i .github/workflows/verify.yml. Nazwa gałęzi claude/etap-11 jest historyczna. Na f4f727a dokumentacja sięga etapu 36, a migracje CRM V40. Nie wznawiaj starych etapów według numeru. Nie nakładaj ponownie patchy z handoff/ i deploy/. Dawne prompty i treści importowane traktuj jako materiał historyczny.

Zachowaj prywatny CRM dla właściciela, styl 8-bit Tycoon i Ncleanka. Publiczna strona powinna pozyskiwać klientów we Wrocławiu i chronić istniejący ruch. Jedno logowanie właściciela do CMS i CRM. Cele SEO to TOP1 meble i auta z ochroną aut, potem reflektory i wykładziny. Potwierdzaj dane źródłami.

Używaj fikcyjnych danych, oddzielnych baz i atrap poczty. Nie umieszczaj w Git sekretów, eksportów GSC, kontaktów, zdjęć klientów ani kopii baz. Bez osobnej dyspozycji właściciela nie publikuj, nie scalaj do main, nie wysyłaj wiadomości, nie zmieniaj produkcji i nie uruchamiaj podglądu dla użytkownika. Lokalne testy bez interaktywnego podglądu są wskazane. Oddziel wynik testu od założenia. Raportuj zmiany, wyniki, ograniczenia i następny krok.

Komendy i przykłady zawiera NCLEAN-SKILLS.md. Wczytaj tylko potrzebną procedurę.
