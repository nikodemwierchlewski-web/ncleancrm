# Etap 29: cennik z liczeniem

Zrobione w kodzie, bez publikacji.

## Dlaczego

Ludzie szukają cen prania tapicerki we Wrocławiu, a ceny były rozłożone na cztery strony. Klient nie widział jednej sumy, a właściciel przepisywał rzeczy z wiadomości do wyceny.

## Co się zmieniło na stronie

- **Nowa strona `/cennik`**: wszystkie ceny mebli, aut, dywanów i reflektorów. Klient zaznacza rzeczy, widzi sumę „od”, a gotowa lista trafia do formularza.
- **Ceny są te same co na stronach usług.** Cennik powstaje z nich sam. Po zmianie ceny na stronie usługi zmienia się też cennik, osobnej edycji nie ma.
- Pozycje bez kwoty („Indywidualnie”, „Do wyceny”) można zaznaczyć. Suma pokazuje wtedy „+ wycena”.
- **Linki do cennika** w menu, w stopce i pod usługami na stronie głównej. Opis strony głównej w Google podaje ceny mebli.
- Bez JavaScriptu zostaje zwykły cennik i formularz.

## Co się zmieniło w CRM

- **Wycena zapytania wypełnia ilości z listy klienta** i pokazuje te usługi na górze. Ceny są z cennika CRM.
- Rzeczy, których nie da się dopasować na pewno, są w zdaniu „Dodaj ręcznie”. Na przykład materac, bo strona nie mówi, czy z jednej, czy z obu stron, albo skóra z wyceną indywidualną.
- Pary nazw „strona i CRM” są w `PickedServices.java`. Test pilnuje, że nazwy ze strony istnieją. Usługa wyłączona lub przemianowana w CRM trafia do „Dodaj ręcznie”.

## Wgranie

Nic dodatkowego. Strona działa od razu po uruchomieniu nowej wersji, także przed wgraniem treści.

## Sprawdzone lokalnie

- 74 testy strony, 136 testów CRM i testy wyceny na prawdziwym PostgreSQL.
- Próba publikacji i cofnięcia na pustej bazie: 54 z 54 sprawdzeń z treścią, 43 z 43 bez niej.
- 320, 390, 768, 1000 i 1280 px: nic nie wystaje, automatyczny test dostępności bez uwag, menu w jednym wierszu.
- Cała droga: wejście z Google, zaznaczenie rzeczy, wysłanie, zapytanie w CRM, wycena z wypełnionymi ilościami. Błędny numer telefonu i powrót „wstecz” nie gubią listy.
- Telefon, wolne łącze: LCP 0,9 s, CLS 0.
