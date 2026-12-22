// Dotknięcie numeru telefonu, bez danych klienta, najwyżej raz na otwartą stronę.
document.addEventListener('click', event => {
  if (!event.target.closest?.('a[href^="tel:"]') || history.state?.ncleanCalled) return;
  history.replaceState({ ...history.state, ncleanCalled: true }, '');
  const origin = document.querySelector('[name=_z]')?.value || 'UNKNOWN~';
  navigator.sendBeacon?.('/crm/rezerwacja/telefon', new URLSearchParams({ _z: origin }));
});
(() => {
  const form = document.querySelector('#terminy');
  if (!form) return;
  const day = form.querySelector('#day');
  const photo = form.elements.photo;
  function refresh() {
    photo.required = form.elements.slot.value !== 'ask';
    form.elements.address.required = photo.required;
    photo.setCustomValidity(photo.files[0]?.size > 8 * 1024 * 1024 ? 'Wybierz plik do 8 MB.' : '');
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
  form.addEventListener('change',refresh);
  day?.addEventListener('change', () => {
    form.querySelector('[value=ask]').checked = false;
    showDay();
  });
  document.querySelector('form[method=get]').addEventListener('input',()=>form.hidden=true);
  showDay();
})();
