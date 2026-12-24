---
name: nclean-cms
description: Publiczna strona nclean.pl, mobilny layout, kontakt, treści usługowe, panel właściciela, blog, zdjęcia, cennik i dostępność.
---

# CMS i konwersja

Zadanie — $ARGUMENTS

1. W handoff/CMS sprawdź src/main/resources/templates, scss, kontrolery i content. Ustal faktyczne źródło konkretnych danych, w tym pages.json, posts.json, uslugi.json, zamiany.json, pliki HTML, wpisy PostgreSQL i magazyn zdjęć. Zachowaj treść zmienioną ręcznie przez właściciela. Nie nadpisuj jej pakietem startowym. Przeczytaj docs/ETAP-34.md i docs/ETAP-35.md.
2. Zacznij od telefonu. Pierwszy ekran pokazuje usługę, Wrocław i potwierdzony obszar dojazdu, „Poproś o wycenę”, telefon 696 857 244 i „Sprawdź termin”. Sprawdź tel:+48696857244. Zachowaj jeden nagłówek, nawigację, stopkę i czytelną typografię na głównej, usługach, osiedlach, blogu i wpisach.
3. Przekaż wybraną usługę i ilość z cennika do kontaktu i kalendarza. Utrzymaj istniejącą integrację formularza i dostępny kontakt przy awarii widgetu. Testuj brak wymaganych danych, sukces i awarię z zachowaniem pól. Sprawdź zgody z docs/ETAP-27.md.
4. Używaj wyłącznie potwierdzonych cen, gwarancji, opinii i realizacji. Zachowaj oryginalny znak, litery, proporcje i kolor logo. Preferuj zweryfikowany wektor. Przy koniecznej rekonstrukcji sprawdź SVG i raster w nagłówku mobilnym. Obrazy od właściciela zachowuj zgodnie ze zgodą. Nowe ilustracje i edycje wykonuj w ChatGPT lub Codexie przez ImageGen, bez Canvy. Jeśli brak dostępu, opisz potrzebny kadr i użyj istniejącego potwierdzonego materiału. Ilustracja nie może udawać realizacji.
5. Sprawdź autoryzację właściciela, tworzenie i edycję wpisu ze zdjęciem, unikalny slug, polskie znaki, wylogowanie i anonimowy odczyt. Czytelnik nie powinien otrzymać kontrolek administracyjnych. Utrzymaj POST i CSRF przy zmianach danych.
6. Zbuduj SCSS zgodnie z CI. Sprawdź nawigację klawiaturą, galerie, menu, kontrast, fokus, błędy i szerokość 360 px. Przy zmianach adresów lub treści wykonaj kontrolę nclean-seo. Podaj dotknięte URL-e, źródła treści i wyniki.
