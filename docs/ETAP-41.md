# Etap 41: sześć nowych wpisów na blog

Stan: gotowe w paczce treści, bez publikacji. Dotychczasowe strony, wpisy i ich adresy się nie zmieniają.

| Wpis | Adres | Prowadzi do |
| --- | --- | --- |
| Domowe sposoby na plamy na kanapie: co działa, a co je utrwala | `/blog/domowe-sposoby-na-plamy-na-kanapie` | kanapy i narożniki |
| Pasta do zębów na reflektory: działa czy to mit? | `/blog/pasta-do-zebow-na-reflektory` | reflektory |
| Jak wyczyścić fotelik samochodowy i nie zepsuć pasów | `/blog/jak-wyczyscic-fotelik-samochodowy` | tapicerka meblowa |
| Jak wyczyścić krzesła tapicerowane, żeby nie zostały zacieki | `/blog/jak-wyczyscic-krzesla-tapicerowane` | tapicerka meblowa |
| Kierownica szara i lepka? Często to brud, a nie zużycie | `/blog/jak-wyczyscic-kierownice-w-samochodzie` | auta |
| Sprzedajesz samochód? 7 miejsc, które kupujący sprawdzi od razu | `/blog/jak-przygotowac-samochod-do-sprzedazy` | auta |

- **Bez konkurowania z podstronami usług.** Wpisy odpowiadają na pytania „jak” i „czy”. Frazy z usługą i Wrocławiem zostają przy podstronach, a wpisy do nich linkują.
- **Tylko prawdziwe zdjęcia** z galerii strony. „Przed” i „Po” są tam, gdzie widać tę samą rzecz. Nie podajemy dzielnicy ani klienta.
- **Dobre nazwy zdjęć.** `cms_content.py photos KATALOG_UPLOADS` kopiuje je na serwerze pod nowymi nazwami. Dawne pliki zostają, bo korzystają z nich inne strony i Google. Samych zdjęć nie ma w repozytorium.
- **Fakty o firmie** (ceny, dojazd, metoda) są takie jak na podstronach usług. Porady ogólne każą najpierw sprawdzić metkę albo instrukcję producenta.

Wszystkie wpisy wgrywa krok 6 z [instrukcji publikacji](../deploy/PUBLIKACJA.md). Można je też dodawać po jednym, podając adres na końcu polecenia `apply`.
