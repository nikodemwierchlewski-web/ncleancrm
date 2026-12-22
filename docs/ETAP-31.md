# Etap 31: szybsza codzienna praca na telefonie

Zrobione w kodzie, bez publikacji. Bez nowej migracji.

## Co się zmieniło

- **Zdjęcia wysyłają się same.** Są osobne przyciski „przed” i „po”, dla aparatu i galerii. Zdjęcie to jedno dotknięcie zamiast 3–4. Bez zasięgu zdjęcie czeka z przyciskiem „Wyślij ponownie”.
- **Duże zdjęcia przestały być odrzucane.** Telefon zmniejsza je przed wysłaniem, więc pliki z aparatów powyżej 20 MP też się zapisują. Dotyczy to też rachunków przy paliwie i wydatkach.
- **Usunięcie zdjęcia wymaga drugiego dotknięcia**, bo zdjęcia nie da się przywrócić.
- **Zamknięcie dnia zaczyna się od braków.** Zapisany wynik, kwota i czas są zwinięte w jedną linię. Od razu widać klienta i pierwszy brak.
- **Chemia:** krótka podpowiedź mówi, jak raz zapisać standard, żeby następne zlecenia uzupełniały się same.
- **Wydatek zaczyna się od kwoty.** Rodzaj trzeba wybrać, bo dotąd domyślnie wpisywała się naprawa auta. Przebieg i sprzęt pojawiają się tylko tam, gdzie są potrzebne.
- **Dzielnica podpowiada się z adresu** albo z wcześniejszej wizyty pod tym samym adresem. Ręczny wybór zawsze zostaje. Niejasny adres nie dostaje podpowiedzi.
- Pod przyklejonymi przyciskami zapisu nie prześwituje już treść formularza.

## Poprawione przy okazji

Godzina zdjęcia i dawnego tankowania przesuwała się o godzinę, gdy serwer działał w czasie UTC. Zapisane dane były poprawne, zły był tylko wyświetlany czas.

## Sprawdzone

- 136 testów szybkich i 222 na prawdziwym PostgreSQL.
- Cztery zestawy w przeglądarce. Doszły do nich: dzielnica z adresu, zdjęcie jednym dotknięciem, utrata zasięgu, dzień od pierwszego braku i wydatek.
- Ekrany o szerokości 360, 390, 768 i 1440 px: nic nie wystaje, przyciski mają co najmniej 44 px.
- Zdjęcia 12 i 24 MP na emulowanym telefonie. Prawdziwego aparatu nie sprawdzono.

## Zostaje bez zmian

- Bez historii zleceń pierwsza kategoria usług to „Dywany i wykładziny” (kolejność alfabetyczna).
- Ustalenia dojazdu przy nowym adresie to nadal około 6 dotknięć.
