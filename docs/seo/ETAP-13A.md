# Etap 13a: jeden adres strony i poprawne kody

Zmiany są w `handoff/CMS`. Nie zostały opublikowane. Migracja bazy nie jest potrzebna.

| Obszar | Zachowanie |
| --- | --- |
| `www.nclean.pl` | 301 na `https://nclean.pl` z zachowaniem ścieżki i parametrów. Formularze (POST) nie są przekierowywane. |
| Stare adresy usług | Mapa z `ETAP-12.md`, jedno przekierowanie. Dywany prowadzą tymczasowo (302) na stronę główną. |
| Ukośnik na końcu i `;jsessionid` | 301 na czysty adres. Sesja działa tylko przez ciasteczko. |
| Nieznany adres | 404 w `/wroclaw/`, `/blog/`, `/account/` i wszędzie poza panelem. Adresy panelu nadal prowadzą do logowania. |
| `robots.txt` | Wskazuje mapę strony. |
| `sitemap.xml` | Tylko prawdziwe strony. Data zmiany jest podana przy wpisach, bo tylko tam jest znana. |
| Strona główna | Krótki tytuł, nowy opis, `canonical`. `/blog` też ma `canonical`. |
| Logowanie, profil i panel | Nagłówek `X-Robots-Tag: noindex`. |

Kod: `SeoFilter`, `SitemapController`, `WebSecurityConfig`. Testy: `SeoTest`, `CrmBridgeTest`.

## Przed publikacją

1. Sprawdzić, czy serwer pośredniczący przekazuje do aplikacji nazwę `www.nclean.pl` w nagłówku `Host`. Jeśli nie, ustawić to przekierowanie na serwerze.
2. Dodać nową publiczną ścieżkę do `PUBLIC_READ`, jeśli taka powstanie. Bez tego da 404.
3. Po publikacji sprawdzić 32 adresy z mapy i stare adresy, potem zgłosić mapę w Search Console.
