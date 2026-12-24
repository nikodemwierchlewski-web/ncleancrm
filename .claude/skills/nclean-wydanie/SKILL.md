---
name: nclean-wydanie
description: Ręczna kontrola gotowości wydania CRM i CMS NClean. Tylko raport i plan wycofania, bez publikacji.
disable-model-invocation: true
---

# Kontrola przed publikacją

Zakres — $ARGUMENTS

Tryb tylko do odczytu. Nie uruchamiaj wdrożenia, migracji produkcji, publikacji tagów, wysyłki maili ani poleceń zmieniających serwer.

1. Porównaj commit i status CI z docs/WYDANIA-TEST-FINAL.md, deploy/PUBLIKACJA.md oraz najnowszymi docs/verification. Rozdziel instalację na komputerze od wdrożenia serwerowego. TEST nie oznacza produkcji. Wcześniejsza próba przywrócenia jest historycznym dowodem.
2. Sprawdź zakres zmian obu aplikacji, migracje Flyway i osobny skrypt CMS, zgodność starszych danych oraz wersje obrazów. Odszukaj wyniki testów migracji z wersji właściciela. Nie edytuj zastosowanych migracji.
3. Potwierdź istnienie dowodów na kopie obu baz i magazynu zdjęć, szyfrowanie, retencję, sprawdzenie odtworzenia w izolacji oraz zachowanie nowych zgłoszeń podczas cofnięcia. Sprawdź HTTPS, cookies, odcięcie wewnętrznej weryfikacji sesji, uprawnienia, prywatne załączniki, limity, aktualny cache, zgodę i brak sekretów w zmianach.
4. Wymagaj dowodów dla logowania i wylogowania, importu zgłoszeń, odzyskania po awarii SMTP, zatwierdzenia terminu, starych URL-i, canonical i mapy. Raportuj bez danych osobowych.
5. Oddaj tabelę gotowe, blokuje lub brak dowodu, właściciel działania, sposób weryfikacji i ścieżka cofnięcia. Wdrożenie pozostaje osobną decyzją właściciela.
