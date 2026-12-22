# Etap 13b: strona prania mebli

Zmiany nie zostały opublikowane. Adres `/wroclaw/pranie-tapicerki-meblowej-wroclaw` pozostaje bez zmian. Migracja bazy nie jest potrzebna.

## W kodzie CMS

- Karty na wszystkich podstronach `/wroclaw/` układają się w kolumny. Wcześniej brakowało ich stylów.
- Link `/?usluga=kanapa#Kontakt` zaznacza usługę w formularzu. Usługa trafia do CRM w polu oferty. Dozwolone wartości: `meble`, `kanapa`, `naroznik`, `fotele`, `materac`. Kolejne dodał etap 14. Inne są pomijane.
- Strona główna prowadzi do strony mebli z kafelka usługi, opisu na dole i stopki. Linki do samochodów są celowo bez zmian, żeby chronić pozycje i móc zmierzyć efekt.
- Usunięty ukryty nagłówek ze słowami kluczowymi. Poprawiony link do Instagrama w menu na telefonie.

## Treść z panelu

Od etapu 17 zamiast wklejania można użyć `deploy/ops/cms_content.py`, zobacz `deploy/PUBLIKACJA.md`.

Treść podstron jest w bazie, więc wgrywa się ją osobno, po publikacji kodu:

1. Panel, Podstrony, edycja strony mebli.
2. W polu treści otworzyć „Kod źródłowy” i wkleić całość `handoff/CMS/content/pranie-tapicerki-meblowej-wroclaw.html`.
3. Tytuł: `Pranie tapicerki meblowej Wrocław – kanapy od 120 zł | NCLEAN`
4. Opis: `Pranie kanap i narożników od 120 zł, foteli od 70 zł, materacy od 80 zł. Wrocław i okolice, darmowy dojazd, bez wynoszenia mebli. Poproś o wycenę.`

Powrót do poprzedniej treści: `pranie-tapicerki-meblowej-wroclaw-przed.html` z tego samego katalogu. Poprzedni tytuł: `Pranie tapicerki meblowej Wrocław – szybkie terminy, darmowy dojazd | NCLEAN`. Poprzedni opis: `Profesjonalne pranie tapicerki meblowej we Wrocławiu. Czyścimy kanapy, narożniki i fotele. Skutecznie usuwamy plamy i zapachy. Dojazd do klienta, szybkie terminy.`

Ceny pochodzą z cennika opublikowanego na stronie 22 grudnia 2026. Przed wgraniem właściciel potwierdza ceny, darmowy dojazd i liczbę opinii.

## Do zrobienia później

- „Sprawdź termin” na stronie usługi po uruchomieniu kalendarza na produkcji.
- Ukryte dane kontaktowe na stronie głównej różnią się od obecnych (etap 15).
