/*
 * Skąd przyszedł odwiedzający i którą stronę otworzył najpierw.
 * Bez cookies i bez zapisu w przeglądarce: informacja przechodzi w klikniętym linku
 * jako parametr _z, od razu znika z paska adresu i trafia tylko do wysłanego formularza
 * oraz do dziennej sumy kliknięć w numer telefonu.
 */
(() => {
  'use strict';
  const FORMAT = /^[A-Z_]{1,12}~\/[A-Za-z0-9/._%-]{0,199}$/;
  const page = new URL(location.href);
  const query = page.searchParams;

  function channel() {
    const tag = name => (query.get('utm_' + name) || '').toLowerCase();
    const source = tag('source');
    if (['gclid', 'gbraid', 'wbraid'].some(key => query.has(key))
      || (/google|adwords/.test(source) && /^(cpc|ppc|paid)/.test(tag('medium')))) return 'GOOGLE_ADS';
    if (/(^|[^a-z])(gbp|gmb|mapy|maps|wizytowka)([^a-z]|$)/.test([source, tag('medium'), tag('campaign')].join(' ')))
      return 'GOOGLE_MAPS';
    if (query.has('fbclid') || /^(fb|ig|facebook|instagram|meta)([^a-z]|$)/.test(source)) return 'META';
    let from = null;
    try { from = new URL(document.referrer); } catch { /* brak adresu poprzedniej strony */ }
    if (from?.origin === location.origin) return null;
    const host = from?.hostname || '';
    if (/^maps\.google\./.test(host) || host === 'com.google.android.apps.maps'
      || (/^(www\.)?google\./.test(host) && from.pathname.startsWith('/maps'))) return 'GOOGLE_MAPS';
    if (/^((www|m)\.)?google\.[a-z.]{2,6}$/.test(host) || host === 'com.google.android.googlequicksearchbox') return 'GOOGLE_SEO';
    if (/(^|\.)(bing|duckduckgo|ecosia|qwant|yahoo|yandex|startpage)\.[a-z.]{2,6}$|^search\.brave\.com$/.test(host)) return 'SEARCH';
    if (/(^|\.)(facebook|instagram|messenger|fb)\.com$/.test(host)) return 'META';
    if (source === 'google') return 'GOOGLE_SEO';
    return host || source ? 'WEBSITE' : 'DIRECT';
  }

  let origin = history.state?.ncleanOrigin || null;
  const carried = query.get('_z');
  if (carried !== null) {
    query.delete('_z');
    if (FORMAT.test(carried)) origin = carried;
    history.replaceState({ ...history.state, ncleanOrigin: origin }, '', page);
  }
  if (!origin) {
    const found = channel();
    if (found) origin = found + '~' + location.pathname;
  }
  const known = FORMAT.test(origin || '');

  // Zdarzenia dla Google Tag Managera, bez danych klienta.
  const report = event => (window.dataLayer = window.dataLayer || []).push({ event });
  if (document.querySelector('[data-zapytanie-wyslane]')) report('nclean_zapytanie');
  document.addEventListener('click', event => {
    if (!event.target.closest?.('a[href^="tel:"]') || history.state?.ncleanCalled) return;
    // Najwyżej raz na otwartą stronę, także po odświeżeniu.
    history.replaceState({ ...history.state, ncleanCalled: true }, '');
    report('nclean_telefon');
    navigator.sendBeacon?.('/crm/rezerwacja/telefon', new URLSearchParams({ _z: known ? origin : 'UNKNOWN~' }));
  });
  if (!known) return;

  // Okno wyceny (wycena.js) powstaje dopiero po dotknięciu i samo dopisuje źródło.
  window.ncleanZrodlo = origin;
  for (const field of document.querySelectorAll('form.contactForm [name=origin]')) field.value = origin;

  function carry(event) {
    const link = event.target.closest?.('a[href]');
    if (!link || link.origin !== location.origin || link.hasAttribute('download')) return;
    const samePage = link.pathname === location.pathname && link.search === location.search;
    if (samePage || !/^\/($|blog(\/|$)|wroclaw\/|polityka-prywatnosci$|cennik$|crm\/rezerwacja$)/.test(link.pathname)) return;
    const original = link.getAttribute('href');
    const target = new URL(link.href);
    target.searchParams.set('_z', origin);
    link.href = target;
    // Przywracamy zwykły adres, żeby skopiowany link nie niósł źródła innej osoby.
    setTimeout(() => link.setAttribute('href', original));
  }
  document.addEventListener('click', carry, true);
  document.addEventListener('auxclick', carry, true);
})();
