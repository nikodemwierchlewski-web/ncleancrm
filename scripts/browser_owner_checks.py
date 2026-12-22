"""Non-writing checks on an authenticated demo with a scheduled visit and an incomplete day."""
from playwright.sync_api import expect


def verify_owner_actions(page, base, visit):
    paths = {
        '/day-closeout': '.review-save button',
        '/orders': '.booking-submit button[type=submit]',
        '/fuel': '.quick-fuel-footer button',
        f'/work/{visit}?finish=true#complete-form': '.review-save button',
    }
    for path, selector in paths.items():
        page.goto(base + path)
        for width in (360, 390, 768, 1366):
            page.set_viewport_size({'width': width, 'height': 844})
            button = page.locator(selector).first
            button.click(trial=True, timeout=3000)
            assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), (width, path)

    page.set_viewport_size({'width': 390, 'height': 844})
    page.goto(base + '/today')
    # The shortcut opens the form while the page is still loading, also under /crm.
    page.locator('.today-shortcuts').get_by_text('+ Wydatek', exact=True).click()
    expect(page.locator('#cost-editor[open] #cost-form')).to_be_visible()
    page.goto(base + '/customers')
    page.locator('.customer-open').first.click()
    page.locator('.contact-actions a.primary').first.click()
    expect(page.locator('#selected-customer')).to_be_visible()
    expect(page.locator('#booking-selected-count')).to_have_text('0')
    page.locator('.booking-jump').click()
    expect(page.locator('#booking-form .booking-contact :focus')).to_have_count(1)
    page.goto(base + '/day-closeout')
    page.locator('#only-missing').click()
    expect(page.locator('.review-row:visible').first).to_be_visible()
    expect(page.locator('.review-row[data-incomplete="false"]:visible')).to_have_count(0)
