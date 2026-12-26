"""Customer booking on a phone and the owner's answer. Only for a fresh isolated synthetic installation with a public form."""
import base64
import re
from playwright.sync_api import expect


def verify_online(browser, owner, base, output, **context):
    # Bez włączonych dni klient nie widzi godzin, ale nadal może zapytać.
    phone = browser.new_context(viewport={'width': 390, 'height': 844}, locale='pl-PL', **context)
    guest = phone.new_page()
    errors = []
    guest.on('pageerror', lambda error: errors.append(error.message))
    guest.goto(base + '/rezerwacja')
    assert guest.request.get(base + '/online', max_redirects=0).status == 302

    def times(person=guest):
        person.goto(base + '/rezerwacja')
        person.select_option('[name=service]', index=1)
        person.fill('[name=qty]', '1')
        person.select_option('[name=area]', index=1)
        person.get_by_role('button', name='Sprawdź terminy').click()
        expect(person.locator('#terminy')).to_be_visible()

    def details(person, name, number):
        person.fill('[name=name]', name)
        person.fill('[name=phone]', number)

    times()
    expect(guest.locator('#terminy')).to_contain_text('Brak wolnych terminów')
    expect(guest.locator('[name=slot]')).to_have_count(1)

    owner.goto(base + '/online')
    owner.get_by_role('link', name='Włącz dni i godziny').click()
    for day in owner.locator('#online-hours input[type=checkbox]').all():
        day.check()
    owner.locator('#online-hours button').last.click()
    expect(owner.locator('body')).not_to_contain_text('Rezerwacje online są wyłączone')

    # Zła ilość w zwiniętej liście usług ma się pokazać, a nie po cichu zatrzymać formularz.
    guest.goto(base + '/rezerwacja')
    guest.select_option('[name=service]', index=1)
    guest.fill('[name=qty]', '1')
    guest.select_option('[name=area]', index=1)
    extra = guest.locator('details [name^=extra_]').first
    expect(extra).to_be_hidden()
    extra.evaluate("field => { field.value = '10000' }")
    guest.get_by_role('button', name='Sprawdź terminy').click()
    expect(extra).to_be_visible()

    # Termin wymaga adresu, a zdjęcie nie. Stary telefon nie umie go zmniejszyć, więc idzie w całości, ponad 8 MB.
    times()
    slot = guest.locator('[name=slot]:checked').input_value()
    assert slot != 'ask'
    # Gdy skrypt się nie wczyta, godziny kolejnych dni nie mogą się zlać w jedną listę bez daty.
    expect(guest.locator('#day option').first).to_have_text(re.compile(r'^\w+, \d+ \w+$'))
    expect(guest.locator('.slots b:visible')).to_have_count(0)
    plain = phone.new_page()
    plain.route('**/*.js*', lambda route: route.abort())
    times(plain)
    assert plain.locator('.slots b:visible').count() == plain.locator('.slots').count() > 1
    expect(plain.locator('#day')).to_be_hidden()
    plain.close()
    late = phone.new_page()
    times(late)
    assert late.locator('[name=slot]:checked').input_value() == slot
    details(guest, 'Klient Próbny', '500 005 198')
    assert guest.locator('#terminy').evaluate('form => !form.address.checkValidity() && form.photo.checkValidity()')
    guest.fill('[name=address]', 'Próbna 5, Wrocław')
    guest.evaluate('() => { window.createImageBitmap = undefined }')
    picture = base64.b64decode(guest.evaluate("""() => {
        const canvas = document.createElement('canvas'), draw = canvas.getContext('2d'); canvas.width = 2600;
        for (canvas.height = 1900; ; canvas.height += 400) {
            const noise = draw.createImageData(2600, canvas.height);
            for (let i = 0; i < noise.data.length; i++) noise.data[i] = i % 4 === 3 ? 255 : Math.random() * 256;
            draw.putImageData(noise, 0, 0);
            const text = canvas.toDataURL('image/jpeg', 1).split(',')[1];
            if (text.length * 3 / 4 > 8.5 * 1024 * 1024) return text;
        } }"""))
    assert 8 << 20 < len(picture) < 15 << 20, len(picture)
    file = {'name': 'IMG_0001.jpg', 'mimeType': 'image/jpeg', 'buffer': picture}
    # Zerwane pobieranie jednego skryptu nie może zostawić klienta z wyłączonym przyciskiem.
    torn = phone.new_page()
    torn.route('**/routes*.js', lambda route: route.abort())
    times(torn)
    torn.set_input_files('[name=photo]', file)
    expect(torn.get_by_role('button', name='Wyślij do akceptacji')).to_be_enabled()
    torn.close()
    guest.set_input_files('[name=photo]', file)
    # Zły numer zatrzymuje się w przeglądarce, więc wybrane zdjęcie zostaje.
    guest.fill('[name=phone]', '123')
    guest.get_by_role('button', name='Wyślij do akceptacji').click()
    expect(guest.locator('[name=phone]')).to_be_focused()
    assert 'Polski numer ma 9 cyfr' in guest.locator('[name=phone]').evaluate('field => field.validationMessage')
    assert guest.locator('[name=photo]').evaluate('field => field.files.length') == 1
    guest.fill('[name=phone]', '500 005 198')
    guest.get_by_role('button', name='Wyślij do akceptacji').click()
    expect(guest.locator('h1')).to_have_text('Dziękujemy za zgłoszenie')
    guest.reload()  # odświeżenie nie wysyła zgłoszenia drugi raz
    expect(guest.locator('h1')).to_have_text('Umów czyszczenie')

    owner.goto(base + '/online')
    card = owner.locator('article.request')
    expect(card).to_have_count(1)
    expect(card).to_contain_text('Klient Próbny')
    card.get_by_role('link', name='Zatwierdź termin').click()
    image = card.locator('img')
    image.scroll_into_view_if_needed()
    owner.wait_for_function("() => document.querySelector('article.request img').naturalWidth > 0")
    address = image.evaluate('image => image.src')
    assert guest.request.get(address, max_redirects=0).status in (302, 403)
    owner.screenshot(path=str(output / 'online-owner.png'), full_page=True)
    # Skrypt podmienia w SMS cenę na bieżącą, ale kwota brakująca do minimum nie może stać się całą ceną.
    cost = float(card.locator('[name=price]').input_value())
    assert 0 < cost < 150 and cost != 75, cost
    sms = [f'{amount:.2f} zł'.replace('.', ',') for amount in (cost, 150 - cost)]
    expect(card.locator('[data-proposal] textarea')).to_have_value(re.compile(f'Razem {sms[0]}.*za brakujące {sms[1]} wyczyścimy', re.S))
    card.get_by_role('button', name='Akceptuj i wpisz do kalendarza').click()
    expect(owner.get_by_text('Zdjęcie ze zgłoszenia ↗')).to_be_visible()

    # Ktoś inny miał otwarty ten sam termin. Dostaje jasną odpowiedź i nie wpisuje danych od nowa.
    details(late, 'Klient Spóźniony', '500005199')
    late.fill('[name=address]', 'Druga 7, Wrocław')
    # Klient zmienia zdjęcie, zanim pierwsze się przygotuje: idzie drugie, a przycisk odzyskuje swoją nazwę.
    late.evaluate('''() => {
        const real = window.createImageBitmap;
        window.createImageBitmap = async (...all) => { await new Promise(done => setTimeout(done, 1500)); return real(...all); };
    }''')
    for name in ('pierwsze.jpg', 'drugie.jpg'):
        late.set_input_files('[name=photo]', dict(file, name=name))
        expect(late.get_by_role('button', name='Przygotowuję zdjęcie…')).to_be_disabled()
    expect(late.get_by_role('button', name='Wyślij do akceptacji')).to_be_enabled()
    small = late.locator('[name=photo]').evaluate('field => [field.files[0].name, field.files[0].size]')
    assert small[0] == 'drugie.jpg' and small[1] < len(picture) / 2, small
    late.get_by_role('button', name='Wyślij do akceptacji').click()
    expect(late.locator('#terminy [role=alert]')).to_contain_text('ermin jest już niedostępny')
    expect(late.locator('#terminy [role=alert]')).to_be_in_viewport()
    assert late.locator('[name=name]').input_value() == 'Klient Spóźniony'
    assert late.locator('[name=address]').input_value() == 'Druga 7, Wrocław'
    expect(late.locator(f'[name=slot][value="{slot}"]')).to_be_disabled()

    # Samo pytanie o termin nie wymaga adresu.
    late.check('[value=ask]')
    late.fill('[name=address]', '')
    late.get_by_role('button', name='Wyślij do akceptacji').click()
    expect(late.locator('h1')).to_have_text('Dziękujemy za zgłoszenie')
    owner.goto(base + '/online')
    expect(card).to_have_count(1)
    expect(card).to_contain_text('Bez terminu')
    # Odrzucone zgłoszenie czeka w archiwum i wraca jednym kliknięciem.
    card.get_by_role('link', name='Uzupełnij adres').click()
    card.locator('summary', has_text='Odrzuć zgłoszenie').click()
    card.get_by_role('button', name='Potwierdź odrzucenie').click()
    expect(owner.locator('[role=status]').filter(has_text='Odrzucono zgłoszenie')).to_be_visible()
    expect(card).to_have_count(0)
    owner.goto(base + '/online?archive=true')
    owner.locator('#declined').get_by_role('button', name='Przywróć').click()
    expect(card).to_have_count(1)
    expect(card).to_contain_text('Klient Spóźniony')

    # Czas na dojazd i sprzęt zabiera klientom godziny tuż przy umówionej wizycie.
    def free():
        times()
        return guest.locator('[name=slot]:not(:disabled)').count()

    before = free()
    owner.locator('summary', has_text='Dojazd i sprzęt').click()
    owner.fill('[name=travel]', '60')
    owner.get_by_role('button', name='Zapisz ustawienia trasy').click()
    expect(owner.locator('summary', has_text='60 min między wizytami')).to_be_visible()
    assert 1 < free() < before

    # Plan tygodniowy: wszystkie dni zostają otwarte, a w dniach swojej dzielnicy klient płaci mniej.
    def deals():
        times()
        return guest.locator('.deal').count()

    everywhere = free()
    home, away = (guest.locator('[name=area] option').nth(place).text_content().strip() for place in (1, 2))

    def weekly(area, since=None):
        owner.goto(base + '/settings/areas')
        plan = owner.locator('#weekly-plan-form')
        for choice in plan.locator('fieldset label').all():
            choice.locator('input').set_checked(choice.locator('span').inner_text() == area)
        if since:
            plan.locator('[name=validFrom]').evaluate("(field, day) => { field.min = ''; field.value = day }", since)
        plan.get_by_role('button', name='Zapisz plan tygodniowy').click()

    weekly(away)
    expect(owner.locator('.notice[role=status]')).to_contain_text('Zapisano')
    assert free() == everywhere, 'plan nie może zabrać godzin innym dzielnicom'
    elsewhere = deals()
    assert elsewhere <= 1, 'rabat tylko przy umówionej już wizycie w tej dzielnicy'
    weekly(home, '2020-01-06')
    expect(owner.locator('.weekly-plan [role=alert]')).to_contain_text('od dziś')
    assert owner.locator('#weekly-plan-form input:checked').count() == 7, 'wybrane dni nie mogą zniknąć po błędzie'
    assert deals() == elsewhere
    weekly(home)
    expect(owner.locator('.notice[role=status]')).to_contain_text('Zapisano')
    assert free() == everywhere
    assert deals() > 5
    assert guest.evaluate('document.documentElement.scrollWidth <= innerWidth')

    # Termin wybrany w kalendarzu na stronie zajmuje jeden wiersz, a cena zmienia się razem z dniem.
    query = '&'.join(f"{field}={guest.locator(f'#terminy [name={field}]').input_value()}" for field in ('service', 'area'))
    # Jedna kanapa kosztuje mniej niż minimalne zamówienie, więc rabat widać dopiero przy dwóch.
    guest.goto(f'{base}/rezerwacja?{query}&qty=2')
    cheap = guest.locator('.slots:has(.deal) [name=slot]:not(:disabled)').last.input_value()
    guest.goto(f'{base}/rezerwacja?{query}&qty=1&preferred={cheap}#terminy')
    expect(guest.locator('#terminy .price')).to_contain_text(re.compile(r'Cena od 150\szł\. To minimalne'), use_inner_text=True)
    guest.goto(f'{base}/rezerwacja?{query}&qty=2&preferred={cheap}#terminy')
    when, price = guest.locator('.when'), guest.locator('#terminy .price')
    expect(when.locator('summary')).to_contain_text(cheap[11:])
    expect(guest.locator('#day')).to_be_hidden()
    expect(guest.locator('[name=name]')).to_be_in_viewport()
    expect(price).to_contain_text(re.compile(r'od 216\szł zamiast 240\szł'), use_inner_text=True)
    when.locator('summary').click()
    guest.check('[value=ask]')
    expect(when.locator('summary')).to_contain_text('Zapytam o inny termin')
    expect(price).to_contain_text(re.compile(r'Cena od 240\szł\.'), use_inner_text=True)
    expect(price).not_to_contain_text('zamiast', use_inner_text=True)

    # Klient tylko zapytał. Gdy właściciel ustala z nim dzień w dzielnicy, rabat i gotowy SMS są pod ręką.
    owner.goto(base + '/online')
    card.get_by_role('link', name='Uzupełnij adres').click()
    card.locator('.request-details [name=address]').first.fill('Druga 7, Wrocław')
    card.get_by_role('button', name='Zapisz miejsce').click()
    tick, sms = card.locator('[name=nearDiscount]'), card.get_by_role('link', name='SMS do klienta')
    expect(tick).to_be_hidden()
    expect(sms).to_have_attribute('href', re.compile(r'^sms:\+48500005199\?&body=.*120'))
    card.get_by_label('Dzień wizyty').select_option(cheap[:10])
    card.locator('select[name=time]').select_option(cheap)
    expect(tick).to_be_checked()
    expect(sms).to_have_attribute('href', re.compile(r'108%2C00.*rabatem%2010%25'))
    expect(card.locator('[data-near-discount]')).to_contain_text('Z adresu nie wynika, jaka to dzielnica')
    tick.uncheck()
    expect(sms).not_to_have_attribute('href', re.compile('rabatem'))
    tick.check()
    # Po obejrzeniu zdjęcia właściciel podnosi cenę, a wiadomość i rabat idą za nią.
    card.locator('.accept [name=price]').fill('150')
    expect(card.locator('[data-near-discount]')).to_contain_text(re.compile(r'zapłaci 135,00\szł zamiast 150,00\szł'))
    expect(sms).to_have_attribute('href', re.compile(r'Razem%20135%2C00%20z.*rabatem%2010%25'))
    owner.screenshot(path=str(output / 'online-discount.png'), full_page=True)
    card.get_by_role('button', name='Akceptuj i wpisz do kalendarza').click()
    expect(owner.locator('body')).to_contain_text('rabat 10% za dzielnicę')
    expect(owner.locator('body')).to_contain_text(re.compile(r'135,00\szł'))
    assert not errors, errors
    phone.close()
    print('PASS online booking: closed days, hidden wrong amount, photo over 8 MB, private photo, taken slot, question only, decline and restore, travel time, weekly area plan, one-line time, discount and text message after an inquiry', flush=True)
