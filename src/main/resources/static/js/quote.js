(() => {
  const form = document.querySelector('[data-quote]');
  if (form) {
    const money = cents =>
      (Number(cents) / 100).toLocaleString('pl-PL', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) +
      '\u00a0zł';
    function update() {
      let total = 0n;
      for (const row of form.querySelectorAll('.quote-line')) {
        const [qty, change] = row.querySelectorAll('input');
        const cents = n => BigInt(Math.round(Number(n) * 100));
        const active = qty.value && qty.validity.valid && change.validity.valid;
        const price = active ? cents(row.dataset.base) + cents(change.value) : 0n;
        const amount = active ? (price * cents(qty.value) + 50n) / 100n : 0n;
        row.querySelector('output').textContent = active
          ? money(price) + ' × ' + Number(qty.value).toLocaleString('pl-PL') + ' = ' + money(amount)
          : '';
        total += amount;
      }
      form.querySelector('.quote-summary output').textContent = 'Razem ' + money(total);
    }
    form.addEventListener('input', update);
    update();
  }
  for (const button of document.querySelectorAll('[data-copy-quote]')) {
    button.addEventListener('click', async () => {
      const text = button.parentElement.querySelector('textarea');
      const status = button.nextElementSibling;
      try {
        await navigator.clipboard.writeText(text.value);
        status.textContent = button.dataset?.copyLabel || 'Skopiowano wycenę.';
      } catch {
        text.select();
        status.textContent = 'Zaznaczono wiadomość. Wybierz Kopiuj.';
      }
    });
  }
})();

// Without JS the server-rendered select still contains the full three weeks.
const chooseVisitTime = new WeakMap();
for (const select of document.querySelectorAll('article[id^="request-"] select[name=time]')) {
  const initial = select.value;
  const byDate = new Map();
  for (const option of Array.from(select.options)
    .filter(o => o.value)
    .sort((a, b) => a.value.localeCompare(b.value))) {
    const date = option.value.slice(0, 10);
    if (!byDate.has(date)) byDate.set(date, []);
    byDate.get(date).push(option);
  }
  if (!byDate.size) continue;
  const day = document.createElement('select');
  const label = document.createElement('label');
  label.append('Dzień wizyty', day);
  for (const date of byDate.keys())
    day.add(
      new Option(
        new Date(date + 'T12:00').toLocaleDateString('pl-PL', { weekday: 'long', day: 'numeric', month: 'long' }),
        date,
      ),
    );
  select.closest('label').before(label);
  const show = time => {
    if (time) day.value = time.slice(0, 10);
    select.replaceChildren(new Option('Uzgodnij godzinę', ''), ...byDate.get(day.value));
    select.value = time;
    select.dispatchEvent(new Event('change', { bubbles: true }));
  };
  day.addEventListener('change', () => show(''));
  chooseVisitTime.set(select, show);
  show(initial);
}

for (const button of document.querySelectorAll('[data-route-time]')) {
  const select = button.form.elements.time;
  button.hidden = false;
  button.addEventListener('click', () => {
    const choose = chooseVisitTime.get(select);
    if (choose) choose(button.dataset.routeTime);
    else {
      select.value = button.dataset.routeTime;
      select.dispatchEvent(new Event('change', { bubbles: true }));
    }
    select.focus();
  });
}

for (const button of document.querySelectorAll('[data-use-address]')) {
  button.addEventListener('click', () => {
    const address = button.form.elements.address;
    address.value = button.dataset.useAddress;
    address.dispatchEvent(new Event('input', { bubbles: true }));
    address.focus();
  });
}

// The district discount belongs to a day, so the choice appears together with such a day.
for (const row of document.querySelectorAll('[data-near-discount]')) {
  const select = row.closest('form').elements.time,
    field = row.querySelector('input');
  const update = () => {
    row.hidden = field.disabled = !select.selectedOptions[0]?.dataset.near;
  };
  select.addEventListener('change', update);
  update();
}

