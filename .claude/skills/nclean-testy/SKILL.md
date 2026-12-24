---
name: nclean-testy
description: Sprawdzenie regresji NClean na fikcyjnych danych. Dobór testów Java, JavaScript, PostgreSQL, Chromium i CMS według zmiany.
---

# Testy NClean

Zakres — $ARGUMENTS

1. Ustal zmienione pliki, zależności i scenariusz, który mógł się zepsuć. Odczytaj aktualne .github/workflows/verify.yml i scripts/booking-e2e/README.md. Sprawdź wersje Java, Node, Dockera, Playwright i PostgreSQL. Zanim użyjesz IT, zweryfikuj jawnie hosty, porty i nazwy baz zapisane w testach. W razie kolizji wybierz izolowane środowisko. Nie usuwaj istniejących danych użytkownika.
2. Dla JS w korzeniu wykonaj `for f in scripts/test-*.cjs; do node "$f" || exit 1; done`. Dobierz check-contact-quote.cjs, check-today-opening.cjs oraz check-home-calendar.cjs z HTML świeżo wyrenderowanym przez test CMS. Sprawdź ich aktualne wymagania.
3. Dla Java odtwórz konfigurację CI na jednorazowych bazach, z fikcyjnym kontem i atrapą SMTP. W korzeniu uruchom `bash scripts/ci-maven.sh verify`. W handoff/CMS uruchom `npm ci && npm run build` oraz `bash ../../scripts/ci-maven.sh verify`. Rozdziel testy pominięte, błędy środowiska i błędy produktu. Nie korzystaj z produkcyjnych zmiennych ani z prawdziwej poczty.
4. Dla integracji wykonaj scenariusz na dwóch aplikacjach zgodnie z bieżącym README i CI. Sprawdź kontakt, zgodę i źródło, zdjęcie, ostatnią godzinę, konflikt równoczesnych akceptacji, wycenę, błędy godzin, panel bloga i zakończenie sesji. Dla publicznej strony uruchom scripts/verify-site-browser.py na lokalnym adresie, w Chromium i WebKit. Dla UI klikaj bez force w Chromium 360, 390 i 1366 px, w razie potrzeby WebKit. Sprawdź klawiaturę, dostępność przycisku nad paskiem i brak przewijania poziomego. Nie otwieraj podglądu dla właściciela.
5. Posprzątaj tylko własne procesy i bazy. Podaj commit, polecenia, wyniki, pominięcia i ryzyko. Sprawdź git diff --check. Nie sumuj wspólnych testów z różnych gałęzi.
