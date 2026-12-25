# Zgłoszenia online w podglądzie

Właściciel otwiera „Dzisiaj → Zgłoszenia” lub „Więcej → Zgłoszenia online”.
W „Godzinach rezerwacji online” zaznacza dni tygodnia i zakres pracy.
Po migracji wszystkie dni są wyłączone. Godziny dotyczą strefy Europe/Warsaw.

Klient wybiera usługę, ilość i dzielnicę. CRM sprawdza następne 21 dni w odstępach
30 minut od otwarcia. Klient widzi godziny od trzeciej godziny naprzód, żeby można było
potwierdzić zgłoszenie i dojechać; właściciel widzi w skrzynce wszystkie. Dni ustawowo wolne
są zamknięte, dopóki nie wybierzesz na nie obszarów. Czas wynika z ilości i normy usługi. Uwzględnia plan tygodniowy
i wyjątki kalendarza. Każda dzielnica może zarezerwować każdy otwarty dzień, a plan decyduje o cenie:
szczegóły są w [ETAP-42.md](ETAP-42.md). Pusty wyjątek wyłącza dzień. Adres służy do kontaktu i realizacji.
Jedna wizyta zajmuje najwyżej dobę, także gdy z pomyłki w ilości wychodzi kilka tygodni pracy. Gdy klienci
nie widzą żadnej wolnej godziny w ciągu 3 tygodni, skrzynka zgłoszeń mówi o tym właścicielowi.
Plan uwzględnia ustawiony bufor dojazdu, przygotowania i pakowania. Bliskie dzielnice wpływają na kolejność propozycji.

Klient wybiera godzinę lub prosi o kontakt bez wskazywania godziny. Może dołączyć jedno zdjęcie, ale nie musi (od etapu 50).
Gdy go nie ma, skrzynka przypomina właścicielowi, żeby o nie poprosił, jeśli od zdjęcia zależy cena.
Adres jest wymagany przy wyborze godziny. Samo pytanie o termin wymaga tylko dzielnicy.
Zgłoszenie czeka w kolejce. Właściciel telefonicznie uzgadnia cenę i termin.
Akceptacja ponownie sprawdza dostępność pod blokadą zapisu i tworzy zlecenie.
W przypadku zmiany terminu należy uzgodnić ją z klientem. System nie wysyła SMS.
W widoku realizacji można otworzyć załącznik. Zdjęcie klienta nie jest dokumentacją
wykonania usługi ani zdjęciem do publikacji.

## Podłączenie do strony

CRM i CMS mają działać w tej samej domenie. Adres `/crm` ustawia `deploy/nclean-crm.service.example`.
Przy domyślnym `CRM_ONLINE_PUBLIC=false` formularz i dostępność wymagają sesji właściciela.
Na serwerze ustawienie wpisuje się do `/etc/nclean-crm/secrets.properties`, po zmianie uruchom CRM ponownie.
W tym samym pliku można włączyć krótki e-mail do właściciela o każdej nowej rezerwacji: `crm.booking.email`
i skrzynka pocztowa, wzór jest w `deploy/secrets.properties.example`. W treści są dzień, godzina, usługa, dzielnica
i odnośnik do zgłoszenia, bez danych klienta. Gdy poczta nie działa, CRM próbuje znowu po minucie i po 10 minutach,
a potem co godzinę przez dwa dni. Zgłoszenie i tak czeka w skrzynce, a o awarii mówi ekran „Dziś”, aż poczta wróci.
Testy prowadź na oddzielnej bazie, po ustawieniu godzin i sprawdzeniu cennika oraz dzielnic.

Nowa strona z `handoff/CMS` ma kalendarz w szablonie. Włącza go zmienna `NCLEAN_CRM_CALENDAR=true`.
Bez niej nie ma ani kalendarza, ani przycisków „Sprawdź termin” i „Termin”. Kalendarz jest zaraz
pod pierwszym ekranem, pokazuje się bez klikania i zaczyna od rzeczy wybranych wcześniej w oknie wyceny. Wygląda tak jak reszta strony,
tak samo formularz rezerwacji w CRM. Nie dodawaj drugiego skryptu żadnym z opisanych niżej sposobów.

