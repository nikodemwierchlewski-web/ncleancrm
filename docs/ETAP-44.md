# Etap 44: poprawki po audycie

Stan: gotowe w kodzie, bez publikacji. Migracja V41, najbliższa wolna to V42.

## Ceny

Strona i CRM mają te same ceny „od”. Klient widzi je w liście usług i przy przycisku „Rezerwuj”. W dniu z rabatem jest też niższa kwota, np. „od 108 zł zamiast 120 zł”.

V41 zmienia w CRM tylko ceny przykładowe, których nikt nie ruszał. Dodaje „Narożnik duży” (160 zł) i „Narożnik w kształcie U” (180 zł), a „Narożnik” zostaje jako mały. Ceny wpisane przez właściciela oraz zapisane wizyty i wyceny się nie zmieniają.

Skutek: nowa wycena w CRM zaczyna się od najniższej ceny. Po obejrzeniu zdjęcia trzeba ją podnieść, gdy praca jest większa.

`check_site.py` porównuje po publikacji ceny kalendarza z cennikiem i wypisuje uwagę, gdy się różnią.

## Rezerwacja

- Usługi idą według kategorii, a w niej od najczęściej wybieranych. Kolejność jest w `OnlineService.services()`.
- Termin wybrany w kalendarzu zajmuje w formularzu jeden wiersz z przyciskiem „Zmień”. Od razu widać pola na dane.

## Zgłoszenia w CRM

- Klient zapytał bez terminu, a ty uzgadniasz z nim dzień w jego dzielnicy: przy akceptacji pojawia się „Odejmij 10%” z gotową kwotą. Pole jest zaznaczone, chyba że cena była już obniżona. Serwer sprawdza dzień jeszcze raz i nie odejmie rabatu dwa razy.
- „SMS do klienta” otwiera na telefonie gotową wiadomość z ceną i terminem. Treść zmienia się razem z ceną, terminem i rabatem. CRM sam nic nie wysyła.
- Gdy zgłoszenie ma rabat, a z adresu nie wynika dzielnica, CRM o tym mówi i daje link do mapy. Dzielnicy nie zgaduje.
- W „Dzisiaj” nowe zgłoszenia idą od najnowszych, z godziną. Czekające na odpowiedź dalej od najstarszych.

## Strona

- Osiedla: Kleczków, Szczytniki, Bartoszowice, Gądów, Osobowice, Rędzin, Świniary, Zawidawie, Poświętne, Rynek. Każda strona dzielnicy wybiera w kalendarzu właściwy obszar.
- Tytuły dłuższe niż ok. 600 pikseli straciły dopisek „| NCLEAN”. Słowa, których ludzie szukają, zostały. Tytuł strony głównej jest bez zmian, bo w widocznej części ma całą frazę.
- Ponowna wysyłka formularza chowa stary komunikat o błędzie, strzałki przy opiniach gasną na końcach, `/favicon.ico` działa, a logowanie do CRM ma `noindex`.

## Wdrożenie

Najpierw CRM, potem strona. Po V41 obejrzyj Ustawienia → Cennik i chemia.
