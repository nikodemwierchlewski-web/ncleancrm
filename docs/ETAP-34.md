# Etap 34: panel strony, bezpieczny zapis wpisów i zdjęć

Zrobione w kodzie, bez publikacji. Bez zmian w bazie. Wygląd strony dla klientów jest ten sam.

## Co się zmienia dla właściciela

- **Zdjęcia prosto z telefonu.** Dotąd panel odrzucał każde zdjęcie powyżej 1 MB razem z całym wpisem. Teraz przyjmuje do 15 MB, sam je zmniejsza i obraca. Z pliku znika miejsce, data i model telefonu.
- **Jeden formularz wpisu** do pisania i do poprawiania. Edycja zapisuje wszystkie pola, można dołożyć lub usunąć pojedyncze zdjęcie, a adres wpisu się nie zmienia.
- **Wpisany tekst nie ginie.** Po błędzie, po wygaśnięciu sesji i bez internetu zostaje na ekranie razem z wyjaśnieniem.
- **E-mail z zapytaniem jest czytelny.** W temacie usługa i imię, w treści telefon, wiadomość i skąd klient przyszedł. „Odpowiedz” pisze od razu do klienta.
- **Zmiana nazwy usługi** nie odłącza już jej strony, zdjęć i filmu.
- Podstrona zapisana bez zmian zostaje taka sama co do znaku. Dotąd edytor po cichu przerabiał jej kod, a treść podstrony w ogóle nie zapisywała się z formularza edycji.
- Po zalogowaniu pierwsza strona nie kończy się już błędem 404.

## Ustalenia z audytu strony

| Ustalenie z `AUDYT-NcleanCMS.md` | Stan |
| --- | --- |
| Hasła wpisane w kod | Są w zmiennych środowiska. Aplikacja nie zakłada kont. Zmiana starych haseł na serwerze należy do osoby z serwerem. |
| Mailing dostępny publicznie | Tylko administrator, z ochroną formularza. Od tego etapu dziennik nie zawiera adresów odbiorców. |
| Reguła przepuszczająca resztę adresów | Wszystko, czego nie wymieniono, jest zamknięte. |
| Usuwanie przez zwykły link | Tylko przez formularz, z potwierdzeniem i nazwą wpisu. |
| Pliki od użytkownika | Ten etap: sprawdzany jest obraz, a nie sama nazwa. Nazwę nadaje strona, więc nowy plik nie nadpisze starego. |
| Treść HTML z panelu | Pisze ją tylko zalogowana osoba. Formularze przyjmują wyłącznie swoje pola. |
| Limit logowania za serwerem pośredniczącym | Działa, z ostrzeżeniem na e-mail. |

Zdjęcie znika z dysku dopiero po zapisaniu zmian i tylko wtedy, gdy nie pokazuje go żadne inne miejsce. Wcześniej usunięcie wpisu mogło zabrać zdjęcie ze strony dzielnicy.

## Dla osoby z serwerem

- Serwer pośredniczący musi przepuścić formularze panelu do 80 MB. Opis w `deploy/PUBLIKACJA.md`.
- `CMS_CONTACT_EMAIL` jest nieobowiązkowe. Bez niego zapytania idą na dotychczasowy adres firmy.
- Powrót do poprzedniej wersji to podmiana obrazu. Nowe zdjęcia i wpisy działają też w starej.

## Sprawdzone

- 93 testy strony, w tym zapis na prawdziwej, jednorazowej bazie: zły plik niczego nie zostawia, cudzego wpisu nie da się zmienić, wspólne zdjęcie nie znika.
- Cały panel w przeglądarce telefonu: nowy wpis ze zdjęciami 12 Mpx, edycja, usuwanie, złe pliki, wygasła sesja i ponowne logowanie.
- Zapis bez zmian: 26 z 26 podstron i 6 z 6 usług zostaje bez różnic.
- 95 publicznych adresów: ta sama treść i nagłówki co przed zmianą. Poprawił się jeden, `/api/nclean-posts`, który zwracał błąd 500.

## Niesprawdzone

- Prawdziwa skrzynka pocztowa i serwer produkcyjny.
