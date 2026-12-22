# Etap 28: pranie materacy

Zrobione w kodzie, bez publikacji.

## Dlaczego

Ludzie szukają we Wrocławiu prania materacy osobno, a strona miała o nim tylko jeden akapit na stronie mebli. Kanapy, narożniki, fotele i krzesła zostają na wspólnej stronie mebli, żeby strony nie konkurowały ze sobą.

## Co się zmieniło

- **Nowa strona `/wroclaw/pranie-materacy-wroclaw`**: cena, co napisać w zapytaniu, co da się usunąć, przebieg prania, przygotowanie, schnięcie i pytania. Treść w `handoff/CMS/content/pranie-materacy-wroclaw.html`, tytuł i opis w `pages.json`.
- **Linki** ze strony mebli (dwa), strony dywanów, stopki i opisu na stronie głównej. Link z opisu prowadzi do nowej strony dopiero, gdy ona istnieje. Wcześniej otwiera materace na stronie mebli.
- **Formularz** otwiera się z wybranym „Pranie materaca”. W CRM widać, że klient przyszedł z tej strony.
- **Strona mebli**: nagłówek „Pranie foteli i krzeseł Wrocław” i dokładniejszy opis tej usługi. Nagłówek o materacach nie powtarza już tytułu nowej strony.

Cena „od 80 zł” i zasady dojazdu są takie same jak na stronie mebli. Strona rusza bez zdjęć, bo nie ma jeszcze potwierdzonych zdjęć prania materaca.

## Wgranie

Razem z pozostałą treścią, krok z `cms_content.py apply` w `deploy/PUBLIKACJA.md`. Polecenie `undo` usuwa tę stronę i przywraca poprzednie wersje pozostałych.

## Sprawdzone lokalnie

- 73 testy strony, próba publikacji i cofnięcia na pustej bazie: 51 z 51 sprawdzeń z treścią, 40 z 40 bez niej.
- 320, 390, 768 i 1280 px: nic nie wystaje, automatyczny test dostępności bez uwag.
- Zapytanie wysłane ze strony materacy trafiło do CRM z usługą i źródłem.
- Telefon, wolne łącze: LCP 0,9 s, CLS 0.

## Do sprawdzenia przez właściciela

Porady na stronie: rodzaje materacy, plamy, które wsiąkły głęboko, pleśń, przygotowanie i schnięcie.
