(() => {
  'use strict';
  const main = document.querySelector('main');
  if (main && !main.id) main.id = 'main-content';
  // Calendar already exposes its own skip target.
  const skip = document.querySelector('.app-header .skip-link');
  if (main && skip) skip.href = '#' + main.id;
  // Na komputerze sekcja do wpisywania stawia kursor w pierwszym pustym polu. Na telefonie klawiatura zasłoniłaby formularz.
  const desk = matchMedia('(min-width:901px) and (pointer:fine)');
  const blankField = section =>
    desk.matches && section.matches('[data-write]')
      ? [...section.querySelectorAll('#customer-search'), ...section.querySelectorAll('input,textarea')].find(
          field => !field.value && !field.disabled && field.offsetParent,
        )
      : null;
  const openTarget = (hash, entering) => {
    const target = document.getElementById(hash.replace(/^#/, ''));
    if (!target) return;
    for (let node = target; node; node = node.parentElement) {
      if (node.tagName === 'DETAILS') node.open = true;
    }
    const place = () => {
      const focus = blankField(target) || (target.matches('details') ? target.querySelector('summary') : target);
      if (focus && !focus.closest('dialog:not([open])')) {
        if (!focus.matches('a,button,input,textarea,select,summary,[tabindex]')) focus.tabIndex = -1;
        focus.focus({ preventScroll: true });
      }
    };
    requestAnimationFrame(() => {
      place();
      target.scrollIntoView({ block: 'start' });
    });
    // Entering an address with „#”, the browser clears the focus once more after reading the whole page.
    if (entering)
      for (const moment of ['DOMContentLoaded', 'load'])
        addEventListener(
          moment,
          () =>
            requestAnimationFrame(() =>
              requestAnimationFrame(() => {
                if (document.activeElement === document.body) place();
              }),
            ),
          { once: true },
        );
  };
  if (location.hash) openTarget(location.hash, true);
  addEventListener('hashchange', () => openTarget(location.hash));
  // Repeated shortcuts must work even when the hash has not changed.
  document.addEventListener('click', event => {
    const link = event.target.closest('a[href^="#"]');
    if (link && link.hash.length > 1) openTarget(link.hash);
  });
  document.querySelectorAll('details').forEach(detail => {
    if (detail.matches('[data-write]'))
      detail.addEventListener('toggle', () => {
        if (detail.open && document.activeElement === detail.querySelector('summary')) blankField(detail)?.focus();
      });
    if (detail.querySelector('[role=alert]:not(:empty)')) detail.open = true;
  });
  // Gotowe potwierdzenie wizyty: kopiuje tekst i pokazuje, co trafiło do schowka.
  document.addEventListener('click', async event => {
    const button = event.target.closest('[data-copy-message]');
    if (!button) return;
    const status = button.parentElement.querySelector('[role=status]');
    const text = button.dataset.copyMessage;
    try {
      await navigator.clipboard.writeText(text);
      status.textContent = 'Skopiowano. Wklej w SMS-ie lub komunikatorze:\n' + text;
    } catch {
      status.textContent = text;
      getSelection().selectAllChildren(status);
    }
  });
  const viewport = window.visualViewport;
  const adaptKeyboard = () => {
    const editing = document.activeElement?.matches('input,textarea,select');
    document.body.classList.toggle(
      'keyboard-open',
      Boolean(editing && viewport && innerHeight - viewport.height > 120),
    );
  };
  viewport?.addEventListener('resize', adaptKeyboard);
  document.addEventListener('focusin', adaptKeyboard);
  document.addEventListener('focusout', () => requestAnimationFrame(adaptKeyboard));
})();
