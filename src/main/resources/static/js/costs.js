(() => {
  'use strict';
  let busy = false,
    loading = false,
    pending = null,
    opener = null;
  const dialog = document.querySelector('#cost-editor'),
    content = document.querySelector('#cost-editor-content');
  const drafts = content ? new NcleanEditorDrafts(content, () => pending) : null;
  const size = () =>
    document.documentElement.style.setProperty('--cost-height', `${window.visualViewport?.height || innerHeight}px`);
  size();
  window.visualViewport?.addEventListener('resize', size);
  const error = (form, text) => {
    const e = form.querySelector('.cost-error-message');
    if (e) {
      e.textContent = text;
      e.scrollIntoView({ block: 'nearest' });
    }
  };
  const money = new Intl.NumberFormat('pl-PL', { style: 'currency', currency: 'PLN' });
  function explainCost(form) {
    const fields = form.elements,
      out = form.querySelector('#cost-breakdown');
    if (!out) return;
    out.textContent = '';
    if (!fields.category.value || fields.amount.disabled || fields.amount.value === '' || !fields.amount.validity.valid)
      return;
    const amount = Number(fields.amount.value),
      category = fields.category.value;
    const purchase = category === 'CHEMISTRY' || category === 'EQUIPMENT_PURCHASE';
    const covered = !fields.covered.disabled && fields.covered.checked;
    const effect = purchase || covered ? 0 : amount;
    const quantity = Number(fields.quantity.value);
    const parts = ['Wpływ na wynik operacyjny · ' + money.format(-effect || 0)];
    if (purchase && quantity > 0 && fields.quantity.validity.valid) {
      parts.push(
        'Za ' + (category === 'CHEMISTRY' ? 'opakowanie' : 'sztukę') + ' · ' + money.format(amount / quantity),
      );
    }
    out.textContent = parts.join(' • ');
  }
  function suggestTitle(form) {
    const fields = form.elements;
    if (fields.id.value) return;
    const title = fields.title;
    if (title.value && title.value !== title.dataset.suggested) return;
    const chemical = fields.chemical_id;
    const asset = fields.asset_id;
    let suggestion = '';
    if (fields.category.value === 'CHEMISTRY' && chemical.value) suggestion = chemical.selectedOptions[0].textContent;
    if (fields.category.value === 'EQUIPMENT_SERVICE' && asset.value)
      suggestion = 'Serwis · ' + asset.selectedOptions[0].textContent;
    // The kind is a good enough name for a quick entry. The owner can type a better one.
    if (!suggestion && fields.category.value && fields.category.value !== 'FUEL')
      suggestion = fields.category.selectedOptions[0].textContent;
    title.value = title.dataset.suggested = suggestion.trim().slice(0, title.maxLength);
  }
  document.addEventListener('input', event => {
    const form = event.target.closest('#cost-form');
    if (form) explainCost(form);
  });
  document.addEventListener('change', event => {
    const form = event.target.closest('#cost-form');
    if (form && event.target.matches('#cost-category,#cost-asset,[name=chemical_id]')) suggestTitle(form);
  });
  function state() {
    const form = content?.querySelector('#cost-form');
    if (!form) return;
    const category = form.elements.category.value,
      isFuel = category === 'FUEL';
    form.querySelectorAll('.cost-standard').forEach(n => (n.hidden = isFuel));
    form.querySelector('#fuel-existing').hidden = !isFuel;
    form.querySelector('.cost-submit').hidden = isFuel;
    form
      .querySelectorAll('.cost-standard input,.cost-standard select,.cost-standard textarea')
      .forEach(n => (n.disabled = isFuel));
    form.querySelectorAll('[data-cost-modes]').forEach(group => {
      group.hidden = isFuel || !group.dataset.costModes.split(' ').includes(category);
      group.querySelectorAll('input,select,textarea').forEach(n => (n.disabled = group.hidden));
    });
    const link = form.querySelector('#cost-link'),
      equipment = category.startsWith('EQUIPMENT_');
    if (equipment) link.open = true;
    link.querySelector('summary').textContent = equipment
      ? 'Sprzęt'
      : category === 'MATERIAL'
        ? 'Do jakiego sprzętu? — opcjonalnie'
        : 'Przebieg i sprzęt — opcjonalnie';
    form.elements.chemical_id.required = category === 'CHEMISTRY';
    form.elements.asset_id.required = category === 'EQUIPMENT_SERVICE';
    const assetDetails = form.querySelector('#new-asset-details');
    assetDetails.hidden = category !== 'EQUIPMENT_PURCHASE' || !!form.elements.asset_id.value;
    assetDetails.querySelectorAll('input').forEach(n => (n.disabled = assetDetails.hidden));
    const covered = form.querySelector('#covered-fields'),
      active = !form.elements.covered.disabled && form.elements.covered.checked;
    covered.hidden = !active;
    covered.querySelectorAll('input,select').forEach(n => {
      n.disabled = !active;
      n.required = active;
    });
    form.querySelector('#cost-fuel-link').href = Nclean.url(
      '/fuel?date=' + encodeURIComponent(form.elements.spent_on.value) + '#purchase-form',
    );
    form.querySelector('#cost-effect').textContent = !category
      ? ''
      : category === 'EQUIPMENT_PURCHASE'
        ? 'Inwestycja — kwota łączna, poza wynikiem operacyjnym.'
        : category === 'CHEMISTRY'
          ? 'Zakup chemii. Nie zmieni historycznych cen i nie dubluje kosztu zużycia.'
          : active
            ? 'Dokumentacja istniejącego kosztu miesięcznego — bez ponownego naliczenia.'
            : 'Koszt jednorazowy — obniży wynik raz, w dniu wpisu.';
    explainCost(form);
  }
  async function open(url) {
    if (!dialog || busy || loading) return;
    loading = true;
    opener = document.activeElement;
    const status = document.querySelector('.cost-live');
    if (status) status.textContent = 'Otwieranie…';
    try {
      const loaded = await drafts.load(
        url,
        async () => {
          const response = await fetch(url);
          if (!response.ok || response.redirected) throw Error('Sprawdź połączenie i sesję.');
          const d = new DOMParser().parseFromString(await response.text(), 'text/html');
          if (!d.querySelector('#cost-form')) throw Error('Nie udało się otworzyć formularza.');
          return { nodes: [...d.body.childNodes], extra: null };
        },
        () => open(url),
      );
      pending = loaded.extra;
      const form = content.querySelector('#cost-form');
      const date = new URLSearchParams(location.search).get('spent');
      if (date && /^\d{4}-\d{2}-\d{2}$/.test(date) && !form.elements.id.value && !loaded.restored) {
        form.elements.spent_on.value = date;
        const current = new URL(location.href);
        current.searchParams.delete('spent');
        history.replaceState(history.state, '', current);
      }
      state();
      dialog.showModal();
      content.querySelector('[name=amount]:enabled,[name=category]').focus();
      if (status) status.textContent = '';
    } catch (e) {
      if (status) status.textContent = e.message;
    } finally {
      loading = false;
    }
  }
  let refreshSequence = 0;
  async function refresh() {
    const sequence = ++refreshSequence;
    const response = await fetch(location.href);
    if (!response.ok || response.redirected)
      throw Error('Zapisano. Odśwież widok po sprawdzeniu połączenia lub sesji.');
    const d = new DOMParser().parseFromString(await response.text(), 'text/html'),
      main = d.querySelector('.costs-main');
    if (sequence !== refreshSequence) return;
    if (!main) throw Error('Dane zapisano, ale widok wymaga odświeżenia.');
    document.querySelector('.costs-main').replaceWith(main);
    document.querySelector('.cost-live').textContent = 'Zapisano.';
  }
  document.addEventListener('click', event => {
    const add = event.target.closest('[data-cost-new]'),
      edit = event.target.closest('[data-cost-edit]');
    if (add) {
      event.preventDefault();
      open('/costs/editor' + (add.dataset.asset ? '?asset=' + add.dataset.asset : ''));
    }
    if (edit) {
      event.preventDefault();
      open(edit.getAttribute('href'));
    }
    if (event.target.closest('[data-cost-close]') && !busy) dialog?.close();
  });
  dialog?.addEventListener('close', () => opener?.focus({ preventScroll: true }));
  dialog?.addEventListener('cancel', e => {
    if (busy) e.preventDefault();
  });
  document.addEventListener('change', event => {
    if (event.target.matches('#cost-category,#cost-asset,[name=covered],[name=spent_on]')) state();
    if (event.target.matches('[data-cost-receipt]')) {
      pending = event.target.files[0] || null;
      event.target.closest('form').querySelector('.cost-receipt-status').textContent = pending
        ? 'Rachunek dołączony ✓ Wyśle się przy zapisie.'
        : '';
    }
  });
  document.addEventListener('submit', async event => {
    const form = event.target;
    if (!form.matches('.cost-form,.cost-action,.asset-form')) return;
    event.preventDefault();
    if (busy) return;
    busy = true;
    const body = new URLSearchParams(new FormData(form)),
      controls = [...form.querySelectorAll('input,button,select,textarea')].map(node => ({
        node,
        disabled: node.disabled,
      }));
    controls.forEach(c => (c.node.disabled = true));
    form.setAttribute('aria-busy', 'true');
    error(form, 'Zapisywanie…');
    let saved = false;
    try {
      if (form.matches('.cost-form') && pending) {
        error(form, 'Przesyłanie rachunku…');
        const photo = await Nclean.lighterPhoto(pending);
        const data = new FormData();
        data.set('image', photo);
        data.set('_csrf', body.get('_csrf'));
        const image = await fetch('/costs/receipts', { method: 'POST', body: data });
        let receipt;
        try {
          receipt = await image.json();
        } catch {
          throw Error('Nie udało się przesłać rachunku. Pozostałe pola są zachowane.');
        }
        if (!image.ok) throw Error(receipt.message || receipt.error || 'Błąd zdjęcia.');
        form.elements.receipt_id.value = receipt.id;
        body.set('receipt_id', receipt.id);
        pending = null;
      }
      const response = await fetch(form.getAttribute('action'), {
        method: 'POST',
        body,
        headers: { Accept: 'application/json' },
      });
      let result;
      try {
        result = await response.json();
      } catch {
        throw Error('Sprawdź połączenie i zalogowanie. Pola pozostają w tej karcie.');
      }
      if (!response.ok || result.saved !== true) throw Error(result.message || 'Nie udało się zapisać.');
      saved = true;
      drafts?.saved(form);
      if (form.matches('.cost-form')) dialog?.close();
      refresh().catch(() => {
        const status = document.querySelector('.cost-live');
        if (status)
          status.textContent = 'Dane zapisane. Nie udało się odświeżyć listy. Odśwież widok, bez ponawiania zapisu.';
      });
    } catch (e) {
      if (saved) {
        const status = document.querySelector('.cost-live');
        if (status)
          status.textContent = 'Dane zapisane. Nie udało się odświeżyć listy. Odśwież widok, bez ponawiania zapisu.';
      } else error(form, e.message);
    } finally {
      busy = false;
      controls.forEach(c => (c.node.disabled = c.disabled));
      form.removeAttribute('aria-busy');
    }
  });
})();
