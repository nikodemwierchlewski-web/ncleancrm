(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  const main = $('.daily');
  if (!main) return;
  const cells = [...document.querySelectorAll('[data-calendar-day]')];
  const parse = value => new Date(`${value}T12:00:00`);
  const iso = date =>
    `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  let selected = main.dataset.selected;
  const openers = new WeakMap();
  const orderDrafts = new Map();
  let openOrder;
  function showOrder(id) {
    const content = $('#order-content');
    if (id !== openOrder) {
      if (openOrder && [...content.querySelectorAll('form')].some(f => window.NcleanDrafts?.isDirty(f))) {
        orderDrafts.set(openOrder, [...content.childNodes]);
      }
      const cached = orderDrafts.get(id);
      content.replaceChildren(...(cached || [$('#order-' + id).content.cloneNode(true)]));
      orderDrafts.delete(id);
      openOrder = id;
    }
    if (window.NcleanDrafts?.isDirty(content.querySelector('.order-update'))) {
      const error = content.querySelector('.order-update .save-error');
      if (!error.textContent) error.textContent = 'Przywrócono niezapisane zmiany w tej karcie.';
    }
    open($('#order-editor'));
  }
  const cellFor = day => cells.find(cell => cell.dataset.calendarDay === day);

  const compact = matchMedia('(max-width:900px)'),
    agenda = $('#day-agenda'),
    sheet = $('#agenda-sheet');
  let returnToAgenda = false;
  function showAgenda(preserve = false) {
    if (!compact.matches) return;
    const previous = openers.get(sheet);
    $('#agenda-sheet-content').append(agenda);
    open(sheet);
    if (document.activeElement === document.body || openers.get(sheet) === document.body)
      openers.set(sheet, cellFor(selected)?.querySelector('.day-select'));
    if (preserve && previous) openers.set(sheet, previous);
  }
  function restoreAgenda() {
    if (!sheet.open) $('#agenda-slot').append(agenda);
  }
  compact.addEventListener('change', () => {
    if (!compact.matches) {
      returnToAgenda = false;
      if (sheet.open) sheet.close();
    }
    restoreAgenda();
  });
  function open(dialog) {
    if (dialog !== sheet && sheet.open) {
      sheet.close();
      returnToAgenda = true;
    }
    openers.set(dialog, document.activeElement);
    if (!dialog.open) dialog.showModal();
  }
  function openBooking() {
    open($('#booking-editor'));
    // Na komputerze od razu można pisać numer klienta. Na telefonie klawiatura zasłoniłaby usługi.
    if (matchMedia('(min-width:901px) and (pointer:fine)').matches)
      $('#customer-picker:not([hidden]) #customer-search')?.focus();
  }
  // One choice for several days, for example a holiday trip. Both buttons say how many days they change.
  const areaUntil = $('#area-until');
  function showSpan() {
    const days =
      areaUntil.value && areaUntil.validity.valid
        ? Math.round((parse(areaUntil.value) - parse(selected)) / 86400000) + 1
        : 1;
    for (const button of document.querySelectorAll('[data-many]'))
      button.textContent = days > 1 ? `${button.dataset.many} ${days} dni` : button.dataset.one;
  }
  areaUntil.addEventListener('input', showSpan);
  // Potwierdzenie dla klienta wysyła się zwykle od razu, więc stoi przy właśnie zapisanym zleceniu.
  const justSaved = new URLSearchParams(location.search).get('saved');
  function select(day, updateUrl = true) {
    const previous = selected;
    selected = day;
    main.dataset.selected = day;
    const cell = cellFor(day);
    for (const item of cells) {
      item.classList.toggle('is-selected', item === cell);
      item.querySelector('.day-select').setAttribute('aria-pressed', String(item === cell));
    }
    $('#open-day').href = Nclean.url('/today?date=' + day);
    const label = cell.dataset.dateLabel;
    $('#agenda-title').textContent = label;
    $('#selected-date-label').textContent = parse(day).toLocaleDateString('pl-PL', { day: 'numeric', month: 'long' });
    $('#agenda-areas').replaceChildren(
      ...[...cell.querySelector('.day-areas').children].map(node => node.cloneNode(true)),
    );
    $('#agenda-orders').replaceChildren();
    for (const order of cell.querySelectorAll('.booking-chip')) {
      const copy = order.cloneNode(true);
      const visit = document.createElement('a');
      visit.href = Nclean.url('/work/' + order.dataset.order);
      visit.className = 'visit-direct';
      visit.textContent = 'Otwórz wizytę →';
      visit.setAttribute(
        'aria-label',
        'Otwórz wizytę ' + [...order.children].map(node => node.textContent.trim()).join(' '),
      );
      copy.classList.remove('extra-booking');
      $('#agenda-orders').append(copy, visit);
      const message =
        order.dataset.order === justSaved && $('#order-' + justSaved).content.querySelector('.visit-message');
      if (message) $('#agenda-orders').append(message.cloneNode(true));
    }
    if (!$('#agenda-orders').children.length) {
      const empty = document.createElement('p');
      empty.textContent = 'Brak zleceń. Dodaj pierwsze przyciskiem + Zlecenie.';
      $('#agenda-orders').append(empty);
    }
    $('#day-agenda').scrollTop = 0;
    $('#area-date').value = day;
    $('#restore-weekly-date').value = day;
    areaUntil.min = day;
    areaUntil.value = '';
    showSpan();
    $('#area-source').textContent = cell.dataset.scheduleSource;
    $('#area-editor-date').textContent = label;
    $('#area-editor-date').dateTime = day;

    if (updateUrl) {
      const url = new URL(location.href);
      url.searchParams.set('day', day);
      url.searchParams.delete('saved');
      url.searchParams.delete('add');
      url.searchParams.delete('start');
      history.replaceState(null, '', url);
      document.dispatchEvent(new CustomEvent('crm:day', { detail: { day, previous } }));
    }
  }
  function choose(day) {
    if (!cellFor(day)) {
      location.href = Nclean.url(`/calendar?day=${encodeURIComponent(day)}`);
      return;
    }
    select(day);
    showAgenda();
  }
  for (const step of agenda.querySelectorAll('[data-offset]')) {
    step.addEventListener('click', () => {
      const next = parse(selected);
      next.setDate(next.getDate() + Number(step.dataset.offset));
      const key = iso(next);
      if (cellFor(key)) select(key);
      else location.href = Nclean.url('/calendar?day=' + key + '#agenda');
    });
  }
  function showAreas() {
    const assigned = new Set(
      [...cellFor(selected).querySelectorAll('[data-assigned-area-id]')].map(node => node.dataset.assignedAreaId),
    );
    for (const option of document.querySelectorAll('[data-area-option]')) {
      const checked = assigned.has(option.dataset.areaOption);
      option.querySelector('input').checked = checked;
      option.hidden = option.dataset.active !== 'true' && !checked;
    }
    $('#empty-area-options').hidden = [...document.querySelectorAll('[data-area-option]')].some(
      option => !option.hidden,
    );
    $('#area-details').open = true;
    open($('#area-editor'));
  }
  for (const cell of cells) {
    const color = cell.querySelector('.area-bands i');
    if (color) cell.style.setProperty('--area-color', color.style.background);
    const count = cell.querySelectorAll('.booking-chip').length;
    cell.dataset.count = `${count} zlec.`;
    const countLabel = document.createElement('small');
    countLabel.className = 'calendar-count';
    countLabel.textContent = count ? count + ' zlec.' : '';
    cell.append(countLabel);
    const dayButton = cell.querySelector('.day-select');
    dayButton.setAttribute(
      'aria-label',
      cell.dataset.dateLabel +
        '; zlecenia: ' +
        count +
        '; ' +
        ([...cell.querySelector('.day-areas').children].map(node => node.textContent.trim()).join(', ') ||
          'bez obszaru') +
        ' — pokaż szczegóły',
    );
    cell.classList.toggle('has-orders', count > 0);
  }
  document.addEventListener('click', event => {
    const day = event.target.closest('[data-select-day],[data-week-day]');
    if (day) {
      choose(day.dataset.selectDay || day.dataset.weekDay);
      return;
    }
    const order = event.target.closest('[data-order]');
    if (order) {
      const sourceDay = order.closest('[data-calendar-day]')?.dataset.calendarDay;
      if (sourceDay && sourceDay !== selected) select(sourceDay);
      showOrder(order.dataset.order);
      return;
    }
    const cell = event.target.closest('[data-calendar-day]');
    if (cell) {
      choose(cell.dataset.calendarDay);
      return;
    }
    if (event.target.closest('.add-booking,[data-add-booking]')) {
      const booking = $('#booking-form');
      const day = booking.elements.day;
      const status = $('#customer-search-status');
      if (status.querySelector('[data-use-day]')) status.replaceChildren();
      if (!window.NcleanDrafts?.isDirty(booking)) {
        day.value = selected;
        booking.dispatchEvent(new CustomEvent('booking:day'));
      } else if (day.value !== selected) {
        status.textContent = 'Zachowano wpisany termin. ';
        const change = document.createElement('button');
        change.type = 'button';
        change.dataset.useDay = '';
        change.className = 'button secondary';
        change.textContent = 'Użyj daty ' + selected.split('-').reverse().join('.');
        change.onclick = () => {
          day.value = selected;
          day.dispatchEvent(new Event('input', { bubbles: true }));
          status.replaceChildren();
        };
        status.append(change);
      }
      openBooking();
      return;
    }
    if (event.target.closest('.daily-dialog [data-close]')) event.target.closest('dialog').close();
  });
  for (const dialog of document.querySelectorAll('.daily-dialog')) {
    dialog.addEventListener('close', () => {
      if (dialog === sheet) {
        restoreAgenda();
        if (location.hash === '#agenda' && !returnToAgenda)
          history.replaceState(history.state, '', location.pathname + location.search);
      } else if (returnToAgenda && compact.matches) {
        returnToAgenda = false;
        showAgenda(true);
        return;
      }
      openers.get(dialog)?.focus({ preventScroll: true });
    });
    dialog.addEventListener('click', event => {
      if (event.target !== dialog) return;
      const box = dialog.getBoundingClientRect();
      if (
        event.clientX < box.left ||
        event.clientX > box.right ||
        event.clientY < box.top ||
        event.clientY > box.bottom
      )
        dialog.close();
    });
  }
  $('#edit-day-areas').addEventListener('click', showAreas);
  $('#jump-month').addEventListener('change', event => {
    if (event.target.validity.valid && event.target.value)
      location.href = Nclean.url(`/calendar?month=${event.target.value}`);
  });
  $('#clear-areas').addEventListener('click', () =>
    document.querySelectorAll('[data-area-option] input').forEach(input => (input.checked = false)),
  );
  document.addEventListener('submit', event => {
    const form = event.target;
    if (!form.matches('#day-area-form,#restore-weekly-form,.order-update') || event.defaultPrevented) return;
    event.preventDefault();
    if (form.id === 'restore-weekly-form') form.elements.until.value = areaUntil.value;
    window.NcleanForms.submit(form, form.querySelector('.save-error'), result => {
      const day = form.querySelector('[name=day]')?.value || selected;
      location.href = Nclean.url(`/calendar?day=${encodeURIComponent(day)}&saved=${result.id || 1}`);
    });
  });
  const updateHeight = () =>
    document.documentElement.style.setProperty(
      '--available-height',
      `${window.visualViewport?.height || innerHeight}px`,
    );
  window.visualViewport?.addEventListener('resize', updateHeight);
  updateHeight();
  select(selected, false);
  if (location.hash === '#agenda' && !new URLSearchParams(location.search).has('add')) showAgenda();
  window.addEventListener('hashchange', () => {
    if (location.hash === '#agenda') showAgenda();
  });
  if (main.dataset.areaErrors === 'true') showAreas();
  if (new URLSearchParams(location.search).get('saved') && !new URLSearchParams(location.search).has('add'))
    showAgenda();
  $('#agenda-orders').querySelector('.visit-message')?.scrollIntoView({ block: 'nearest' });
  if (new URLSearchParams(location.search).get('add') === 'true') {
    $('#booking-form [name=day]').value = selected;
    $('#booking-form').dispatchEvent(new CustomEvent('booking:day'));
    openBooking();
    const start = new URLSearchParams(location.search).get('start');
    if (/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(start)) {
      const field = $('#booking-form [name=starts]');
      field.value = start;
      field.dispatchEvent(new Event('input', { bubbles: true }));
    }
    // Reopening the calendar from history should not start a second blank order.
    const url = new URL(location.href);
    url.searchParams.delete('add');
    url.searchParams.delete('start');
    history.replaceState(history.state, '', url);
  }
  if ($('#calendar-status').textContent)
    setTimeout(() => {
      $('#calendar-status').textContent = '';
    }, 4000);
})();
