# Etap 21: strony dzielnic

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

- **Ceny i wycena.** Na 20 stronach dzielnic i na liście dzielnic nie było cen ani „Poproś o wycenę”. Teraz zaraz za wstępem jest ramka z cenami mebli i samochodu, dojazdem gratis i dwoma przyciskami do formularza z wybraną usługą.
- **Ceny są w jednym miejscu.** Ramka czyta je z kafelków `nclean-facts` na górze stron tapicerki meblowej i samochodowej. Po zmianie ceny w panelu na tych stronach zmienia się też na dzielnicach. Bez kafelków ramka pokazuje same przyciski.
- **Teksty nie dla klientów.** Zdania o „hubie”, „klastrze” i „linkowaniu wewnętrznym” zastąpił zwykły opis. Zamiany są w `handoff/CMS/content/zamiany.json`, wgrywa je i cofa `cms_content.py` razem ze stronami usług. Reszta treści dzielnic zostaje bez zmian.
- **Kontrola.** `check_site.py` sprawdza też wszystkie strony dzielnic.
