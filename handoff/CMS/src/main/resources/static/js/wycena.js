/*
 * Szybka wycena: zaznaczanie rzeczy z cennika, okno „Poproś o wycenę” i wysyłka bez przeładowania strony.
 * Bez JavaScriptu zostaje zwykły cennik, formularz i dawna droga z przekierowaniem.
 * CRM czyta wiersze „• nazwa × ilość” (PickedServices.java), ich zapis musi się zgadzać.
 */
(() => {
  'use strict';
  const MOST = 999;
  // To samo minimum ma kalendarz w CRM (Offer.java) i opis w cenniku.
  const LEAST = 150;
  const pl = number => number.toLocaleString('pl-PL', { maximumFractionDigits: 2, useGrouping: false });
  const money = number => number.toLocaleString('pl-PL', { minimumFractionDigits: number % 1 ? 2 : 0, maximumFractionDigits: 2 }) + ' zł';
  // Zdarzenia dla Google Tag Managera, bez danych klienta. Każde najwyżej raz na otwartą stronę.
  const reported = new Set();
  function report(event) {
    if (reported.has(event)) return;
    reported.add(event);
    (window.dataLayer = window.dataLayer || []).push({ event });
  }

  /** Formularz z wierszami cennika, które leżą w tym samym miejscu strony. */
  function start(root) {
    const form = root.querySelector('form.contactForm');
    if (!form) return;
    const rows = [...root.querySelectorAll('[data-nazwa]')];
    const { message, offer } = form.elements;
    const area = form.querySelector('[data-dzielnica]');
    const alert = form.querySelector('[data-blad]');
    const button = form.querySelector('[type=submit]');
    const label = button.textContent;
    const bar = root.querySelector('.priceSum');
    const list = root.querySelector('[data-lista]');
    const empty = root.querySelector('[data-pusto]');
    let picked = [], total = '', formReached = false, ownOffer = Boolean(offer.value), sending = false;

    // Z JavaScriptem wystarczą telefon i imię, resztę można ustalić w rozmowie.
    message.required = false;
    form.querySelector('[data-dzielnica-pole]').hidden = false;
    const place = document.querySelector('[data-okolica]')?.dataset.okolica;
    if (place && !area.value) area.value = place;

    function amount(row) {
      const value = Number(row.querySelector('input').value.replace(/\s/g, '').replace(',', '.'));
      if (!(value > 0)) return 0;
      const precision = row.dataset.jednostka === 'm²' ? 100 : 1;
      // Dopłata w procentach jest jedna na całe zamówienie.
      return Math.min(Math.round(value * precision) / precision, row.dataset.procent ? 1 : MOST);
    }

    // Procent liczymy od ceny prania z tego samego cennika. Skóry się nie pierze. Bez prania dopłata jest do wyceny.
    function cost({ row, count }) {
      const { od, procent, usluga } = row.dataset;
      if (!procent) return count * Number(od || 0);
      const washing = picked.filter(item => item.row.dataset.usluga === usluga && !/skór/i.test(item.row.dataset.nazwa))
        .reduce((all, item) => all + item.count * Number(item.row.dataset.od || 0), 0);
      return Math.round(washing * procent) / 100;
    }

    function update() {
      picked = rows.map(row => ({ row, count: amount(row) })).filter(item => item.count > 0);
      for (const row of rows) row.classList.toggle('picked', picked.some(item => item.row === row));
      const sum = picked.reduce((all, item) => all + cost(item), 0);
      const open = picked.some(item => !cost(item));
      // Mniejsze zamówienie kosztuje tyle, ile minimalne. Z pozycją do wyceny suma i tak jeszcze wzrośnie.
      const least = sum > 0 && sum < LEAST && !open;
      total = sum ? 'od ' + money(least ? LEAST : sum) + (open ? ' + wycena' : '') : 'Do wyceny';
      for (const line of root.querySelectorAll('[data-suma]')) {
        line.hidden = !picked.length || (line === bar && formReached);
        line.querySelector('output').textContent = total;
        const note = line.querySelector('[data-uwaga]');
        note.dataset.uwaga ||= note.textContent;
        note.textContent = least ? 'To minimalne zamówienie. Możesz dodać coś jeszcze.' : note.dataset.uwaga;
      }
      list?.replaceChildren(...picked.map(item => {
        const { row, count } = item, value = cost(item);
        const line = document.createElement('li'), price = document.createElement('strong');
        line.append(row.dataset.nazwa + (row.dataset.procent ? `, +${row.dataset.procent}%` : ` × ${pl(count)}${row.dataset.jednostka === 'm²' ? ' m²' : ''}`), price);
        price.textContent = value ? 'od ' + money(value) : 'do wyceny';
        return line;
      }));
      if (empty) empty.hidden = picked.length > 0;
      // Kalendarz z CRM zaczyna od tego, co klient już wybrał.
      window.ncleanWybrane = picked.map(({ row, count }) => [row.dataset.nazwa, count]);
      if (!ownOffer) offer.value = picked.length ? picked[0].row.closest('[data-usluga]').dataset.usluga : '';
      if (picked.length) report('nclean_lejek_start');
    }

    function text() {
      const lines = picked.map(({ row, count }) => `• ${row.dataset.nazwa} × ${pl(count)}${row.dataset.jednostka === 'm²' ? ' m²' : ''}\n`);
      return ((lines.length ? 'Z cennika:\n' + lines.join('') + `Razem ${total}, cena orientacyjna.\n` : '')
        + (area.value.trim() ? `Dzielnica: ${area.value.trim()}\n` : '') + message.value.trim()).trim()
        || 'Bez opisu. Szczegóły do ustalenia przez telefon.';
    }

    function show(error, fields = {}) {
      alert.textContent = error;
      alert.hidden = !error;
      let first = null;
      for (const field of form.querySelectorAll('input[name], textarea[name]')) {
        const note = field.id && document.getElementById(field.id + '-error');
        if (!note) continue;
        note.textContent = fields[field.name] || '';
        field.toggleAttribute('aria-invalid', Boolean(fields[field.name]));
        if (fields[field.name]) field.setAttribute('aria-invalid', 'true');
        if (fields[field.name] && !first) first = field;
      }
      if (first) {
        const closed = first.closest('details:not([open])');
        if (closed) closed.open = true;
        first.focus();
      } else if (error) alert.scrollIntoView({ block: 'center' });
    }

    function sent() {
      report('nclean_zapytanie');
      const chosen = window.ncleanWybrane;
      window.ncleanOkolica = area.value.trim();
      const box = form.closest('[data-wycena-tresc]');
      const done = box.querySelector('template[data-wyslane]').content.cloneNode(true).firstElementChild;
      form.replaceWith(done);
      for (const row of rows) row.querySelector('input').value = 0;
      update();
      // Po wysłaniu nadal można od razu wybrać termin na te same rzeczy.
      window.ncleanWybrane = chosen;
      box.dispatchEvent(new CustomEvent('wyslane', { bubbles: true }));
      done.focus({ preventScroll: true });
      done.scrollIntoView({ block: 'center' });
    }

    root.addEventListener('click', event => {
      const change = event.target.closest('[data-zmiana]');
      if (!change) return;
      const row = change.closest('[data-nazwa]'), input = row.querySelector('input');
      input.value = pl(Math.max(0, Math.min(MOST, amount(row) + Number(change.dataset.zmiana))));
      update();
      // Przycisk „mniej” znika razem z ilością, więc kursor przechodzi na „dodaj”.
      if (!amount(row)) row.querySelector('[data-zmiana="1"]').focus();
      else if (row.dataset.procent) row.querySelector('[data-zmiana="-1"]').focus();
    });
    root.addEventListener('input', event => {
      if (event.target.closest('.priceQty')) update();
      if (event.target === offer) ownOffer = true;
    });
    // Błędna ilość po wyjściu z pola pokazuje to, co naprawdę liczymy.
    root.addEventListener('change', event => {
      if (event.target.closest('.priceQty')) event.target.value = pl(amount(event.target.closest('[data-nazwa]')));
    });
    root.addEventListener('focusin', event => {
      if (event.target.closest('.priceQty input')) event.target.select();
      if (event.target.name === 'telephone' || event.target.name === 'name') report('nclean_lejek_kontakt');
    });
    // Błąd w zwiniętej części otwiera ją, inaczej przeglądarka milczy.
    form.addEventListener('invalid', event => {
      const closed = event.target.closest('details:not([open])');
      if (closed) closed.open = true;
    }, true);

    form.addEventListener('submit', async event => {
      event.preventDefault();
      if (sending) return;
      sending = true;
      button.setAttribute('aria-disabled', 'true');
      button.textContent = 'Wysyłam…';
      // Komunikat z poprzedniej próby nie dotyczy już tej wysyłki.
      show('');
      const data = new FormData(form);
      data.set('message', text());
      if (window.ncleanZrodlo) data.set('origin', window.ncleanZrodlo);
      const stop = new AbortController(), timer = setTimeout(() => stop.abort(), 30000);
      try {
        const response = await fetch(form.action, { method: 'POST', body: data, headers: { 'X-Nclean': 'wycena' }, signal: stop.signal });
        const answer = await response.json().catch(() => ({}));
        if (response.ok && answer.ok) return sent();
        if (answer.fields) show('Sprawdź dane w formularzu. Zapytanie nie zostało wysłane.', answer.fields);
        else if (response.status === 429) show('Za dużo prób. Spróbuj ponownie za minutę albo zadzwoń: 696 857 244.');
        else show('Nie udało się wysłać zapytania. Spróbuj ponownie albo zadzwoń: 696 857 244.');
      } catch {
        show('Nie udało się wysłać zapytania. Sprawdź internet i spróbuj ponownie albo zadzwoń: 696 857 244.');
      } finally {
        clearTimeout(timer);
        sending = false;
        button.removeAttribute('aria-disabled');
        button.textContent = label;
      }
    });

    if (bar) {
      // Pasek z sumą znika przy formularzu i nie wchodzi pod okno zgody na cookies.
      new IntersectionObserver(([entry]) => {
        formReached = entry.isIntersecting || entry.boundingClientRect.top < 0;
        update();
      }).observe(form);
    }
    update();
  }

  for (const root of document.querySelectorAll('[data-wycena-strona], [data-wycena-tresc]'))
    if (!root.parentElement.closest('[data-wycena-strona]')) start(root);

  // Kalendarz jest na stronie głównej. Z innych stron wybrane rzeczy i dzielnica jadą do niego w adresie.
  document.addEventListener('click', event => {
    const link = event.target.closest?.('a[href$="#nc-termin"]');
    if (!link) return;
    window.ncleanOkolica = [...document.querySelectorAll('[data-dzielnica]')].map(field => field.value.trim()).find(Boolean)
      || window.ncleanOkolica || document.querySelector('[data-okolica]')?.dataset.okolica || '';
    if (link.pathname === location.pathname) return;
    const query = new URLSearchParams();
    for (const [name, count] of window.ncleanWybrane || []) query.append('wybrane', `${name}*${count}`);
    if (window.ncleanOkolica) query.set('dzielnica', window.ncleanOkolica);
    link.search = query;
  }, true);

  // Okno wyceny otwiera się z każdego linku „Poproś o wycenę”. Gdy coś zawiedzie, link działa zwyczajnie.
  if (!window.HTMLDialogElement) return;
  const windows = new Map();
  let dialog = null, body = null;

  function load(key) {
    if (!windows.has(key)) {
      const stop = new AbortController(), timer = setTimeout(() => stop.abort(), 8000);
      windows.set(key, fetch('/cennik?okno=1' + (key ? '&usluga=' + encodeURIComponent(key) : ''), { signal: stop.signal })
        .then(response => response.ok ? response.text() : Promise.reject(response.status))
        .catch(error => { windows.delete(key); throw error; })
        .finally(() => clearTimeout(timer)));
    }
    return windows.get(key);
  }

  function quoteLink(event) {
    const link = event.target.closest?.('a[href]');
    if (!link || link.origin !== location.origin || link.hash !== '#Kontakt') return null;
    return link.hasAttribute('data-wycena') || new URL(link.href).searchParams.has('usluga') || link.closest('[data-tresc]') ? link : null;
  }
  const keyOf = link => new URL(link.href).searchParams.get('usluga') || '';

  function build() {
    dialog = document.createElement('dialog');
    dialog.className = 'sheet';
    dialog.setAttribute('aria-labelledby', 'okno-tytul');
    dialog.innerHTML = `
      <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><path class="roofFill" d="M0 100V88L50 6l50 82v12z"/><path class="roofLine" d="M0 88 50 6l50 82" vector-effect="non-scaling-stroke"/></svg>
      <div class="sheetIn">
        <div class="sheetTop"><h2 id="okno-tytul" tabindex="-1" autofocus>Poproś o wycenę</h2>
          <button type="button" aria-label="Zamknij" data-zamknij><i class="i i-close"></i></button></div>
        <div data-okno></div>
      </div>`;
    document.body.append(dialog);
    body = dialog.querySelector('[data-okno]');
    dialog.addEventListener('click', event => {
      const link = event.target.closest('a[href]');
      if (event.target === dialog || event.target.closest('[data-zamknij]')
        || (link && link.hash && link.pathname === location.pathname)) dialog.close();
    });
    // Przycisk „Wstecz” w telefonie zamyka okno zamiast wychodzić ze strony.
    dialog.addEventListener('close', () => { if (history.state?.ncleanOkno) history.back(); });
    window.addEventListener('popstate', () => { if (dialog.open) dialog.close(); });
    dialog.addEventListener('wyslane', () => { dialog.dataset.gotowe = ''; windows.clear(); });
  }

  /** To, co klient już wpisał i zaznaczył, przechodzi do okna następnej usługi. */
  function keep() {
    const form = body.querySelector('form.contactForm');
    if (!form || 'gotowe' in dialog.dataset) return () => {};
    const fields = ['telephone', 'name', 'email', 'message'].map(name => [name, form.elements[name].value]);
    const place = form.querySelector('[data-dzielnica]').value;
    const counts = [...body.querySelectorAll('.priceRow.picked')].map(row => [row.dataset.nazwa, row.querySelector('input').value]);
    return () => {
      const next = body.querySelector('form.contactForm');
      for (const [name, value] of fields) next.elements[name].value = value;
      next.querySelector('[data-dzielnica]').value = place;
      for (const row of body.querySelectorAll('[data-nazwa]')) {
        const count = counts.find(([name]) => name === row.dataset.nazwa);
        if (count) row.querySelector('input').value = count[1];
      }
    };
  }

  /** „Dodaj” przy pozycji na stronie usługi: okno otwiera się z tą pozycją na górze. */
  function add(name) {
    const row = name && [...body.querySelectorAll('[data-nazwa]')].find(item => item.dataset.nazwa === name);
    if (!row) return;
    let first = body.querySelector('.pickFirst');
    if (!first) {
      first = document.createElement('ul');
      first.className = 'pickFirst';
      body.querySelector('.groups, .sumLine').before(first);
    }
    first.prepend(row);
    if (!row.classList.contains('picked')) row.querySelector('[data-zmiana="1"]').click();
    // Klient już wybrał, więc reszta listy zwija się i numer telefonu jest od razu pod spodem.
    const groups = body.querySelector('.groups');
    for (const other of [...first.children].filter(item => groups && !item.classList.contains('picked'))) {
      let group = [...groups.querySelectorAll('details')].find(item => item.firstElementChild.textContent === other.dataset.usluga);
      if (!group) {
        group = document.createElement('details');
        group.append(document.createElement('summary'), document.createElement('ul'));
        group.firstElementChild.textContent = other.dataset.usluga;
        groups.firstElementChild.after(group);
      }
      group.lastElementChild.append(other);
    }
  }

  async function open(link) {
    const key = keyOf(link);
    if (!dialog) build();
    history.pushState({ ...history.state, ncleanOkno: true }, '');
    const same = dialog.dataset.usluga === key && !('gotowe' in dialog.dataset) && body.querySelector('form');
    const back = same ? null : keep();
    if (!same) body.innerHTML = '<p class="sheetWait" role="status">Wczytuję cennik…</p>';
    dialog.showModal();
    report('nclean_lejek_start');
    if (same) return add(link.dataset.pozycja);
    dialog.dataset.usluga = key;
    delete dialog.dataset.gotowe;
    try {
      const html = await load(key);
      if (dialog.dataset.usluga !== key) return;
      body.innerHTML = html;
      back();
      start(body.querySelector('[data-wycena-tresc]'));
      add(link.dataset.pozycja);
    } catch {
      // Zwykły formularz na stronie głównej działa bez okna.
      delete dialog.dataset.usluga;
      location.assign(link.href);
    }
  }

  document.addEventListener('pointerover', event => {
    const link = quoteLink(event);
    if (link) load(keyOf(link)).catch(() => {});
  }, { passive: true });
  document.addEventListener('click', event => {
    if (event.defaultPrevented || event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    const link = quoteLink(event);
    if (!link) return;
    event.preventDefault();
    open(link);
  });
})();
