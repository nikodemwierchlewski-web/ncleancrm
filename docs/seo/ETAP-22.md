# Etap 22: blog

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

## Wygląd i działanie

- **Wpis na telefonie:** zdjęcie, tytuł, tekst, wycena, a na końcu galeria i profile. Wcześniej galeria i tagi były przed tekstem. Na komputerze galeria zostaje z boku.
- **Pod wpisem** są ceny danej usługi, „Poproś o wycenę” i „Zobacz też” z innymi wpisami. Ceny pochodzą ze strony usługi. Przy ciężarówce nie ma cen, bo cennik dotyczy aut osobowych.
- **Lista wpisów:** opisy zamiast uciętego początku tekstu, linki do usług. Wyszukiwarka, sortowanie i numery stron pojawiają się dopiero, gdy wpisy nie mieszczą się na jednej stronie.
- **Brakujące zdjęcia** nie są pokazywane w galerii. Dotyczy `1000000615.jpg`.
- **Udostępnianie:** strona główna, podstrony i wpisy mają dane do podglądu linku na Facebooku. Wpisy pokazują swoje zdjęcie.

## Treść wpisów

Zmiany są w `handoff/CMS/content/posts.json`, razem z poprzednimi tytułami i opisami. Wgrywa je i cofa `cms_content.py` razem ze stronami. Adresy i daty wpisów zostają.

- Nowe tytuły i opisy sześciu wpisów w Google.
- Wpisy o fotelach samochodowych i o ciężarówce prowadzą do tapicerki samochodowej, a nie meblowej.
- Zwykła wielkość liter w nagłówkach, bez „storytelling” i „case study”.
