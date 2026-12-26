(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  $('#go-back')?.addEventListener('click', () => history.back());

  // The same guarded submission is used by calendar panels and the booking form.
  window.NcleanForms = {
    async submit(form, error, onSaved) {
      if (form.dataset.saving) return;
      const body = new URLSearchParams(new FormData(form));
      body.set('calendar', '1');
      form.dataset.saving = '1';
      const buttons = [...form.querySelectorAll('button[type="submit"], #save-areas, button:not([type])')].map(
        node => ({ node, disabled: node.disabled }),
      );
      buttons.forEach(({ node }) => (node.disabled = true));
      form.setAttribute('aria-busy', 'true');
      error.textContent = 'Zapisywanie…';
      try {
        const response = await fetch(Nclean.formTarget(form).url, {
          method: 'POST',
          body,
          headers: { Accept: 'application/json' },
        });
        const json = response.headers.get('content-type')?.includes('application/json');
        const result = json ? await response.json() : {};
        if (!response.ok && result.suggestedStart) {
          window.showSlotSuggestion(form, error, result);
          return;
        }
        if (!response.ok || !json || result.saved !== true)
          throw Error(
            result.message || 'Nie udało się zapisać. Sprawdź połączenie i zalogowanie, a potem spróbuj ponownie.',
          );
        window.NcleanMotion?.confirmed({ kind: result.motion || 'updated', id: result.id }, true);
        form.dataset.saved = 'true';
        window.NcleanDrafts?.saved(form);
        onSaved(result);
      } catch (exception) {
        error.textContent = exception.message;
        error.scrollIntoView({ block: 'nearest' });
        // A rejected phone number is far above the message, so lead straight to the field.
        if (/telefon/i.test(exception.message)) form.querySelector('[name=phone]')?.focus();
      } finally {
        if (form.dataset.saved !== 'true') {
          delete form.dataset.saving;
          form.removeAttribute('aria-busy');
          buttons.forEach(({ node, disabled }) => (node.disabled = disabled));
        }
      }
    },
  };

  const addCustomer = $('#add-customer');
  if (addCustomer) {
    const samePhone = NcleanSamePhone(addCustomer);
    let checking = false,
      checked = false;
    addCustomer.addEventListener('submit', async event => {
      if (checked) {
        checked = false;
        return;
      }
      event.preventDefault();
      if (checking || addCustomer.dataset.saving) return;
      checking = true;
      const found = await samePhone.check();
      checking = false;
      // A form cannot be submitted again while its submit event is still being dispatched.
      if (!found)
        setTimeout(() => {
          checked = true;
          addCustomer.requestSubmit();
          checked = false;
        });
    });
  }

  const form = $('#booking-form');
  if (!form) return;
  const historical = form.querySelector('#booking-historical');
  const lines = [...form.querySelectorAll('.service-line')];
  const categories = [...form.querySelectorAll('[data-category-choice]')];
  const summary = $('#booking-summary');
  const status = $('#customer-search-status');
  const money = value => new Intl.NumberFormat('pl-PL', { style: 'currency', currency: 'PLN' }).format(value);

  const quoteItems = new Map();
  const agreedPrices = new Map();
  let insertedScope = '';
  const scopeText = () => [...summary.querySelectorAll('.quote-label')].map(label => label.textContent).join(', ');
  function total() {
    let cents = 0,
      minutes = 0;
    const selected = [];
    const current = new Set();
    for (const line of lines) {
      const input = line.querySelector('input');
      const quantity = Number(input.value || 0);
      if (!(quantity > 0)) continue;
      const id = input.name.substring(4),
        name = line.querySelector('strong').textContent;
      current.add(id);
      minutes += Math.round(quantity * 100) * Number(line.dataset.minutes);
      if (!quoteItems.has(id)) {
        const item = document.createElement('li');
        item.className = 'quote-item';
        const label = document.createElement('span');
        label.className = 'quote-label';
        const suggested = document.createElement('small');
        suggested.className = 'suggested-price';
        suggested.textContent = `Sugerowane: ${money(Number(line.dataset.price))} / ${line.dataset.unit}`;
        const priceLabel = document.createElement('label');
        priceLabel.className = 'quote-price';
        priceLabel.append(document.createTextNode('Cena dla tego zlecenia'));
        const price = document.createElement('input');
        Object.assign(price, {
          type: 'number',
          inputMode: 'decimal',
          name: 'price_' + id,
          min: '0',
          max: '9999999999.99',
          step: '0.01',
          required: true,
          value: agreedPrices.get(id) ?? line.dataset.price,
        });
        price.className = 'agreed-price';
        price.setAttribute('aria-label', 'Cena uzgodniona: ' + name);
        price.addEventListener('input', () => agreedPrices.set(id, price.value));
        priceLabel.append(price);
        const amount = document.createElement('span');
        amount.className = 'item-amount';
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.textContent = '×';
        remove.setAttribute('aria-label', 'Usuń z wyceny: ' + name);
        remove.addEventListener('click', () => {
          input.value = '0';
          input.dispatchEvent(new Event('input', { bubbles: true }));
        });
        item.append(label, suggested, priceLabel, amount, remove);
        quoteItems.set(id, item);
        summary.append(item);
      }
      const item = quoteItems.get(id),
        price = Number(item.querySelector('.agreed-price').value || 0);
      const amount = Math.round(Nclean.multiply(price, quantity) * 100);
      cents += amount;
      item.querySelector('.quote-label').textContent =
        `${name} · ${quantity.toLocaleString('pl-PL')} ${line.dataset.unit}`;
      item.querySelector('.item-amount').textContent = money(amount / 100);
      selected.push({ id, name, quantity });
    }
    for (const [id, item] of quoteItems)
      if (!current.has(id)) {
        item.remove();
        quoteItems.delete(id);
      }
    if (insertedScope && form.elements.note.value === insertedScope) {
      // Only refresh our own untouched text. An owner's edits always take precedence.
      insertedScope = scopeText();
      form.elements.note.value = insertedScope;
    }
    $('#booking-empty').hidden = current.size > 0;
    $('#booking-total').textContent = money(cents / 100);
    const count = $('#booking-selected-count');
    if (count) count.textContent = String(selected.length);
    const duration = form.querySelector('#planned-duration');
    if (duration) {
      const start = form.elements.starts.value;
      const length = Math.ceil(minutes / 100);
      duration.textContent = '';
      if (length && start) {
        const [h, m] = start.split(':').map(Number);
        const end = h * 60 + m + length;
        const pad = n => String(n).padStart(2, '0');
        const extra = Math.floor(end / 1440);
        duration.textContent =
          `Plan: ${length} min · koniec ok. ${pad(Math.floor(end / 60) % 24)}:${pad(end % 60)}` +
          (extra ? ` (+${extra} d.)` : '');
      }
    }
    form.dispatchEvent(new CustomEvent('booking:change', { detail: selected }));
  }

  form.querySelector('.booking-jump').addEventListener('click', () => {
    const contact = form.querySelector('.booking-contact');
    const target =
      contact.querySelector('#customer-picker:not([hidden]) input') ||
      [...contact.querySelectorAll('input,textarea')].find(
        input => input.required && !input.value && !input.disabled,
      ) ||
      form.elements.day;
    target.focus({ preventScroll: true });
    target.scrollIntoView({ block: 'center' });
  });
  const serviceSearch = form.querySelector('.service-search input');
  const normalize = window.Nclean.searchText;
  serviceSearch.addEventListener('input', () => {
    const query = normalize(serviceSearch.value.trim());
    if (!query) return filter(categories[0]?.dataset.categoryChoice);
    for (const line of lines) line.hidden = !normalize(line.querySelector('strong').textContent).includes(query);
    for (const button of categories) button.setAttribute('aria-pressed', 'false');
    $('#nothing-found').hidden = lines.some(line => !line.hidden);
  });
  function filter(category) {
    const frequent = category === 'frequent';
    // The most often booked services keep their rank; other tabs keep the catalogue order.
    lines[0]?.parentElement.append(
      ...(frequent
        ? [...lines].sort((a, b) => Number(a.dataset.frequent ?? 99) - Number(b.dataset.frequent ?? 99))
        : lines),
    );
    serviceSearch.value = '';
    $('#nothing-found').hidden = true;
    for (const line of lines) {
      line.hidden = frequent ? line.dataset.frequent === undefined : line.dataset.category !== category;
      // Hidden categories keep enabled inputs: every selected quantity is submitted.
    }
    for (const button of categories)
      button.setAttribute('aria-pressed', String(button.dataset.categoryChoice === category));
  }
  for (const button of categories) button.addEventListener('click', () => filter(button.dataset.categoryChoice));
  filter(categories[0]?.dataset.categoryChoice);
  // Enter picks a service and never sends a half-filled order: name, Enter, quantity, Enter, next name.
  const desk = matchMedia('(min-width:901px) and (pointer:fine)');
  form.querySelector('.booking-services').addEventListener('keydown', event => {
    if (event.key !== 'Enter' || !event.target.matches('input')) return;
    event.preventDefault();
    if (event.target !== serviceSearch) {
      if (!desk.matches) return event.target.blur();
      if (serviceSearch.value) filter(categories[0]?.dataset.categoryChoice);
      return serviceSearch.focus();
    }
    const quantity = serviceSearch.value.trim() && form.querySelector('.service-line:not([hidden]) input');
    if (!quantity) return;
    if (!Number(quantity.value)) {
      quantity.value = '1';
      quantity.dispatchEvent(new Event('input', { bubbles: true }));
    }
    quantity.focus();
    quantity.select();
  });

  for (const line of lines) {
    const input = line.querySelector('input');
    const wrap = document.createElement('span');
    wrap.className = 'stepper';
    input.before(wrap);
    for (const [label, delta] of [
      ['−', -1],
      ['+', 1],
    ]) {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = label;
      button.setAttribute(
        'aria-label',
        `${delta > 0 ? 'Zwiększ' : 'Zmniejsz'} ilość: ${line.querySelector('strong').textContent}`,
      );
      button.addEventListener('click', () => {
        input.value = String(Math.max(0, Math.min(10000, Number(input.value || 0) + delta)));
        input.dispatchEvent(new Event('input', { bubbles: true }));
      });
      wrap.append(button);
      if (delta < 0) wrap.append(input);
    }
  }
  form.addEventListener('input', total);
  form.querySelector('.quote-jump').addEventListener('click', () => {
    const target = summary.querySelector('.agreed-price') || serviceSearch;
    target.focus({ preventScroll: true });
    target.scrollIntoView({ block: 'center' });
  });
  form.addEventListener(
    'invalid',
    event => {
      if (event.target.closest('#new-customer')) {
        form.querySelector('#new-customer').hidden = false;
      }
      const line = event.target.closest('.service-line');
      if (line) {
        filter(line.dataset.category);
        line.scrollIntoView({ block: 'nearest' });
      }
    },
    true,
  );
  total();

  // Hours of the chosen day: one tap sets the time, occupied hours stay visible but are never blocked.
  const hours = $('#booking-hours'),
    hourChoices = hours.querySelector('.hour-choices'),
    starts = form.elements.starts,
    dayField = form.elements.day;
  let dayPlan = [],
    holiday = '',
    planSequence = 0;
  for (let hour = 8; hour <= 19; hour++) {
    const button = document.createElement('button');
    button.type = 'button';
    button.dataset.hour = String(hour).padStart(2, '0');
    button.textContent = `${hour}:00`;
    button.addEventListener('click', () => {
      starts.value = button.dataset.hour + ':00';
      starts.dispatchEvent(new Event('input', { bubbles: true }));
    });
    hourChoices.append(button);
  }
  // On the phone a customer says the weekday. The year shows only when it is not the current one, so a typing mistake stands out.
  function dayName(day) {
    const today = new Date().toLocaleDateString('sv-SE'),
      options = { weekday: 'long', day: 'numeric', month: 'long' };
    if (day.slice(0, 4) !== today.slice(0, 4)) options.year = 'numeric';
    const name = new Date(day + 'T12:00').toLocaleDateString('pl-PL', options);
    return name[0].toUpperCase() + name.slice(1) + (day < today ? ', ten dzień już minął. ' : '. ');
  }
  function showHours() {
    for (const button of hourChoices.children) {
      const busy = dayPlan.some(visit => visit.starts.startsWith(button.dataset.hour));
      button.classList.toggle('is-busy', busy);
      button.setAttribute('aria-pressed', String(starts.value === button.dataset.hour + ':00'));
      button.setAttribute('aria-label', button.textContent + (busy ? ' — masz już wizytę' : ''));
    }
    const clash = dayPlan.some(visit => visit.starts === starts.value) ? 'O tej godzinie masz już wizytę. ' : '';
    const free = holiday ? 'Nie masz tego dnia wizyt.' : 'Ten dzień jest wolny.';
    hours.querySelector('p').textContent =
      dayName(dayField.value) +
      clash +
      (holiday ? `${holiday}, dzień ustawowo wolny od pracy. ` : '') +
      (dayPlan.length
        ? 'Tego dnia: ' + dayPlan.map(visit => `${visit.starts} ${visit.name || 'bez nazwy'}`).join(' · ')
        : free);
  }
  async function loadDay() {
    const current = ++planSequence,
      day = dayField.value;
    hours.hidden = true;
    if (!day || historical.checked) return;
    try {
      const response = await fetch(Nclean.url('/orders/day?day=' + encodeURIComponent(day)), {
        headers: { Accept: 'application/json' },
      });
      if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) return;
      const plan = await response.json();
      if (current !== planSequence) return;
      holiday = plan.holiday || '';
      dayPlan = plan.visits.sort((a, b) => a.starts.localeCompare(b.starts));
      showHours();
      hours.hidden = false;
    } catch (_) {
      /* The hint is optional; booking works without it. */
    }
  }
  starts.addEventListener('input', showHours);
  dayField.addEventListener('change', loadDay);
  form.addEventListener('booking:day', loadDay);

  const search = $('#customer-search');
  const results = $('#customer-results');
  const lookupStatus = $('#customer-lookup-status');
  const customer = $('#booking-customer');
  const fields = $('#new-customer');
  const contactName = form.elements.namedItem('name');
  const phone = form.elements.namedItem('phone');
  let timer,
    sequence = 0,
    suggestedPhone = '',
    suggestedName = '';

  function suggestContact() {
    const value = search.value.trim();
    const number = Nclean.phone(value).replace(/^\+48(?=[1-9]\d{8}$)/, '');
    if (suggestedPhone && phone.value === suggestedPhone) phone.value = '';
    if (suggestedName && contactName.value === suggestedName) contactName.value = '';
    if (/^\+?\d{9,15}$/.test(number)) {
      if (!phone.value || phone.value === suggestedPhone) {
        phone.value = number;
        suggestedPhone = number;
      }
    } else if (value && !/[\d+]/.test(value)) {
      if (!contactName.value || contactName.value === suggestedName) {
        contactName.value = value;
        suggestedName = value;
      }
    }
  }

  const samePhone = NcleanSamePhone(form, {
    skip: () => !!customer.value || form.elements.historical.checked,
    onPick: person => {
      status.textContent = '';
      pick(person);
      $('#change-customer').focus();
    },
  });
  const address = $('#booking-address');
  let suggestedAddress = address.value;
  // A neighbourhood named in the address, or the district of an earlier visit there. The owner's own choice always stays.
  const district = form.elements.route_district;
  let suggestedDistrict = '',
    knownPlace = { address: '', district: '' };
  function suggestDistrict() {
    if (!district || district.value !== suggestedDistrict) return;
    const text =
      ' ' +
      Nclean.searchText(address.value)
        .replace(/[^a-z0-9]+/g, ' ')
        .trim() +
      ' ';
    const named = [...district.options].filter(option =>
      option.dataset.names?.split('|').some(name => text.includes(' ' + name + ' ')),
    );
    const known = address.value.trim() && address.value.trim() === knownPlace.address.trim() ? knownPlace.district : '';
    district.value = suggestedDistrict = named.length === 1 ? named[0].value : known;
    if (district.selectedIndex < 0) district.value = suggestedDistrict = '';
  }
  address.addEventListener('input', suggestDistrict);
  function pick(person) {
    clearTimeout(timer);
    sequence++;
    samePhone.hide();
    customer.value = person.id;
    form.elements.customer_version.value = person.version ?? '';
    form.elements.customer_type.value = person.customer_type || person.customerType || 'UNKNOWN';
    const customerNotes = form.querySelector('#booking-customer-notes');
    if (customerNotes) {
      customerNotes.querySelector('p').textContent = person.notes || '';
      customerNotes.hidden = !person.notes;
    }
    const lastVisit = form.querySelector('#booking-last-visit');
    lastVisit.querySelector('small').textContent = person.lastVisit || '';
    lastVisit.querySelector('p').textContent = person.lastNote || '';
    lastVisit.hidden = !person.lastNote;
    contactName.value = person.name;
    phone.value = person.phone;
    if (!address.value.trim() || address.value === suggestedAddress) {
      address.value = person.address;
      suggestedAddress = person.address;
    }
    knownPlace = { address: person.address || '', district: String(person.district || '') };
    suggestDistrict();
    $('#selected-customer-label').textContent = `${person.name} · ${person.phone}`;
    $('#selected-customer').hidden = false;
    $('#customer-picker').hidden = true;
    fields.hidden = true;
    results.replaceChildren();
    results.hidden = true;
    lookupStatus.textContent = '';
  }

  // Enter pressed before the answer waits for it. A new client goes straight to the first empty field.
  let answered = false,
    waiting = false;
  function toResults() {
    waiting = !answered;
    if (waiting) return;
    results.hidden = !results.firstChild;
    (
      results.querySelector('button') ||
      [contactName, phone, address].find(field => !field.value) ||
      form.elements.note
    ).focus();
  }
  function answer() {
    answered = true;
    if (waiting && document.activeElement === search) toResults();
  }
  search.addEventListener('input', () => {
    suggestContact();
    clearTimeout(timer);
    answered = waiting = false;
    const current = ++sequence;
    const query = search.value.trim();
    results.replaceChildren();
    results.hidden = true;
    if (!query) {
      lookupStatus.textContent = '';
      return;
    }
    timer = setTimeout(async () => {
      try {
        const body = new URLSearchParams({ query, _csrf: form.querySelector('[name="_csrf"]').value });
        const response = await fetch(Nclean.url('/customers/lookup'), {
          method: 'POST',
          body,
          headers: { Accept: 'application/json' },
        });
        if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) throw Error();
        const people = await response.json();
        if (current !== sequence) return;
        for (const person of people) {
          const item = document.createElement('li');
          const button = document.createElement('button');
          button.type = 'button';
          const name = document.createElement('strong');
          name.textContent = person.name;
          const number = document.createElement('small');
          number.textContent = [person.phone, person.address].filter(Boolean).join(' · ');
          button.append(name, number);
          button.addEventListener('click', () => {
            pick(person);
            sourceState();
            window.NcleanDrafts?.changed(form);
            (address.value ? form.elements.note : address).focus();
          });
          item.append(button);
          results.append(item);
        }
        results.hidden = people.length === 0;
        lookupStatus.textContent = people.length
          ? 'Wybierz kontakt albo uzupełnij dane nowego klienta.'
          : 'Nowy klient — uzupełnij dane poniżej.';
        answer();
      } catch (_) {
        if (current !== sequence) return;
        lookupStatus.textContent = 'Wyszukiwanie jest niedostępne. Możesz wpisać dane klienta poniżej.';
        answer();
      }
    }, 250);
  });
  search.addEventListener('keydown', event => {
    if (event.key === 'Enter' || event.key === 'ArrowDown') {
      event.preventDefault();
      if (search.value.trim()) toResults();
    }
    if (event.key === 'Escape' && !results.hidden) {
      event.preventDefault();
      results.hidden = true;
    }
  });
  results.addEventListener('keydown', event => {
    if (!['ArrowDown', 'ArrowUp', 'Escape'].includes(event.key)) return;
    event.preventDefault();
    const step = event.key === 'ArrowDown' ? 'nextElementSibling' : 'previousElementSibling';
    const next = event.key === 'Escape' ? null : document.activeElement.closest('li')[step];
    if (next) next.querySelector('button').focus();
    else if (event.key !== 'ArrowDown') search.focus();
  });
  $('#change-customer').addEventListener('click', () => {
    sequence++;
    customer.value = '';
    form.querySelector('#booking-customer-notes').hidden = true;
    form.querySelector('#booking-last-visit').hidden = true;
    form.elements.customer_version.value = '';
    form.elements.customer_type.value = 'UNKNOWN';
    // Detach the prior customer completely. Never submit their contact as a new person.
    suggestedName = contactName.value = '';
    suggestedPhone = phone.value = '';
    suggestedAddress = address.value = '';
    knownPlace = { address: '', district: '' };
    suggestDistrict();
    search.value = '';
    form.elements.source.value = 'UNKNOWN';
    form.elements.referral_note.value = '';
    if (form.elements.note.value && form.elements.note.value !== insertedScope) {
      status.textContent = 'Sprawdź, czy notatka pasuje do nowego klienta.';
    }
    sourceState();
    window.NcleanDrafts?.changed(form);
    $('#selected-customer').hidden = true;
    $('#customer-picker').hidden = false;
    fields.hidden = false;
    lookupStatus.textContent = 'Wybierz inny kontakt lub popraw dane nowego klienta.';
    search.focus();
    search.select();
  });
  for (const input of [contactName, phone])
    input.addEventListener('input', () => {
      if (customer.value) $('#selected-customer-label').textContent = `${contactName.value} · ${phone.value}`;
    });
  $('#edit-contact').addEventListener('click', () => {
    fields.hidden = !fields.hidden;
    if (!fields.hidden) contactName.focus();
  });

  const historicalState = () => {
    const active = historical.checked;
    contactName.required = false;
    for (const input of [phone, address]) input.required = !active;
    form.querySelector('#historical-help').hidden = !active;
    form.querySelector('.history-mode').hidden = !active;
    form.querySelector('.historical-final').hidden = !active;
    form.elements.history_final_total.disabled = !active;
    form.querySelector('[data-history-next]').hidden = !active;
  };
  historical.addEventListener('change', () => {
    samePhone.hide();
    historicalState();
    loadDay();
  });
  historicalState();
  const sourceGroup = document.querySelector('#booking-source'),
    referralGroup = document.querySelector('#booking-referral');
  const sourceState = () => {
    if (sourceGroup) sourceGroup.hidden = !!customer.value;
    if (referralGroup) referralGroup.hidden = !!customer.value || form.elements.source.value !== 'REFERRAL';
  };
  new MutationObserver(sourceState).observe(fields, { attributes: true, attributeFilter: ['hidden'] });
  form.elements.source?.addEventListener('change', sourceState);
  sourceState();
  const repeat = document.querySelector('#repeat-booking');
  if (repeat) {
    pick(repeat.dataset);
    repeat.content.querySelectorAll('[data-service]').forEach(item => {
      const input = form.querySelector('[name=qty_' + item.dataset.service + ']');
      if (input) input.value = Number(input.value) + Number(item.dataset.quantity);
    });
    total();
  }
  form.querySelector('.note-snippets').hidden = false;
  function appendNote(text) {
    const note = form.elements.note;
    if (!text || note.value.includes(text)) return;
    const value = (note.value.trim() ? note.value.trim() + '; ' : '') + text;
    if (value.length > note.maxLength) {
      status.textContent = 'Notatka jest zbyt długa. Skróć ją przed dodaniem kolejnego ustalenia.';
      return;
    }
    note.value = value;
    note.dispatchEvent(new Event('input', { bubbles: true }));
    note.focus();
  }
  form.addEventListener('click', event => {
    const snippet = event.target.closest('[data-note-insert]');
    if (snippet) appendNote(snippet.dataset.noteInsert);
    if (event.target.closest('[data-scope]')) {
      const scope = scopeText();
      if (scope) {
        if (!form.elements.note.value.trim()) insertedScope = scope;
        appendNote(scope);
      } else {
        serviceSearch.focus();
        status.textContent = 'Wybierz najpierw usługę.';
      }
    }
    if (event.target.closest('[data-copy-customer-note]'))
      appendNote(form.querySelector('#booking-customer-notes p').textContent);
    if (event.target.closest('[data-copy-last-visit]'))
      appendNote(form.querySelector('#booking-last-visit p').textContent);
  });
  if (!$('.daily') || $('#booking-editor')?.open) loadDay();
  let checkingPhone = false;
  form.addEventListener('submit', async event => {
    event.preventDefault();
    if (form.dataset.saving || checkingPhone) return;
    form.elements.after_save.value =
      historical.checked && event.submitter?.matches('[data-history-next]') ? 'history' : 'return';
    if (!lines.some(line => Number(line.querySelector('input').value) > 0)) {
      status.textContent = 'Dodaj przynajmniej jedną usługę.';
      serviceSearch.focus();
      return;
    }
    checkingPhone = true;
    status.textContent = 'Zapisywanie…';
    const found = await samePhone.check();
    checkingPhone = false;
    if (found) {
      status.textContent = 'Ten numer już jest w bazie. Wybierz klienta albo „To inna osoba”.';
      return;
    }
    window.NcleanForms.submit(form, status, result => {
      const day = encodeURIComponent(form.elements.namedItem('day').value);
      location.href = Nclean.url(result.url || `${$('.daily') ? '/calendar' : '/orders'}?day=${day}&saved=1`);
    });
  });
})();
