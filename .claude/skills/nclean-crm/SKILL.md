---
name: nclean-crm
description: Usprawnienia prywatnego CRM NClean, ergonomia 8-bit, Dzisiaj, kartoteki, zlecenia, timer, zdjęcia, chemia i zamknięcie dnia.
---

# Codzienna praca właściciela

Zadanie — $ARGUMENTS

- Zacznij od docs/ETAP-31.md, odpowiednich kontrolerów w src/main/java/pl/nclean/crm i szablonów work lub records w src/main/resources/templates. Sprawdź powiązane static/js, static/css, wersjonowanie zasobów i cache aplikacji.
- Zachowaj 8-bit Tycoon, Ncleanka, ikony, działające skróty i układ na telefonie. Nie przenoś tej estetyki automatycznie na stronę usługową. Na Dzisiaj pierwszeństwo ma następna wizyta, telefon, nawigacja, start, pilne zgłoszenia i braki do rozliczenia.
- Policz dotknięcia przed i po. Telefon, nawigacja i start mają być osiągalne jednym działaniem, typowe zakończenie w 2–3. Sprawdzaj rzeczywiste trafienie w przycisk nad dolnym paskiem, widoczność fokusu, błędy przy polach i obsługę kciukiem. Po powrocie przywróć właściwą kartę, dzień i filtr.
- Przetestuj nowego i powracającego klienta, ostrzeżenie o wspólnym telefonie bez automatycznego scalania, ostatnie ustalenia, wyszukiwanie na żywo, powtórzenie i zmianę daty. Potwierdź zachowanie szkicu i brak drugiego zapisu po ponowieniu.
- Sprawdź start i stop, zdjęcia przed i po, uzasadniony brak zdjęć, brak uwag, zmianę zakresu i ceny, anulowanie, historyczną wizytę, zamknięcie i ponowne otwarcie dnia. Oddziel zdjęcia od klienta od dokumentacji pracy. Ustalenie standardu chemii wymaga świadomej decyzji.
- Zweryfikuj właściwe scripts/browser_*_checks.py przez istniejący runner z CI. Raportuj zmierzone kliknięcia, stan danych po odświeżeniu i pozostałe przeszkody.
