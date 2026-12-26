(() => {
  'use strict';
  const one = selector => document.querySelector(selector);
  // A conflict never moves a visit until the owner deliberately saves again.
  window.showSlotSuggestion = (form, notice, result) => {
    notice.textContent = result.message;
    const day = form.elements.new_day || form.elements.day;
    const start = form.elements.new_starts || form.elements.starts;
    const [date, time] = result.suggestedStart.split('T');
    if (!day || !start || day.value !== date) return;
    const apply = document.createElement('button');
    apply.className = 'button secondary';
    apply.type = 'button';
    apply.textContent = 'Wstaw ' + time.slice(0, 5);
    apply.addEventListener('click', () => {
      start.value = time;
      start.dispatchEvent(new Event('input', { bubbles: true }));
      notice.textContent = 'Godzina zmieniona. Sprawdź dojazd i zapisz.';
      start.focus();
    });
    notice.append(' ', apply);
    const clear = () => {
      if (apply.isConnected) notice.replaceChildren();
    };
    form.addEventListener('input', clear, { once: true });
    apply.scrollIntoView({ block: 'nearest' });
  };
  const fuel = one('#fuel-purchase-form');
  const hint = one('.reading-hint');
  if (fuel && hint) {
    const reading = () => {
      const car = fuel.elements.target.value === 'CAR';
      const last = car ? hint.dataset.car : hint.dataset.generator;
      hint.textContent = last
        ? 'Ostatni odczyt · ' + Number(last).toLocaleString('pl-PL') + (car ? ' km' : ' mth')
        : '';
      hint.hidden = !last;
    };
    fuel.addEventListener('change', reading);
    reading();
  }
  one('a[href="#consumption"]')?.addEventListener('click', () => {
    one('#consumption').open = true;
  });
  const addCost = one('[data-cost-new]');
  if (addCost && location.hash === '#new-cost') {
    history.replaceState(null, '', location.pathname + location.search);
    addCost.click();
  }
  one('#visit-filter')?.addEventListener('change', event => {
    const status = event.target.value;
    let visible = 0;
    for (const card of document.querySelectorAll('[data-visit-status]')) {
      card.hidden = !!status && card.dataset.visitStatus !== status;
      if (!card.hidden) visible++;
    }
    const count = one('#visit-count');
    count.hidden = !status;
    count.textContent = visible ? 'Liczba wizyt · ' + visible : 'Brak wizyt o wybranym statusie.';
  });
  one('#only-missing')?.addEventListener('click', event => {
    const button = event.currentTarget;
    const filter = button.getAttribute('aria-pressed') !== 'true';
    button.setAttribute('aria-pressed', String(filter));
    button.textContent = filter ? 'Pokaż wszystkie' : 'Pokaż braki';
    const queue = one('.review-queue');
    queue.open = true;
    for (const row of queue.querySelectorAll('.review-row')) {
      row.hidden = filter && row.dataset.incomplete !== 'true';
    }
    queue.scrollIntoView({ block: 'nearest' });
  });
  // Reveal nested disclosures before native validation tries to focus a field.
  let firstInvalid = null;
  document.addEventListener(
    'invalid',
    event => {
      for (let node = event.target.parentElement; node; node = node.parentElement) {
        if (node.tagName === 'DETAILS') node.open = true;
      }
      if (firstInvalid) return;
      firstInvalid = event.target;
      requestAnimationFrame(() => {
        const field = firstInvalid;
        firstInvalid = null;
        if (field.isConnected && field === document.activeElement) field.scrollIntoView({ block: 'center' });
      });
    },
    true,
  );
})();

// Długie hasło na klawiaturze telefonu: podejrzenie jest szybsze niż druga próba.
(() => {
  const password = document.querySelector('.access-page input[type=password]');
  if (!password) return;
  const label = document.createElement('label'),
    box = document.createElement('input');
  label.className = 'check';
  box.type = 'checkbox';
  label.append(box, ' Pokaż hasło');
  password.closest('label').after(label);
  const show = on => {
    box.checked = on;
    password.type = on ? 'text' : 'password';
  };
  box.addEventListener('change', () => show(box.checked));
  // Przeglądarka zapamiętuje hasło tylko z pola hasła.
  password.form.addEventListener('submit', () => show(false), true);
})();
