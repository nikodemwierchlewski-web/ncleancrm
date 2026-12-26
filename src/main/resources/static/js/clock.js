/* A card left open overnight showed yesterday as today, and new entries took yesterday's date. */
(() => {
  'use strict';
  const main = document.querySelector('main');
  if (!main || !document.querySelector('nav') || document.querySelector('.login-card')) return;
  const tell = (id, text) => {
    if (document.getElementById(id)) return;
    const notice = document.createElement('p');
    notice.id = id;
    notice.className = 'notice';
    notice.setAttribute('role', 'status');
    notice.textContent = text;
    (document.querySelector('dialog[open]') || main).prepend(notice);
  };
  // Five minutes of margin: a program clock running slightly late must not return yesterday once more.
  const day = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Warsaw' }).format(Date.now() - 300000);
  const opened = day();
  let touched = 0,
    busy = false;
  for (const type of ['pointerdown', 'keydown'])
    addEventListener(
      type,
      () => {
        touched = Date.now();
      },
      { capture: true, passive: true },
    );
  async function check() {
    if (document.hidden || busy || day() === opened) return;
    const free = document.dispatchEvent(new Event('nclean:refresh', { cancelable: true }));
    if (!free || window.NcleanDrafts?.hasDirty() || Date.now() - touched < 60000) {
      tell('new-day', 'Zaczął się nowy dzień. Przed zapisem sprawdź datę.');
      return;
    }
    busy = true;
    // After waking up the computer the program may need a moment. An old page is better than a browser error.
    const answer = await fetch(location.href, { cache: 'no-store' }).catch(() => null);
    if (!answer?.ok) {
      busy = false;
      tell('new-day', 'To ekran z poprzedniego dnia. Nie udało się go odświeżyć, sprawdź połączenie.');
      return;
    }
    const target = new URL(location.href);
    target.hash = '';
    if (Nclean.path(target.href).startsWith('/today') && target.searchParams.get('date') === opened)
      target.searchParams.delete('date');
    location.replace(target.href);
  }
  for (const type of ['focus', 'pageshow']) addEventListener(type, check);
  document.addEventListener('visibilitychange', check);
  setInterval(check, 60000);
  // After sleep the clock inside Docker can stay behind, and then every date in the program is wrong.
  const words = minutes =>
    [Math.floor(minutes / 60) ? Math.floor(minutes / 60) + ' godz.' : '', minutes % 60 ? (minutes % 60) + ' min' : '']
      .filter(Boolean)
      .join(' ');
  window.NcleanClock = Object.freeze({
    compare(response) {
      const served = Date.parse(response.headers.get('Date')),
        minutes = Math.round(Math.abs(Date.now() - served) / 60000);
      if (minutes >= 10)
        tell(
          'clock-difference',
          'Zegar CRM i zegar tego urządzenia różnią się o ' +
            words(minutes) +
            ', więc daty w CRM mogą być złe. Na komputerze najprościej uruchomić go ponownie, na telefonie włącz automatyczną godzinę.',
        );
      else document.getElementById('clock-difference')?.remove();
    },
  });
})();
