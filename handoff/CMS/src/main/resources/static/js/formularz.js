/* Drugie kliknięcie „Wyślij” nie wysyła zapytania o wycenę dwa razy. */
(() => {
  'use strict';
  const form = document.querySelector('form.contactForm');
  if (!form) return;
  const button = form.querySelector('[type=submit]');
  const label = button.textContent;
  let sending = false;
  form.addEventListener('submit', event => {
    if (sending) return event.preventDefault();
    sending = true;
    button.textContent = 'Wysyłam…';
  });
  // Powrót przyciskiem „Wstecz” oddaje stronę z chwili wysłania.
  window.addEventListener('pageshow', () => {
    sending = false;
    button.textContent = label;
  });
})();
