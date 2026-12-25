# Etap 30: cennik CRM zgodny ze stroną

Zrobione w kodzie, bez publikacji. Migracja V39.

## Co się zmieniło

- **Pięć usług ze strony doszło do cennika CRM:** poduszka tapicerowana 10 zł, gondola / wózek / fotelik 50 zł, tylna kanapa auta 100 zł, dywanik samochodowy 25 zł, wykładzina podłogowa auta 80 zł.
- **Polerowanie pary reflektorów: 200 zł zamiast 150 zł.** Strona i właściciel podają 200–300 zł, więc wycena z CRM wychodziła za niska.
- Lista z cennika na stronie wypełnia teraz w wycenie także te usługi.

## Czego migracja nie rusza

- Cen wpisanych ręcznie. Reflektory zmieniają się tylko wtedy, gdy nadal mają przykładowe 150 zł.
- Podobnych usług, które właściciel dodał, wyłączył albo usunął. Wtedy nowa pozycja nie powstaje.
- Zapisanych zleceń i wycen. Mają własne kwoty.

## Różnice, które zostają

Od V41 już ich nie ma, zob. [etap 44](ETAP-44.md). Tabela pokazuje stan z etapu 30.

Ceny na stronie są „od”, a w CRM są ceny proponowane. Można je zmienić w Ustawienia → Cennik i chemia.

| Usługa | Strona | CRM na start |
| --- | --- | --- |
| Krzesło | od 15 zł | 30 zł |
| Fotel | od 70 zł | 90 zł |
| Kanapa 2/3-osobowa | od 120 zł | 180 zł |
| Narożnik mały, duży, U | od 120, 160, 180 zł | jedna pozycja, 250 zł |
| Materac | od 80 zł | 120 zł, jedna strona |
| Fotel samochodowy | od 50 zł | 60 zł |
| Komplet tapicerki auta | od 200 zł | 250 zł |
| Całe wnętrze auta | od 300 zł | 400 zł |
| Bagażnik, dywan, wykładzina | 80 zł, 20 i 15 zł/m² | tak samo |

Czas pracy nowych usług (10–45 minut) to szacunek. Służy tylko do planowania godzin.

## Sprawdzone

- Migracja na świeżej bazie i na bazie ze zmianami właściciela.
- 136 testów szybkich i 221 na prawdziwym PostgreSQL.
