# NcleanCMS


07.05.2026

After reported some errors our team are fixing errors below:

1. Błąd thymeleaf w dodatkowych podstronach: 
    EL1007E: Property or field 'documentTitle' cannot be found on null
    This error provides wrong Exception in results that can move us to false conviction that URL handling is wrong.
-> Rozwiązujemy ten problem poprzez walidację pola documentTitle aby nigdy nie był pusty.

2. Brak uprawnień przy procesowaniu formularzy:
    Invalid CSRF token found
    Błąd jest spowodowany tym że użytkownik ma nową sesję ze starymi tokenami w formularzach POST.
-> Rozwiązaliśmy ten problem poprzez dodanie CustomCsrfAccessDeniedHandler i w momencie jego wystąpienia użytkownik zostaje wylogowany i przeniesiony na strone logowania ze stosownym komentarzem aby zalogował się ponownie i tokeny wygenerowały się jeszcze raz.

3. Podstrony które pokazują użytkownikowi ile utworzył podstron i innych obiektów nie listują się.
    - NcleanAdditionalPagesAdmin: Po naciśnięciu nie wyświetla się dalsza część tabelii
-> Rozwiązaliśmy ten problem poprzez odpowiednie ustawienie atrybutu href w paginacji.


Dodatkowo dodaliśmy:
0. Nclean Strona Główna
    0.1. Sekcja Najczęściej Wybierane:
     -> Nowy Model w Bazie danych
     -> Nowe repozytorium w bazie danych
     -> Nowy serwis w bazie danych
     -> Nowy kontroler
     -> Dodanie pathow w security
     -> Update linkow w pasku nawigacyjnym
     -> Dodanie podstron: admin, new, edit
     -> Edycja strony głównej
1. Nclean Podstrony (AdditionalPages)
    1.1. Walidacja AdditionalPages na Nclean:
        -> Pole documentTitle, documentDescription, documentKeywords nie może być puste!

    1.2. Zmieniono wyświetlanie templatek
        -> Usunięto: Nagłówek H1 model, div opakowywujący,image model, button model.
    1.3. Dodano nowe funkcje zapisu i edycji podstron.