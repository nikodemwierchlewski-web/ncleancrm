/* One vocabulary for hints and short, read-only tours. No customer data is stored here. */
window.NcleanekContent = {
  tips: [
    [
      '#note-form',
      'Notatka, zadanie lub cel',
      'Memo służy luźnym ustaleniom, zadanie ma być wykonane, a cel może mieć kroki. Przypięty wpis zobaczysz w podsumowaniu. Ukończenie celu potwierdzasz świadomie.',
    ],
    [
      '#services-heading',
      'Usługi z kilku kategorii',
      'Zmiana kategorii zachowuje wybrane pozycje. Ilości i ceny wszystkich usług zobaczysz w podsumowaniu.',
    ],
    [
      '#customer-search',
      'Klient lub telefon',
      'Wyszukaj kontakt albo wpisz nowy. Sam numer nie scala klientów. Wpisanych danych nie musisz powtarzać.',
    ],
    [
      '#booking-address',
      'Adres tej wizyty',
      'Możesz poprawić adres dla tego zlecenia. Nie nadpisuje to adresu domyślnego w kartotece klienta.',
    ],
    [
      'input[name^="price_"]',
      'Cena uzgodniona',
      'Zmień cenę dla tej wizyty. Cennik i wcześniejsze zlecenia pozostaną zachowane.',
    ],
    [
      '#complete-form [name=final_total]',
      'Kwota końcowa',
      'Potwierdź rzeczywistą kwotę. Przy zapisanym podziale na usługi jego suma musi być zgodna. Wykonane zlecenie oznacza zapłaconą kwotę końcową.',
    ],
    [
      '#complete-form h3',
      'Rzeczywista chemia',
      'Wpisz pomiar, nie prognozę. Puste oznacza brak danych, a 0 — że środka nie użyto. Możesz jawnie potwierdzić brak użycia chemii.',
    ],
    [
      '#service-photo-form',
      'Zdjęcia Przed i Po',
      'Zrób zdjęcie, a wyśle się samo. Duże zdjęcia zmniejszamy przed wysłaniem. Zdjęcie HEIC z galerii zapisz najpierw jako JPEG.',
    ],
    [
      '#edit-day-areas',
      'Obszary dnia',
      'Przypisz jeden lub kilka obszarów albo pozostaw dzień bez oznaczenia. Obszar nie wyznacza automatycznie adresu zlecenia.',
    ],
    [
      '#weekly-plan-form',
      'Plan tygodnia',
      'Wskaż obszary dla dni tygodnia i datę obowiązywania. Indywidualne przypisanie dnia może być wyjątkiem od planu. Historia pozostaje zachowana.',
    ],
    [
      '#purchase-form>h2',
      'Zakup a zużycie paliwa',
      'Tankowanie dokumentuje zakup. Koszt zużycia jest liczony z odczytów i parametrów, więc rachunek nie jest drugim kosztem tej samej jazdy.',
    ],
    [
      '#cost-form',
      'Wpływ wydatku',
      'Wybierz właściwy rodzaj kosztu. Zakup chemii jest oddzielony od zużycia, a inwestycja od kosztu realizacji dnia. Rachunek ujęty miesięcznie nie nalicza się drugi raz.',
    ],
  ],
  tours: {
    costForm: [
      [
        '#cost-form [name=category]',
        'Rodzaj wydatku',
        'Wybierz właściwą kategorię. Opis formularza wyjaśnia jej wpływ na wynik.',
      ],
      [
        '#cost-form [name=amount]',
        'Kwota i dokument',
        'Wpisz faktyczną kwotę. Rachunek miesięczny oznacz zgodnie z jego wcześniejszym ujęciem.',
      ],
      [
        '#cost-form .cost-submit',
        'Sprawdź i zapisz',
        'Zapis wykonujesz samodzielnie. Jeśli jest błąd, pola i oczekujący rachunek pozostają w otwartym formularzu.',
      ],
    ],
    noteForm: [
      ['#note-form [name=kind]', 'Rodzaj wpisu', 'Memo, zadanie lub cel. Wybierz to, co chcesz zapamiętać.'],
      [
        '#note-form [name=title]',
        'Krótki tytuł',
        'Nazwij konkretnie zadanie albo myśl. Możesz przypiąć wpis do podsumowania.',
      ],
      ['#note-form [type=submit]', 'Zapis', 'Zapisujesz świadomie. Cel z krokami ukończysz osobnym potwierdzeniem.'],
    ],
    booking: [
      [
        '#booking-categories',
        'Wybierz usługi',
        'Kategorie możesz zmieniać bez utraty zaznaczeń. Dodaj ilości i sprawdź uzgodnione ceny w podsumowaniu.',
      ],
      [
        '#customer-search,#selected-customer',
        'Wybierz kontakt',
        'Znajdź klienta po nazwie lub telefonie albo uzupełnij nowy kontakt.',
      ],
      ['#booking-address', 'Sprawdź adres', 'To adres tej wizyty. Możesz go poprawić bez zmieniania kartoteki.'],
      [
        '#booking-form [type=submit]',
        'Sprawdź i zapisz',
        'Data pochodzi z wybranego dnia. Podsumowanie obejmuje wszystkie kategorie. Samouczek niczego nie zapisuje.',
      ],
    ],
    calendar: [
      [
        '.date-heading,.month-navigation',
        'Znajdź dzień',
        'Miesiąc jest widoczny na każdym urządzeniu. Dotknij dnia, aby otworzyć jego plan.',
      ],
      [
        '#agenda-title',
        'Plan dnia',
        'Pełna lista pokazuje wizyty wybranego dnia. Kliknij wpis, aby zobaczyć szczegóły.',
      ],
      ['#edit-day-areas', 'Oznacz obszary', 'Obszary są opcjonalne. Możesz wybrać kilka nazw i kolorów.'],
      [
        '.add-booking',
        'Dopisz wizytę',
        'Przycisk otwiera jeden formularz z ustawioną datą. Wypełnisz go samodzielnie po zamknięciu pomocy.',
      ],
    ],
    work: [
      [
        '#complete-form .outcome-options',
        'Potwierdź wykonanie',
        'Wskaż, czy wizyta się odbyła, została przełożona czy anulowana. Przyszłego terminu nie oznaczysz jako wykonanego.',
      ],
      [
        '#complete-form .final-price',
        'Kwota końcowa',
        'Potwierdź kwotę. Jeśli istnieje podział na usługi, popraw jego sumę lub świadomie usuń bieżący podział.',
      ],
      [
        '#complete-form h3',
        'Zmierz zużycie',
        'Prognoza pomaga planować, a tutaj zapisujesz rzeczywiste ilości lub jawne zero.',
      ],
      [
        '#photos>summary,.photo-exceptions>summary',
        'Dokumentacja',
        'Dodaj zdjęcia Przed i Po oraz notatkę albo Bez uwag. Brak zdjęcia wymaga jawnego powodu.',
      ],
    ],
    closeout: [
      ['.review-hero', 'Rzeczywiste braki', 'Przegląd dnia korzysta z tych samych zasad co szczegóły wizyty.'],
      [
        '.review-queue>summary,.review-row',
        'Właściwa wizyta',
        'Wybierz wpis, który chcesz uzupełnić. Zapis dotyczy jego ID, dnia i wersji.',
      ],
      [
        '#complete-form .outcome-options',
        'Uzupełnij dokumentację',
        'Potwierdź status, kwotę, pomiar chemii, zdjęcia i notatkę.',
      ],
      [
        'form[action="/day-closeout/close"]',
        'Sprawdź dzień',
        'Zamknięcie wymaga kompletnej dokumentacji. Wykonane zlecenia są automatycznie uznawane za zapłacone.',
      ],
    ],
    equipment: [
      [
        'main h1',
        'Sprzęt i pojazdy',
        'Kartoteka, liczniki i przeglądy. Odczyty rzeczywiste i szacunki pozostają oddzielne.',
      ],
      [
        '.equipment-panel h2',
        'Serwis',
        'Terminy ustawiasz samodzielnie. Wykonanie zapisuje historię i wyznacza kolejny próg.',
      ],
    ],
    today: [
      ['main h1', 'Dzisiaj', 'Tutaj masz główny cel, wynik firmy, wizyty z nawigacją i przypomnienia.'],
      ['.today-plan h2,.today-order-open', 'Plan pracy', 'Otwórz wizytę, żeby przejść do wykonania i dokumentacji.'],
      [
        'a[href*="/day-closeout"]',
        'Uzupełnij dzień',
        'Przejdź do braków i potwierdź zakończenie dnia po ich uzupełnieniu.',
      ],
    ],
    customers: [
      ['.search', 'Znajdź klienta', 'Wyszukiwanie obejmuje bazę. Lista ma kolejne strony.'],
      ['article.card h2', 'Kartoteka i historia', 'Otwórz kartotekę, aby sprawdzić poprzednie wizyty i ustalenia.'],
      ['a[href="/callbacks"]', 'Ponowny kontakt', 'Lista korzysta z historii wizyt. Kontakt odnotowujesz świadomie.'],
    ],
    customer: [
      ['main h1', 'Kontakt i historia', 'Tutaj są dane klienta, źródło pozyskania i jego poprzednie wizyty.'],
      [
        'main a[href^="/orders?repeat"]',
        'Kolejna wizyta',
        'Powtórzenie pomaga wykorzystać dane poprzedniej wizyty. Przed zapisem sprawdź ceny i termin.',
      ],
    ],
    services: [
      [
        'main h1',
        'Cennik i chemia',
        'Kategorie porządkują usługi. Ceny sugerowane możesz zmieniać dla konkretnego zlecenia.',
      ],
      [
        'details>summary',
        'Rozwiń konfigurację',
        'Edycja cennika nie przepisuje dawnych wycen. Standard zużycia nie jest rzeczywistym pomiarem.',
      ],
    ],
    areas: [
      [
        '.weekly-plan>summary,.weekly-plan h2',
        'Tygodniowy plan',
        'Zdefiniuj obszary dla dni tygodnia. Konkretne dni mogą mieć własne wyjątki.',
      ],
      ['#area-name', 'Nazwa i kolor', 'Podaj czytelną nazwę i kolor HEX. Kolorowi zawsze towarzyszy nazwa.'],
      ['#area-list-heading', 'Zachowaj historię', 'Dezaktywacja obszaru nie usuwa wcześniejszych przypisań.'],
    ],
    dashboard: [
      [
        '.lean-kpis',
        'Przychód i wynik',
        'Przychód obejmuje wykonane zlecenia; wykonane oznacza zapłacone. Wynik po kosztach nie jest zyskiem netto po podatkach.',
      ],
      ['.period-navigation,.period-tabs', 'Wybierz okres', 'Sprawdź podsumowanie dnia, tygodnia lub miesiąca.'],
      ['#personal-panel>summary', 'Na żądanie', 'Tutaj rozwiniesz przypięte notatki, cele i szczegóły.'],
    ],
    costs: [
      ['main h1', 'Koszty i inwestycje', 'Wydatki są w jednym miejscu. Zakup i zużycie mają różny wpływ na wynik.'],
      [
        '[data-cost-new]',
        'Dodaj wydatek',
        'Dobierz kategorię i sprawdź opis wpływu. Rachunek już ujęty miesięcznie nie nalicza się ponownie.',
      ],
    ],
    fuel: [
      [
        'main h1',
        'Tankowania',
        'Wybierz auto lub agregat. Wpisz łączny licznik, litry i kwotę z paragonu. Cena litra policzy się sama.',
      ],
      [
        '#purchase-form>h2',
        'Tankowanie',
        'Każdy wpis oznacza tankowanie do pełna. Wydatek obniży wynik firmy w dniu tankowania, tylko raz.',
      ],
      [
        '#parameters>summary',
        'Stan początkowy',
        'Zacznij od pełnych zbiorników i wpisz początkowy przebieg oraz motogodziny. Sam stan licznika nie jest kosztem.',
      ],
    ],
    notes: [
      ['main h1', 'Notatki i cele', 'Wybierz memo, zadanie lub cel. Przypięte wpisy zobaczysz w podsumowaniu.'],
      ['[data-note-new]', 'Szybki wpis', 'Cel może mieć kroki. Ukończenie celu potwierdzasz świadomie.'],
    ],
    settings: [
      ['.settings-links', 'Konfiguracja firmy', 'Tutaj edytujesz cennik, chemię, obszary i parametry.'],
      [
        '.lean-section>summary',
        'Pomoc i ruch',
        'W sekcji Wygląd i aplikacja ukryjesz ncLEANKA, ograniczysz animacje i ponownie uruchomisz pomoc.',
      ],
    ],
    more: [
      ['main h1', 'Pozostałe miejsca', 'Podsumowanie, koszty, notatki i konfiguracja mają własne miejsca.'],
      ['a[href="/settings"]', 'Ustawienia', 'Codzienną pracę zapisuj w wizytach. Tu ustawiasz parametry firmy.'],
    ],
    search: [
      ['main h1', 'Szukaj w CRM', 'Wpisz fragment kontaktu lub adresu, aby przejść do właściwego klienta albo wizyty.'],
    ],
    callbacks: [
      [
        'main h1',
        'Ponowny kontakt',
        'Lista pomaga wrócić do klientów na podstawie historii. Sprawdź ustalenia przed kontaktem.',
      ],
    ],
    fallback: [
      [
        'main h1',
        'Pomoc pod ręką',
        'Używaj znaków zapytania przy opcjach. ncLEANEK wyjaśnia zasady, ale niczego nie zapisuje za Ciebie.',
      ],
    ],
  },
};