Formularz `/send-email` pozostaje w CMS. Zapytania z niego trafiają do CRM po włączeniu
[odczytu kontaktów](skrzynka-zapytan.md). Gdy kalendarz nie działa, strona kieruje do formularza `#Kontakt`,
a bez JavaScriptu zostaje zwykły link do `/crm/rezerwacja`.

### Tylko dawna wersja strony

Dawna strona nie zna tej zmiennej. Jeden skrypt umieszcza się w niej przed zamknięciem `body`.
Instalator przygotowuje osobną kopię szablonu do sprawdzenia i odmawia, gdy skrypt już jest:

```sh
python3 scripts/install-home-calendar.py /ścieżka/do/nclean.html /tmp/nclean-z-kalendarzem.html
```

Zamiast tego Nginx z modułem http_sub może dołączyć skrypt przez `deploy/nginx-home-calendar.conf.example`.
Wybierz tylko jedną metodę. Fragment dotyczy istniejącego `location = /` połączonego z CMS. Zachowaj nagłówki proxy,
w tym Host. Przed włączeniem sprawdź, czy CMS zwraca nieskompresowany HTML i czy strona ma dokładnie jeden skrypt kalendarza.
Moduł dokłada wtedy przycisk obok telefonu i kalendarz za sekcją wstępną `#Home`.

## Jak działa

Przegląd 21 dni strona pobiera sama, gdy klient zbliża się do kalendarza, przez `GET /crm/rezerwacja/kalendarz`.
Parametry `service`, `qty` i `area` zwracają godziny w czasie lokalnym Wrocławia.
Dodatkowe usługi można wybrać już na stronie głównej. Parametry `extra_<id>`
zawierają ilości. CRM oblicza łączny czas przed wyświetleniem terminów i ponownie
sprawdza dostępność po przejściu do formularza oraz przy zapisie. Dane osoby i zdjęcie są przesyłane dopiero przez
`POST /crm/rezerwacja` z tokenem CSRF. Właściciel akceptuje zgłoszenie w `/crm/online`.
Potwierdzenie pojawia się po udanym zapisie i przekierowaniu w tej samej sesji.
Panel i załączniki pozostają prywatne. Wejście do panelu strony z CRM opisuje [integracja-blog.md](integracja-blog.md).

## Sprawdzenie i wycofanie

Do sprawdzenia osadzenia na zapisanym HTML użyj kopii z dodanym skryptem.
Test uruchamia tylko lokalny moduł kalendarza i symuluje odpowiedzi sieciowe.

```sh
npm install --prefix /tmp/nclean-test --ignore-scripts jsdom@26.1.0
NODE_PATH=/tmp/nclean-test/node_modules node scripts/check-home-calendar.cjs /tmp/strona-z-kalendarzem.html
```

Przed publicznym uruchomieniem zweryfikuj na serwerze obie przykładowe konfiguracje
`deploy/nginx-crm-path.*.conf.example` oraz `nginx -t`. Limity IP wymagają poprawnego
adresu klienta na zaufanym proxy. Wyłącz cache formularza i dostępności. Sprawdź
informacje o przetwarzaniu danych, retencję i usuwanie zdjęć także przy odrzuceniu,
ochronę przed spamem i docelową ofertę. Klienci mogą mieć razem 50 otwartych zgłoszeń.
Od 40 skrzynka ostrzega. Wyceny przygotowane przez właściciela z zapytań nie zajmują tego limitu.

Dopiero po decyzji właściciela ustaw `CRM_ONLINE_PUBLIC=true` w CRM i `NCLEAN_CRM_CALENDAR=true` na stronie.
Aby wycofać integrację, wyłącz oba ustawienia i uruchom ponownie CRM i stronę. Historia i kolejka pozostają w bazie.