for (const panel of document.querySelectorAll('[data-proposal]')) {
  const select = panel.closest('article').querySelector('select[name=time]');
  if (!select) continue;
  const text = panel.querySelector('textarea');
  const sms = panel.parentElement.querySelector('[data-quote-sms]');
  const discount = select.form.querySelector('[data-near-discount] input');
  const price = select.form.elements.price;
  // Before a quote is saved there is one service, and its price per unit can still be typed next to the date.
  const amounts = () => {
    const unit = Math.round(Number(price.value.replace(',', '.')) * 100),
      count = Number(price.dataset.quantity);
    return [unit, unit - Math.round((unit * Number(price.dataset.discount)) / 100)].map(
      cents => (Math.round(cents * count) / 100).toFixed(2).replace('.', ',') + ' zł',
    );
  };
  const update = () => {
    const near = discount && !discount.disabled && discount.checked && text.dataset.nearSummary;
    let summary = near || text.dataset.summary,
      plain = text.defaultValue;
    if (price && price.value && price.validity.valid) {
      const [full, lower] = amounts();
      // The amount missing to the smallest order comes from the server and must not turn into the total.
      const write = (words, sum) => words.replace(/(brakujące )?\d+,\d\d zł/g, (all, missing) => (missing ? all : sum));
      summary = write(summary, near ? lower : full);
      plain = write(plain, full);
      // A price typed by the owner is the agreed one, so the reminder about the smallest order goes away.
      const agreed = price.value !== price.defaultValue,
        note = panel.closest('.saved-offer')?.querySelector('[data-minimum]');
      if (agreed)
        [summary, plain] = [summary, plain].map(words => words.replace(/ Minimalne zamówienie to [^.]*\./, ''));
      if (note) note.hidden = agreed;
      const row = discount?.closest('label');
      if (row) row.querySelector('[data-near-amount]').textContent = lower.replace(' ', '\u00a0');
      if (row) row.querySelector('[data-full-amount]').textContent = full.replace(' ', '\u00a0');
    }
    text.value = select.value
      ? summary +
        '\nProponowany termin · ' +
        select.options[select.selectedIndex].textContent +
        '. Czy odpowiadają Państwu cena i termin? Wizytę potwierdzimy osobno.'
      : plain;
    panel.querySelector('[role=status]').textContent = '';
    if (sms) sms.href = sms.href.replace(/(\?&body=).*/, (_, start) => start + encodeURIComponent(text.value));
  };
  select.addEventListener('change', update);
  discount?.addEventListener('change', update);
  price?.addEventListener('input', update);
  update();
}

// Keep priced rows visible while narrowing the remaining catalogue.
for (const editor of document.querySelectorAll('form[data-quote]')) {
  const rows = Array.from(editor.querySelectorAll('.quote-line'));
  if (rows.length < 6) continue;
  const label = document.createElement('label');
  label.className = 'quote-search';
  const search = document.createElement('input');
  search.type = 'search';
  search.placeholder = 'Np. narożnik';
  const status = document.createElement('small');
  status.setAttribute('role', 'status');
  label.append('Szukaj usługi', search, status);
  rows[0].before(label);
  search.addEventListener('keydown', e => {
    if (e.key === 'Enter') e.preventDefault();
  });
  search.addEventListener('input', () => {
    const query = Nclean.searchText(search.value.trim());
    let count = 0;
    for (const row of rows) {
      const match = Nclean.searchText(row.querySelector('strong').textContent).includes(query);
      if (match) count++;
      row.hidden = !match && !row.querySelector('input[type=number]').value;
    }
    const rest = editor.querySelector('.quote-rest');
    if (rest) rest.hidden = !!query;
    status.textContent = query ? 'Dopasowania · ' + count + '. Wybrane usługi pozostają widoczne.' : '';
  });
}
