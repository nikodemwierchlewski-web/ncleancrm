# Etap 15: szybkość, nagłówek i blog

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

## Szybkość

Pomiar lokalny obu wersji na tych samych zdjęciach, emulacja telefonu, wolne łącze, procesor spowolniony czterokrotnie, mediana z trzech prób. Liczb nie porównywać wprost z tabelą z etapu 12, bo tam mierzono żywą stronę.

| Strona | LCP przed | LCP po | CLS po | Pobrane przed | Pobrane po |
| --- | --- | --- | --- | --- | --- |
| Główna | 4,6 s | 1,2 s | 0 | 1887 kB | 825 kB |
| Meble | 2,7 s | 1,0 s | 0 | 1207 kB | 157 kB |
| Blog | 3,2 s | 1,0 s | 0 | 1691 kB | 341 kB |
| Wpis | 3,5 s | 1,2 s | 0 | 1566 kB | 202 kB |

- Style i skrypty są kompresowane przez aplikację. HTML nadal kompresuje serwer pośredniczący.
- Czcionka Montserrat ma ten sam wygląd i waży 14 kB zamiast 394 kB. Strony publiczne pobierają tylko używane ikony, `nclean-icons.css`. Nowa ikona na stronie publicznej wymaga dopisania jej do tego zestawu.
- Bootstrap i Swiper są serwowane z własnej domeny.
- Adres pliku zawiera skrót treści, więc po wdrożeniu odwiedzający od razu widzą nowy wygląd.
- Miniatury zdjęć: `/uploads/mini/320/…` w galeriach i `/uploads/mini/800/…` na blogu. Powstają przy pierwszym otwarciu, w katalogu tymczasowym. Oryginały się nie zmieniają. 123 zdjęcia z galerii ważą 2,3 MB zamiast 11,2 MB. Powiększenie pokazuje oryginał.

## Nagłówek i strona główna

- W nagłówku jest zawsze telefon i „Poproś o wycenę”, na telefonie „Wycena”.
- Główny nagłówek „Pranie tapicerki Wrocław” jest widoczny, wcześniej był ukryty. Pod nim „Poproś o wycenę” i telefon. „Sprawdź termin” dochodzi po włączeniu kalendarza.
- Link do formularza przewija dokładnie do formularza. Wcześniej zatrzymywał się za wysoko.
- Usunięte ukryte dane kontaktowe z innym telefonem i starym Instagramem.
- Usunięta opinia „Jan Kowalski, Wczoraj”. Wyglądała na tekst wzorcowy, a link prowadził do posta innej osoby.
- Link do mapy prowadzi do wizytówki NCLEAN zamiast starej nazwy.
- Powtórzone ID usunięte. Jeżeli w Menedżerze tagów Google jest reguła dla ID `whatAreWeDoingButton`, zmienić ją na klasę o tej samej nazwie.
- Strony błędów mają menu, telefon i „Poproś o wycenę”.

## Blog

- Wyszukiwarka, sortowanie i kolejne strony działają na `/blog`. Wcześniej prowadziły na stronę główną.
- Najnowsze wpisy są pierwsze.
- Jeden H1 na stronę. Nagłówki H1 z treści wpisu wyświetlają się jako H2, treść w bazie się nie zmienia.
- Tagi pochodzą z danego wpisu. Okno usuwania wpisu widzi tylko zalogowana osoba.
- Wyniki wyszukiwania mają `noindex`. Nieużywany adres `/blog/posts` daje 404 zamiast 500.

## Sprawdzone lokalnie

- 59 testów CMS i odbiór CMS + CRM na pustych bazach, bez błędów.
- Strona główna, meble, blog, wpis i strona błędu od 320 do 1280 px: nic nie wystaje, menu, galerie, okna usług, formularz i blog działają.
- Pełny test `contextLoads` nadal wymaga bazy. Wyglądu stron panelu nie sprawdzano osobno, poza edytorem wpisu w teście odbioru.

## Po publikacji

1. Otworzyć jedną galerię na telefonie i sprawdzić miniatury oraz powiększenie.
2. Sprawdzić, czy odpowiedź dla pliku `nclean-….css` ma `Content-Encoding: gzip`.
3. Powtórzyć pomiar LCP i CLS na żywej stronie.
