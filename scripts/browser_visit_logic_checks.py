"""Non-writing checks on the seeded demo, with a scheduled visit and customer."""
from playwright.sync_api import expect


def verify_visit_logic(page, base, planned, customer):
    page.set_viewport_size({'width': 390, 'height': 844})
    page.goto(f'{base}/work/{planned}')
    expect(page.locator('#complete-form [type=submit]')).to_be_hidden()
    expect(page.locator('#complete-form [data-skip]')).to_be_visible()
    expect(page.locator('summary', has_text='Zmień termin lub status')).to_have_count(0)
    page.locator('#complete-form [value=MOVED]').check()
    expect(page.locator('#complete-form [type=submit]')).to_have_text('Przełóż zlecenie')
    page.locator('#complete-form [value=UNKNOWN]').check()
    page.goto(f'{base}/orders?forCustomer={customer}')
    form = page.locator('#booking-form')
    expect(form.locator('#booking-customer')).to_have_value(str(customer))
    form.locator('#change-customer').click()
    for field in ('customer', 'name', 'address', 'phone', 'customer_version'):
        expect(form.locator(f'[name={field}]')).to_have_value('')
    form.locator('.service-search input').fill('naroz')
    plus = form.locator('.service-line:visible button').last
    plus.click()
    form.locator('[data-scope]').click()
    note = form.locator('[name=note]')
    expect(note).to_have_value('Narożnik · 1 szt.')
    plus.click()
    expect(note).to_have_value('Narożnik · 2 szt.')
    note.fill('Własne ustalenia')
    plus.click()
    expect(note).to_have_value('Własne ustalenia')
    expect(page.locator('.brand span')).to_have_css('font-family', 'Pixelify, ui-monospace, monospace')
