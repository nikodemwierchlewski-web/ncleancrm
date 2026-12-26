/* Warns before a second customer card is created for a phone already in the CRM. Never merges or blocks permanently. */
(() => {
  'use strict';
  window.NcleanSamePhone = (form, { skip = () => false, onPick = null } = {}) => {
    const box = form.querySelector('[data-same-phone]'),
      list = box.querySelector('ul');
    const phone = form.elements.namedItem('phone');
    // Numbers already checked at save or confirmed as another person. A retry after a lost response must not warn about its own record.
    const accepted = new Set();
    let timer,
      sequence = 0;
    const number = () => Nclean.phone(phone.value);
    const hide = () => {
      clearTimeout(timer);
      sequence++;
      box.hidden = true;
      list.replaceChildren();
    };

    function entry(person) {
      const item = document.createElement('li');
      const canPick = onPick && person.active;
      const action = document.createElement(canPick ? 'button' : 'a');
      const name = document.createElement('strong'),
        detail = document.createElement('small');
      name.textContent = canPick ? `Tak, to ${person.name}` : `Otwórz kartotekę: ${person.name}`;
      detail.textContent = [person.active ? '' : 'Nieaktywny — możesz go przywrócić w kartotece', person.address]
        .filter(Boolean)
        .join(' · ');
      action.append(name, detail);
      if (canPick) {
        action.type = 'button';
        action.addEventListener('click', () => {
          hide();
          onPick(person);
        });
      } else {
        Object.assign(action, { href: Nclean.url('/customers/' + person.id), target: '_blank', rel: 'noopener' });
      }
      item.append(action);
      return item;
    }

    /** Returns true when the owner has to decide first. A failed check never stops the save. */
    async function check(saving = false) {
      clearTimeout(timer);
      const current = ++sequence,
        value = number();
      if (!/^\+[1-9]\d{6,14}$/.test(value) || accepted.has(value) || skip()) {
        hide();
        return false;
      }
      let people;
      try {
        const body = new URLSearchParams({ phone: value, _csrf: form.querySelector('[name="_csrf"]').value });
        const response = await fetch('/customers/same-phone', {
          method: 'POST',
          body,
          headers: { Accept: 'application/json' },
          signal: AbortSignal.timeout(5000),
        });
        if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) throw Error();
        people = await response.json();
      } catch (_) {
        return false;
      }
      if (current !== sequence) return saving ? check(true) : false;
      if (!people.length) {
        hide();
        if (saving) accepted.add(value);
        return false;
      }
      list.replaceChildren(...people.map(entry));
      box.hidden = false;
      if (saving) {
        box.scrollIntoView({ block: 'nearest' });
        list.querySelector('button,a').focus();
      }
      return true;
    }

    phone.addEventListener('input', () => {
      hide();
      timer = setTimeout(check, 400);
    });
    box.querySelector('[data-other-person]').addEventListener('click', () => {
      accepted.add(number());
      hide();
      form.querySelector('button.primary').focus();
    });
    return { check: () => check(true), hide };
  };
})();
