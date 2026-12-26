// Dotknięcie numeru telefonu, bez danych klienta, najwyżej raz na otwartą stronę.
document.addEventListener('click', event => {
  if (!event.target.closest?.('a[href^="tel:"]') || history.state?.ncleanCalled) return;
  history.replaceState({ ...history.state, ncleanCalled: true }, '');
  const origin = document.querySelector('[name=_z]')?.value || 'UNKNOWN~';
  navigator.sendBeacon?.('/crm/rezerwacja/telefon', new URLSearchParams({ _z: origin }));
});
// Zła ilość w zwiniętej liście usług zatrzymałaby „Sprawdź terminy” bez słowa.
document.addEventListener('invalid', event => event.target.closest('details')?.setAttribute('open', ''), true);
(() => {
  const form = document.querySelector('#terminy');
  if (!form) return;
  const day = form.querySelector('#day');
  const photo = form.elements.photo;
  const when = form.querySelector('[data-when]');
  function refresh() {
    const slot = form.elements.slot.value;
    const visit = slot !== 'ask';
    if (when)
      when.textContent = visit
        ? new Date(slot.slice(0, 10) + 'T12:00').toLocaleDateString('pl-PL', {
            weekday: 'long',
            day: 'numeric',
            month: 'long',
          }) +
          ', ' +
          slot.slice(11, 16)
        : 'Zapytam o inny termin';
    // Cena z rabatem należy do dnia, a pytanie bez godziny nie ma jeszcze dnia.
    const near = visit && Boolean(form.querySelector(`[data-date="${slot.slice(0, 10)}"] .deal`));
    for (const cost of form.querySelectorAll('[data-cost]')) cost.hidden = (cost.dataset.cost === 'near') !== near;
    form.elements.address.required = visit;
    photo.setCustomValidity(
      photo.files[0]?.size > 15 * 1024 * 1024
        ? 'To zdjęcie jest za duże. Wybierz mniejsze albo zrób zrzut ekranu tego zdjęcia.'
        : '',
    );
  }
  function showDay() {
    for (const row of form.querySelectorAll('[data-date]')) {
      row.hidden = row.dataset.date !== day.value;
      for (const input of row.querySelectorAll('input:enabled')) {
        if (row.hidden) input.checked = false;
      }
    }
    if (!form.elements.slot.value) {
      const first = form.querySelector('.slots:not([hidden]) input:enabled');
      (first || form.querySelector('[value=ask]')).checked = true;
    }
    refresh();
  }
  // New phones save photos of 24 or 48 megapixels. A smaller copy leaves the phone quickly and always fits.
  const send = form.querySelector('button'),
    label = send.textContent;
  photo.addEventListener('change', async () => {
    const file = photo.files[0];
    if (!file) return;
    send.disabled = true;
    send.textContent = 'Przygotowuję zdjęcie…';
    try {
      const small = await Promise.race([Nclean.lighterPhoto(file), new Promise(done => setTimeout(done, 20000, file))]);
      if (photo.files.length && photo.files[0] !== file) return; // Another photo was chosen meanwhile and will finish this.
      if (small !== file && photo.files.length) {
        const box = new DataTransfer();
        box.items.add(new File([small], file.name.replace(/\.[^.]*$/, '') + '.jpg', { type: 'image/jpeg' }));
        photo.files = box.files;
      }
    } catch (_) {
      /* An old or weak phone, or a script lost on the way: the photo goes as it is and the server makes it smaller. */
    }
    send.textContent = label;
    send.disabled = false;
    refresh();
  });
  form.addEventListener('change', refresh);
  // Ta sama zasada co na serwerze. Błąd po wysłaniu zabrałby wybrane zdjęcie.
  const phone = form.elements.phone;
  const checkPhone = () => {
    const number = phone.value
      .replace(/[\p{Z}\p{C}\p{Pd}()./]/gu, '')
      .replace(/^00/, '+')
      .replace(/^(?:0|48)?([1-9]\d{8})$/, '+48$1');
    phone.setCustomValidity(
      !number || /^(\+48[1-9]\d{8}|\+(?!48)[1-9]\d{6,14})$/.test(number)
        ? ''
        : 'Sprawdź telefon. Polski numer ma 9 cyfr, a zagraniczny zaczyna się od + i numeru kraju.',
    );
  };
  phone.addEventListener('input', checkPhone);
  checkPhone();
  // Zdjęcie wysyła się chwilę: napis na przycisku mówi, że zgłoszenie idzie.
  form.addEventListener('submit', () => {
    send.disabled = true;
    send.textContent = 'Wysyłam…';
  });
  addEventListener('pageshow', event => {
    if (event.persisted) {
      send.disabled = false;
      send.textContent = label;
    }
  });
  if (day) {
    day.closest('label').hidden = false;
    form.classList.add('by-day');
  }
  day?.addEventListener('change', () => {
    form.querySelector('[value=ask]').checked = false;
    showDay();
  });
  document.querySelector('form[method=get]').addEventListener('input', () => (form.hidden = true));
  showDay();
})();
