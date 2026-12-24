---
name: nclean-terminy
description: Integracja CMS i CRM NClean, jedna sesja właściciela, zapytania, kalendarz, dzielnice Wrocławia, zdjęcie, wycena i akceptacja.
---

# Od zapytania do wizyty

Zadanie — $ARGUMENTS

Czytaj odpowiednie fragmenty docs/rezerwacje-online.md, docs/podpowiedzi-terminow.md, docs/skrzynka-zapytan.md, docs/integracja-blog.md oraz docs/seo/ETAP-25.md. Sprawdź OnlineController, OnlineService, VisitRouting, ContactImport, BookingNotice i obsługę formularza CMS. Ustal aktualne flagi i limity z konfiguracji.

- CMS pracuje pod /, CRM docelowo pod /crm. Właściciel loguje się raz. Zweryfikuj prywatność sesji, uprawnienia do edycji bloga i zakończenie dostępu po wylogowaniu. Sprawdź niedostępność CRM i ponowny import tego samego identyfikatora. Jedno zapytanie ma dać jedną kartę.
- Konkretna godzina wymaga adresu i jednego poprawnego zdjęcia JPG lub PNG. Zapytanie bez godziny może obejść się bez adresu i zdjęcia, wymaga obszaru. Do wstępnej wyceny wystarczy dzielnica, przy potwierdzaniu wizyty sprawdź adres. Przetestuj błędny plik, limit serwera i kompresję telefonu, przerwanie i ponowienie. Historyczny limit 8 MB zweryfikuj z bieżącym kodem. Zdjęcia prywatne, bez publikacji.
- Harmonogram ustala właściciel w Europe/Warsaw. Sprawdź 21 dni, półgodzinne początki, trzy godziny wyprzedzenia dla klienta, dni wolne, wyjątki, obszary, dojazdy, przygotowanie, pakowanie i czas wielu usług. Uwzględnij zmianę czasu, ostatni możliwy start i ostatni dzień. Nie ograniczaj właściciela do 60 pierwszych propozycji.
- Rekomendacje uwzględniają plan, osiedla i bliskość innych wizyt. Nie utożsamiaj słownika dzielnic z pełnym geokodowaniem ulic. Niepewność pokaż właścicielowi i zachowaj korektę ręczną.
- Zgłoszenie czeka na decyzję. Uzgodnij cenę i termin. Przy akceptacji sprawdzaj ponownie zajętość w transakcji. Dwa równoczesne potwierdzenia muszą utworzyć dokładnie jedną wizytę. Sprawdź zmianę i odrzucenie, ostrzeżenia 39/40 oraz pojemność 49/50/51.
- Zachowaj powiadomienia do właściciela i ponawianie po awarii. Nie uruchamiaj automatycznych SMS do klienta. Potwierdź wycenę dla 17 i 30 usług, widoczność zapisu nad nawigacją, odrzucenie starej wersji i pojedynczy komunikat po zapisie godzin.
- Podaj wynik dla perspektywy klienta, właściciela i obu baz, także dla awarii.
