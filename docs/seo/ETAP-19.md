# Etap 19: tapicerka samochodowa i dojazd gratis

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

## Strona tapicerki samochodowej

Plik `handoff/CMS/content/pranie-tapicerki-samochodowej-wroclaw.html`, adres bez zmian.

- Ceny, „Dojazd gratis” i „Poproś o wycenę” są w pierwszej części strony. Cennik jest zaraz pod nią, wcześniej był czwarty. Ceny są takie same jak na obecnej stronie.
- Obok telefonu jest „Poproś o wycenę”. Formularz ma wtedy zaznaczone pranie tapicerki samochodowej.
- Główne zdjęcie „przed i po” na obecnej stronie nie istnieje na serwerze (404). W jego miejscu jest drugie zdjęcie z tej samej strony, które działa.
- Tytuł: `Pranie tapicerki samochodowej Wrocław – od 50 zł | NCLEAN`. Poprzedni: `Pranie tapicerki samochodowej Wrocław – bez prądu i wody | NCLEAN`.
- Strona główna i stopka prowadzą teraz do tej strony. Wcześniej strona główna do niej nie linkowała.

## Pozostałe strony

- „Dojazd gratis” na stronie głównej, stronach mebli, dywanów i reflektorów oraz w opisach dla Google. Potwierdzone przez właściciela 22 grudnia 2026.
- Na telefonie „Poproś o wycenę” jest wyżej na stronach mebli i reflektorów.
- Linki w stopce nie łamią słów w środku.

## Sprawdzenie

- 62 testy strony bez błędów.
- Pięć stron w 320, 390, 768 i 1280 px: nic nie wychodzi poza ekran, wszystkie zdjęcia się wczytują. Automat dostępności przy 390 px bez uwag.
- `cms_content.py`: plan, wgranie i cofnięcie czterech stron na pustej bazie.
- 230 zdjęć na 32 publicznych stronach: brakuje dwóch. Drugie to `/uploads/1000000615.jpg` we wpisie „pranie tapicerki nie zawsze jest takie proste”, trzeba je wgrać ponownie albo usunąć z wpisu w panelu.

## Do potwierdzenia przez właściciela

Ceny na stronie i w początkowym cenniku CRM różnią się: fotel samochodowy od 50 zł i 60 zł, komplet od 200 zł i 250 zł.
