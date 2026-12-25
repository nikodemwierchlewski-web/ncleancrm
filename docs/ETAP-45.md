# Etap 45: zdjęcia osiedli, dzień z rabatem i mniej powtórzeń

Stan: gotowe w kodzie, bez publikacji. Bez nowej migracji, najbliższa wolna to V42.

## Zdjęcia osiedli

- Każda z 20 stron osiedli ma sekcję z 3 zdjęciami, własnym nagłówkiem, krótkim tekstem i podpisami. Żadne zdjęcie nie powtarza się na dwóch stronach.
- Zdjęcia to kopie tych, które już są na stronie. Nazwa pliku zawiera osiedle i to, co widać, np. `pranie-tapicerki-olbin-fotelik-po-praniu.jpg`.
- Lista jest w `handoff/CMS/content/zamiany.json`, pole `photos` strony: nazwa osiedla, nagłówek, tekst i pliki `[nowa nazwa, dawna nazwa, opis, podpis]`.
- Kopie robi `cms_content.py photos KATALOG_UPLOADS`. Obraz zostaje co do bajta. Dane z telefonu (EXIF, XMP, IPTC) znikają, a w ich miejsce wchodzi opis, autor (NCLEAN) i prawa. Bez daty i bez położenia.
- Miniatury dostają ten sam opis. `ThumbnailService` przenosi tylko opis zapisany przez nas, więc dane z telefonu nigdy nie trafią do miniatury.
- Pod zdjęciami jest „Zdjęcia z naszych prac we Wrocławiu i okolicach”. Zniknęły napisy w rodzaju „Realizacja NCLEAN, Biskupin”, bo nie wiadomo, gdzie zrobiono dane zdjęcie.
- Zniknęły też dwa błędne opisy: na Biskupinie i Ołbinie zdjęcie auta było opisane jako kanapa.

Google bierze pod uwagę przede wszystkim opis alternatywny (alt), tekst obok zdjęcia i, w mniejszym stopniu, nazwę pliku: https://developers.google.com/search/docs/appearance/google-images. O opisie EXIF ta dokumentacja nie mówi jako o czynniku pozycji, więc nie należy po nim oczekiwać wzrostu.

## Strony osiedli

- W pierwszym ekranie jest „10% taniej, gdy tego dnia pracujemy w okolicy” i najbliższy taki dzień z wolną godziną. Datę wpisuje `site.js` z `/crm/rezerwacja/kalendarz`. Link otwiera kalendarz z zaznaczonym osiedlem. Bez CRM i bez JavaScriptu zostaje zasada z linkiem, a przy wyłączonym kalendarzu blok znika.
- Pod cenami są trzy prawdziwe opinie i link do profilu w Google. Wybiera je `Opinions.forPage`, nie przypisujemy ich do osiedla.
- Powtarzane fragmenty zniknęły albo dostały własną treść: schnięcie, przygotowanie, praca bez wynoszenia i pod blokiem. Najbardziej podobna para stron ma teraz 14% wspólnych fragmentów, wcześniej 43%.
- 17 stron osiedli dostało własne pytania i odpowiedzi (`questions` w `zamiany.json`): przebieg wizyty, stare plamy, kiedy efekt jest ograniczony. Dzięki temu po skróceniu żadna strona osiedla nie traci więcej niż ćwierć dawnych słów. `seo_guard.py` względem żywej strony: 0 błędów na stronach osiedli i usług.

## Strona główna

- Sprzątanie jest w jednej sekcji (`#Sprzatanie`). Kafelek usługi do niej prowadzi, a opis pracy jest pod kartami „Dla domu” i „Dla firm”. Dawne kotwice `#OfertaIndywidualna` i `#OfertaDlaFirm` działają.
- Przy opiniach jest „Ponad 100 opinii 5★ w Google”, tak jak na stronach usług. Właściciel potwierdził 25.12.2026, że opinii w Google jest ponad 100. Tekst jest w `fragments/opinions.html`.

## CRM

Kwota i „zł” w wycenie nie rozdzielają się już między wierszami.

## Wdrożenie

Kolejność w `deploy/PUBLIKACJA.md`, krok 6: najpierw `photos`, potem `apply`. Bez pierwszego polecenia strony osiedli nie miałyby zdjęć. `check_site.py` to wykryje.
