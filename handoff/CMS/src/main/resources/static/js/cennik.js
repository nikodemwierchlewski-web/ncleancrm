/*
 * Cennik: suma zaznaczonych rzeczy i gotowa lista w wiadomości formularza.
 * Bez JavaScriptu zostaje zwykły cennik i formularz.
 * CRM czyta wiersze „• nazwa × ilość” (PickedServices.java), ich zapis musi się zgadzać.
 */
(() => {
  'use strict';
  const rows = [...document.querySelectorAll('.priceBox li[data-nazwa]')];
  const form = document.querySelector('form.contactForm');
  const bar = document.querySelector('.priceSum');
  if (!rows.length || !form || !bar) return;
  const { message, offer } = form.elements;
  const pl = number => number.toLocaleString('pl-PL', { maximumFractionDigits: 2, useGrouping: false });
  const money = number => number.toLocaleString('pl-PL', { minimumFractionDigits: number % 1 ? 2 : 0, maximumFractionDigits: 2 }) + ' zł';
  const LIST = /Z cennika:\n(?:• .+\n)+Razem .+\n/;
  let list = '';
  let ownOffer = false;
  let formReached = false;

  function amount(row) {
    const input = row.querySelector('input');
    const value = Number(input.value);
    if (!(value > 0)) return 0;
    const precision = row.dataset.jednostka === 'm²' ? 100 : 1;
    return Math.min(Math.round(value * precision) / precision, Number(input.max));
  }

  function update() {
    const picked = rows.map(row => ({ row, count: amount(row) })).filter(item => item.count > 0);
    for (const row of rows) row.classList.toggle('picked', picked.some(item => item.row === row));

    const sum = picked.reduce((total, { row, count }) => total + count * Number(row.dataset.od || 0), 0);
    const open = picked.some(({ row }) => !row.dataset.od);
    const total = sum ? 'od ' + money(sum) + (open ? ' + wycena' : '') : 'Do wyceny';
    bar.querySelector('output').textContent = total;
    bar.hidden = !picked.length || formReached;

    const next = !picked.length ? '' : 'Z cennika:\n' + picked.map(({ row, count }) =>
      `• ${row.dataset.nazwa} × ${pl(count)}${row.dataset.jednostka === 'm²' ? ' m²' : ''}`).join('\n')
      + `\nRazem ${total}, cena orientacyjna.\n`;
    if (next === list) return;
    // Własny tekst klienta zostaje, podmieniamy tylko naszą listę.
    if (LIST.test(message.value)) message.value = message.value.replace(LIST, () => next);
    else if (next) message.value = next + (message.value.trim() ? message.value : 'Dzielnica: ');
    if (!next && message.value.trim() === 'Dzielnica:') message.value = '';
    list = next;
    message.rows = Math.min(Math.max(6, message.value.split('\n').length + 1), 16);
    if (!ownOffer) offer.value = picked.length ? picked[0].row.closest('[data-usluga]').dataset.usluga : '';
  }

  document.addEventListener('click', event => {
    const button = event.target.closest('[data-zmiana]');
    if (!button) return;
    const row = button.closest('li');
    const input = row.querySelector('input');
    input.value = Math.max(0, Math.min(Number(input.max), amount(row) + Number(button.dataset.zmiana)));
    update();
  });
  document.addEventListener('input', event => {
    if (event.target.closest('.priceQty')) update();
    if (event.target === offer) ownOffer = true;
  });
  // Puste lub błędne pole po wyjściu pokazuje to, co naprawdę liczymy.
  document.addEventListener('change', event => {
    if (event.target.closest('.priceQty')) event.target.value = amount(event.target.closest('li'));
  });

  // Pasek z sumą znika przy formularzu i nie wchodzi pod okno zgody na cookies.
  new IntersectionObserver(([entry]) => {
    formReached = entry.isIntersecting || entry.boundingClientRect.top < 0;
    update();
  }).observe(form);
  const consent = document.getElementById('zgoda');
  if (consent) new ResizeObserver(() => { bar.style.bottom = consent.hidden ? '' : consent.offsetHeight + 16 + 'px'; }).observe(consent);

  // Po powrocie wstecz przeglądarka oddaje wiadomość, a ilości odczytujemy z listy w tej wiadomości.
  window.addEventListener('pageshow', () => {
    const written = (message.value.match(LIST) || [''])[0].split('\n');
    for (const row of rows) {
      const start = `• ${row.dataset.nazwa} × `;
      const line = written.find(text => text.startsWith(start));
      if (line) row.querySelector('input').value = parseFloat(line.slice(start.length).replace(',', '.'));
    }
    update();
  });
})();
