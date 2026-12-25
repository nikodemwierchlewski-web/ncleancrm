# Etap 42: kalendarz od razu na stronie i 10% taniej w dniu dzielnicy

Stan: gotowe w kodzie, bez publikacji. Bez migracji.

## Co widzi klient

Kalendarz jest na stronie głównej zaraz pod pierwszym ekranem i pokazuje się bez klikania. Klient widzi 3 tygodnie, wolne dni i dzielnice, w których wtedy pracujemy. Po dotknięciu swojej dzielnicy dni z ceną niższą o 10% robią się żółte. Dalej jest kolejność jak w kalendarzu CleanWhale: dzień, godzina, usługa i jeden przycisk „Rezerwuj”. Dane i zdjęcie są dopiero po nim. Kwoty „od” doszły w [etapie 44](ETAP-44.md). Rzeczy zaznaczone wcześniej w wycenie są już wpisane.

## Kiedy jest rabat

1. Dzień jest w CRM przypisany do dzielnicy klienta, w planie tygodniowym albo ręcznie.
2. Albo w tym dniu jest już zatwierdzona wizyta online w tej dzielnicy. Takie dni dochodzą same.

Dzielnica liczy się dokładnie: sąsiednia nie daje rabatu. Zwykłe zlecenie włącza rabat tylko wtedy, gdy ma w CRM wybraną dzielnicę trasy.

## Zmiana zasady planu

Dawniej plan ukrywał dzień przed klientami z innych dzielnic. Teraz widzą go w zwykłej cenie. Dzień bez żadnego obszaru ustawionego ręcznie, święto i wyłączony dzień tygodnia dalej są zamknięte.

## Cena

CRM sam odejmuje 10% od każdej pozycji, gdy klient wysyła zgłoszenie z godziną w takim dniu. Strona nie przesyła ceny. W „Zgłoszeniach” widać informację o rabacie i niższą kwotę, a właściciel może ją zmienić. Pytanie bez godziny nie ma jeszcze rabatu. Gdy potem uzgodnisz dzień w dzielnicy klienta, CRM podpowie rabat przy akceptacji, zob. [etap 44](ETAP-44.md). Po zmianie dnia sprawdź cenę.

Wysokość rabatu jest w `Offer.NEAR_DISCOUNT`. Teksty „10%” na stronie głównej i w ustawieniach CRM są wpisane osobno.

## Wdrożenie

Najpierw CRM, potem strona. W CRM ustaw plan tygodniowy dzielnic i godziny rezerwacji. Bez planu wszystkie wolne dni są w zwykłej cenie, dopóki nie zatwierdzisz pierwszej wizyty.
