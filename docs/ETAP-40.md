# Etap 40: panel strony w nowym wyglądzie i edytor jak gotowy wpis

Stan: gotowe w kodzie, bez publikacji. Treść w bazie i strony dla klienta się nie zmieniły.

## Co widać

Panel strony (CRM → Więcej → Strona i blog) ma ten sam wygląd co nclean.pl: litery, logo, nagłówek, przyciski i karty. Dotyczy wpisów, usług, podstron, newslettera, profilu i logowania. Styl 8-bit zostaje w CRM.

Edytor pokazuje tekst tak, jak zobaczy go klient:

- Wpis pisze się w tej samej kolejności co na blogu: tytuł, zdjęcie, treść, galeria. Wybrane zdjęcie widać od razu.
- Pole treści rośnie razem z tekstem, a pasek z przyciskami zostaje na górze ekranu.
- Starsze podstrony i wpisy mają dawny wygląd zapisany w samej treści. Edytor go nie pokazuje, tak samo jak strona. Ceny, zalety, zdjęcia i przyciski wyglądają w nim jak na stronie.
- „Tytuł w Google” i „Opis w Google” są na komputerze obok tekstu, a na telefonie prowadzi do nich link pod nagłówkiem.
- Kroki, pytania i pozycje cennika w usłudze pokazują cały tekst, a nie jedną uciętą linię.

## Jak to działa

`static/js/edytor.js` rozpoznaje części starszej treści po tych samych stylach co `PageLook.java` i na czas pisania nadaje im klasy z `site.scss`. Prawdziwe style i klasy czekają w `data-styl` i `data-klasa`. Przy zapisie i w oknie „Kod źródłowy” wracają na swoje miejsce. Treść, której nikt nie zmienił, zapisuje się co do znaku.

Zmieniając zasady w `PageLook.java`, sprawdź też funkcję `dress` w `edytor.js`.

## Poprawione po drodze

- Linki do podstron w stopce mają stałą kolejność: usługi, potem dzielnice. Dotąd zapisanie podstrony przesuwało jej link na koniec, na wszystkich stronach.
- Po nieudanym zapisie nie wisi już napis „Zapisane.” z poprzedniego razu.
- Na laptopie ostatnie pola ramki „W Google” nie chowają się już pod paskiem zapisu. Gdy pól jest więcej niż ekranu, ramka przewija się w środku.
- Długi e-mail na liście newslettera łamie się przed znakiem @, a telefon stoi obok albo pod nim.

## Usunięte

Bootstrap, jego ikony i skrypt, dawny nagłówek, dawna stopka, osobny styl logowania i drugi krój pisma. Styl panelu ma 10 KB zamiast 241 KB. `npm ci` instaluje już tylko kompilator stylów.

## Bez zmian

- Adresy, uprawnienia, formularze i baza. Nie ma migracji.
- Edytor to nadal TinyMCE z `cdn.tiny.cloud`.

## Sprawdzone

- 176 testów strony.
- Zapis w prawdziwym edytorze na wszystkich 27 podstronach i 7 wpisach: bez zmian wraca ta sama treść, a po dopisaniu słowa strona dla klienta różni się tylko tym słowem. W silniku Safari połowa tych stron, na ekranie telefonu.
- Kod źródłowy, cofanie, wyrównanie, nowy akapit i szkic po zamknięciu karty.
- Droga właściciela: nowy wpis ze zdjęciami, usługa z podglądem, szukanie, usuwanie. Chrome i silnik Safari, telefon i komputer, po 21 sprawdzeń, 0 błędów.
- Wszystkie strony z mapy witryny przed zmianą i po niej: identyczne poza kolejnością linków w stopce. `seo_guard.py`: 0 błędów, 0 uwag.
- Dostępność na 13 ekranach panelu przy szerokości 320, 360 i 1280 px: 0 uwag, nic nie przewija się w bok.

## Różnice, które zostały

- Podpisy pisane w treści wersalikami strona zamienia na zwykłe litery i stawia pod nagłówkiem. W edytorze widać je tak, jak są zapisane.
- Edytora nie sprawdzałem na prawdziwym telefonie ani z serwerem `cdn.tiny.cloud`, tylko z kopią tej samej wersji.
