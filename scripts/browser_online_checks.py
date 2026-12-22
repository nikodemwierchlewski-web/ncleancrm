"""Run only on an isolated CRM with online hours enabled and an empty pending queue."""
from playwright.sync_api import expect


def verify_online(owner, guest, base, service, area, photo):
    guest.goto(f'{base}/rezerwacja?service={service}&area={area}&qty=1')
    slot = guest.locator('[name=slot]:checked').input_value()
    assert slot != 'ask'
    guest.fill('[name=name]', 'Test formularza DEMO')
    guest.fill('[name=phone]', '500005198')
    guest.fill('[name=address]', 'Adres demonstracyjny')
    assert guest.locator('[name=photo]').evaluate('f=>f.required && !f.checkValidity()')
    guest.set_input_files('[name=photo]', photo)
    guest.click('#terminy button')
    expect(guest.locator('h1')).to_have_text('Dziękujemy za zgłoszenie')
    owner.goto(base + '/online')
    card = owner.locator('article.request')
    expect(card).to_have_count(1)
    card.get_by_role('link', name='Zatwierdź termin').click()
    image = card.locator('img')
    expect(image).to_be_visible()
    url = image.evaluate('img=>img.src')
    assert guest.request.get(url, max_redirects=0).status in (302, 403)
    assert owner.request.get(url).headers['content-type'] == 'image/jpeg'
    card.get_by_text('Akceptuj i wpisz do kalendarza').click()
    expect(owner.get_by_text('Zdjęcie ze zgłoszenia ↗')).to_be_visible()
    guest.goto(f'{base}/rezerwacja?service={service}&area={area}&qty=1')
    expect(guest.locator(f'[name=slot][value="{slot}"]')).to_be_disabled()
    guest.check('[value=ask]')
    assert not guest.locator('[name=photo]').evaluate('f=>f.required')
