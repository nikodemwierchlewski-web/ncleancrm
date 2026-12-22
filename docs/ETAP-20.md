# Etap 20: publikacja sprawdzana automatycznie

Zmiany nie zostały opublikowane. Migracja bazy nie jest potrzebna.

- **GitHub testuje też stronę.** Zadanie `site` w `verify.yml` buduje style, uruchamia wszystkie testy na pustej bazie (razem z `contextLoads`, który wcześniej wymagał własnej bazy), buduje obraz i robi pełną próbę: wgranie treści, kontrola, cofnięcie, kontrola.
- **`deploy/ops/check_site.py`** sprawdza opublikowaną stronę. Tylko czyta. Obejmuje podstrony, tytuły, adresy kanoniczne, formularz, mapę strony, zdjęcia, stare adresy, logowanie, przekierowania i certyfikat.
- **Zdjęcia wpisów** pod `/images/` były wysyłane jako JSON i bez zapamiętywania w przeglądarce. Teraz mają właściwy typ, także AVIF, i są pamiętane 30 dni.
- **Obraz strony** używa `eclipse-temurin:17-jre` zamiast nierozwijanego `openjdk:17.0.1`. Wersje bibliotek stylów zapisuje `package-lock.json`. Katalog zdjęć to nadal `/app/uploads`.
