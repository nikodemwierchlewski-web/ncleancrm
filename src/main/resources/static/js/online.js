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
  function refresh() {
    photo.required = form.elements.slot.value !== 'ask';
    form.elements.address.required = photo.required;
    photo.setCustomValidity(photo.files[0]?.size > 15 * 1024 * 1024 ? 'To zdjęcie jest za duże. Wybierz mniejsze albo zrób zrzut ekranu tego zdjęcia.' : '');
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
  const send = form.querySelector('button'), label = send.textContent;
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
    } catch (_) { /* An old or weak phone, or a script lost on the way: the photo goes as it is and the server makes it smaller. */ }
    send.textContent = label;
    send.disabled = false;
    refresh();
  });
  form.addEventListener('change',refresh);
  if (day) {
    day.closest('label').hidden = false;
    form.classList.add('by-day');
  }
  day?.addEventListener('change', () => {
    form.querySelector('[value=ask]').checked = false;
    showDay();
  });
  document.querySelector('form[method=get]').addEventListener('input',()=>form.hidden=true);
  showDay();
})();
