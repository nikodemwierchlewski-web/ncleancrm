(() => {
  'use strict';
  const trigger = document.querySelector('.app-header .global-search');
  const template = document.querySelector('#quick-template');
  if (trigger && template && typeof HTMLDialogElement !== 'undefined' && HTMLDialogElement.prototype.showModal) {
    const menu = template.content.querySelector('dialog').cloneNode(true);
    document.body.append(menu);
    trigger.setAttribute('aria-haspopup', 'dialog');
    trigger.setAttribute('aria-keyshortcuts', 'Control+k Meta+k');
    const query = menu.querySelector('#quick-query');
    const open = () => {
      if (document.querySelector('dialog[open]')) return;
      const date = document.querySelector('.date-switch [name=date]')?.value;
      const booking = menu.querySelector('[data-quick-book]');
      if (date && /^\d{4}-\d{2}-\d{2}$/.test(date)) {
        const url = new URL(booking.href);
        url.searchParams.set('day', date);
        url.searchParams.set('origin', 'today');
        booking.href = url.href;
      }
      menu.showModal();
      query.focus();
      query.select();
    };
    trigger.addEventListener('click', event => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return;
      event.preventDefault();
      open();
    });
    document.addEventListener('keydown', event => {
      if (
        event.defaultPrevented ||
        event.isComposing ||
        event.altKey ||
        event.shiftKey ||
        !(event.metaKey || event.ctrlKey) ||
        event.key.toLowerCase() !== 'k' ||
        document.querySelector('dialog[open]')
      )
        return;
      event.preventDefault();
      open();
    });
    menu.querySelector('[data-quick-close]').addEventListener('click', () => menu.close());
    menu.addEventListener('click', event => {
      if (event.target === menu) {
        const box = menu.getBoundingClientRect();
        if (
          event.clientX < box.left ||
          event.clientX > box.right ||
          event.clientY < box.top ||
          event.clientY > box.bottom
        )
          menu.close();
      }
      const link = event.target.closest('a');
      if (!link || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
      if (link.matches('[data-quick-book]') && document.querySelector('.daily .add-booking')) {
        event.preventDefault();
        menu.close();
        document.querySelector('.daily .add-booking').click();
        return;
      }
      const url = new URL(link.href);
      menu.close();
      if (url.pathname === location.pathname && url.search === location.search && url.hash === '#new-cost') {
        const button = document.querySelector('[data-cost-new]');
        if (button) {
          event.preventDefault();
          button.click();
        }
      }
    });
  }

  const search = document.querySelector('#catalog-search');
  if (search) {
    const normalize = window.Nclean.searchText;
    const count = document.querySelector('#catalog-count');
    const groups = [...document.querySelectorAll('.service-category')].map(group => ({
      group,
      name: normalize(group.querySelector('summary').textContent),
      services: [...group.querySelectorAll('.service-card')].map(card => ({
        card,
        name: normalize(card.querySelector('h2').textContent),
      })),
    }));
    let filtering = false;
    const filter = () => {
      const q = normalize(search.value.trim());
      let found = 0;
      for (const row of groups) {
        if (!filtering) row.wasOpen = row.group.open;
        const match = row.name.includes(q);
        let visible = 0;
        for (const service of row.services) {
          service.card.hidden = !(match || service.name.includes(q));
          if (!service.card.hidden) visible++;
        }
        row.group.hidden = !match && !visible;
        row.group.open = q ? !row.group.hidden : row.wasOpen;
        found += visible;
      }
      filtering = Boolean(q);
      count.hidden = !filtering;
      count.textContent = found
        ? 'Pasujące usługi · ' + found
        : 'Brak pasujących usług. Zmień wyszukiwanie lub dodaj usługę w kategorii.';
    };
    search.addEventListener('input', filter);
    search.addEventListener('keydown', event => {
      if (event.key === 'Escape' && search.value) {
        event.preventDefault();
        search.value = '';
        filter();
      }
    });
    if (search.value) filter();
  }
})();
