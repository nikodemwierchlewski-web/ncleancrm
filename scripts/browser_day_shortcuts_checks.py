"""The owner's day on a phone: known district, one-tap photos, missing data first and a quick expense."""
import base64
from uuid import uuid4
from playwright.sync_api import expect

PNG = base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAIAAAACUFjqAAAAFUlEQVR4nGPccfcXA27AhEduBEsDACFJAqNlg1pJAAAAAElFTkSuQmCC')


def verify_day_shortcuts(page, base, output):
    page.set_viewport_size({'width': 390, 'height': 844})
    page.goto(base + '/settings/services')
    # A service without a chemistry standard: the visit stays incomplete until the owner says something about it.
    service = page.locator('.service-card').nth(2).get_attribute('data-service-id')
    page.goto(base + '/orders')
    form = page.locator('#booking-form')
    day = form.locator('[name=day]').input_value()
    address, district = form.locator('#booking-address'), form.locator('[name=route_district]')

    def chosen():
        return district.evaluate('e=>e.selectedOptions[0].textContent')
    address.fill('Wiosenna 3, Ołtaszyn')
    assert chosen() == 'Krzyki', chosen()
    # A street that only sounds like a neighbourhood, or two different ones, never decide.
    for unclear in ('Gajowicka 10', 'Gaj, Popowice'):
        address.fill(unclear)
        assert chosen() == 'Bez przypisania', (unclear, chosen())
    district.select_option(label='Śródmieście')
    address.fill('Wiosenna 3, Ołtaszyn')
    assert chosen() == 'Śródmieście', 'the owner chose a district and it was replaced'

    token = form.locator('[name=_csrf]').input_value()
    krzyki = district.locator('option', has_text='Krzyki').get_attribute('value')
    booked = page.request.post(base + '/orders', form={
        '_csrf': token, 'calendar': '1', 'token': str(uuid4()), 'day': day, 'starts': '07:00', 'name': 'Skróty dnia QA',
        'phone': '500007001', 'address': 'Zwykła 7, Wrocław', 'customer_type': 'PRIVATE', 'source': 'GOOGLE',
        'note': 'Ustalenia skrótów', 'route_district': krzyki, 'qty_' + service: '1', 'price_' + service: '120'})
    assert booked.ok, (booked.status, booked.text()[:200])
    visit = str(booked.json()['id'])
    page.goto(base + '/orders')
    form.locator('#customer-search').fill('500007001')
    form.locator('#customer-results button').first.click()
    expect(address).to_have_value('Zwykła 7, Wrocław')
    assert chosen() == 'Krzyki', 'the earlier visit there had a district'
    form.locator('#change-customer').click()
    assert chosen() == 'Bez przypisania', chosen()

    # An address corrected on the visit stays there: the customer's card keeps its own. A second window cannot undo it.
    other = page.context.new_page()
    for window, street in ((page, 'Poprawiona 8, Wrocław'), (other, 'Stara karta 9, Wrocław')):
        window.goto(base + '/work/' + visit)
        window.locator('#visit-address>summary').click()
        window.locator('#visit-address [name=address]').fill(street)
    page.locator('#visit-address [name=district]').select_option(label='Fabryczna')
    page.get_by_role('button', name='Zapisz dane wizyty', exact=True).click()
    page.wait_for_url('**/work/' + visit + '?contactSaved=1')
    other.get_by_role('button', name='Zapisz dane wizyty', exact=True).click()
    expect(other.locator('#visit-address .session-form-error')).to_contain_text('zmienił się')
    expect(other.locator('#visit-address [name=address]')).to_have_value('Stara karta 9, Wrocław')
    other.close()
    page.goto(base + '/work/' + visit)
    expect(page.locator('#visit-address [name=address]')).to_have_value('Poprawiona 8, Wrocław')
    expect(page.locator('#visit-address [name=district] option:checked')).to_have_text('Fabryczna')
    page.get_by_role('link', name='Klient', exact=True).click()
    expect(page.locator('main')).to_contain_text('Zwykła 7, Wrocław')

    # The photo goes out by itself. Without a connection it waits and nothing else can be saved over it.
    page.goto(base + '/work/' + visit + '?finish=true&return_to=today')
    page.locator('#photos').evaluate('e=>e.open=true')
    page.get_by_label('Zrób zdjęcie przed', exact=True).set_input_files({'name': 'image.png', 'mimeType': 'image/png', 'buffer': PNG})
    status = page.locator('#photos .photo-status').first
    expect(status).to_contain_text('Zapisano zdjęcie przed')
    page.context.set_offline(True)
    page.get_by_label('Zrób zdjęcie po', exact=True).set_input_files({'name': 'image.png', 'mimeType': 'image/png', 'buffer': PNG})
    expect(status).to_have_text('Brak połączenia. Niezapisane zdjęcia: 1.')
    page.context.set_offline(False)
    page.get_by_role('button', name='Wyślij ponownie', exact=True).click()
    expect(page.locator('[data-photo-counts]')).to_have_text(' · Przed 1 · Po 1')
    # Camera names carry no time, so the CRM adds it and can measure the visit.
    expect(page.locator('#photos .photo-grid')).not_to_contain_text('nierozpoznany')

    page.locator('#complete-form').get_by_role('button', name='Potwierdź wykonanie i kwotę', exact=True).click()
    page.wait_for_url('**/today?date=**')
    # Missing data opens first: the saved outcome and amount are folded, the customer and the first gap share one screen.
    page.goto(base + '/day-closeout?date=' + day + '&order=' + visit + '#current-review')
    known = page.locator('.completion-known')
    expect(known.locator('summary').first).to_contain_text('Wykonana · 120,00 zł')
    assert not known.evaluate('e=>e.open')
    expect(page.locator('.usage-review')).to_have_attribute('open', 'open')
    for selector in ('.editor-heading h2', '.usage-review>summary'):
        box = page.locator(selector).bounding_box()
        assert 0 <= box['y'] and box['y'] + box['height'] <= 844, (selector, box)
    known.locator('summary').first.click()
    page.locator('#complete-form [name=final_total]').fill('')
    known.locator('summary').first.click()
    page.locator('#complete-form [type=submit]').click()
    assert known.evaluate('e=>e.open'), 'a wrong amount must not hide in the folded part'
    page.locator('#complete-form [name=final_total]').fill('125')
    page.locator('#complete-form [name=chem_0]').select_option('ZERO')
    page.locator('#complete-form [name=no_notes]').check()
    with page.expect_navigation(wait_until='load'):
        page.locator('#complete-form [type=submit]').click()
    assert visit in page.request.get(base + '/day-closeout?date=' + day).text()
    expect(page.locator('.closeout-missing', has_text='Skróty dnia QA')).to_have_count(0)

    # Amount, kind, save. The name is suggested and the kind is always the owner's decision.
    page.goto(base + '/today')
    page.locator('.today-shortcuts').get_by_text('+ Wydatek', exact=True).click()
    cost = page.locator('#cost-form')
    expect(cost.locator('[name=amount]')).to_be_focused()
    cost.locator('[name=amount]').fill('48.90')
    cost.get_by_role('button', name='Zapisz wydatek', exact=True).click()
    expect(page.locator('#cost-editor')).to_be_visible()
    cost.locator('[name=category]').select_option('MATERIAL')
    expect(cost.locator('[name=title]')).to_have_value('Materiały eksploatacyjne')
    expect(cost.locator('[name=asset_id]')).to_be_hidden()
    cost.locator('[name=category]').select_option('EQUIPMENT_SERVICE')
    expect(cost.locator('[name=asset_id]')).to_be_visible()
    cost.locator('[name=category]').select_option('MATERIAL')
    for width in (360, 390, 768, 1440):
        page.set_viewport_size({'width': width, 'height': 844})
        assert cost.evaluate('e=>e.scrollWidth<=e.clientWidth'), width
    page.screenshot(path=str(output / 'day-shortcuts-expense.png'))
    cost.get_by_role('button', name='Zapisz wydatek', exact=True).click()
    expect(page.locator('#cost-editor')).not_to_be_visible()
    expect(page.locator('.expense-row', has_text='Materiały eksploatacyjne')).to_contain_text('48,90')
    print('PASS day shortcuts: district from address or earlier visit, address corrected on the visit, photo on one tap and after a lost connection, missing data first, quick expense.', flush=True)
