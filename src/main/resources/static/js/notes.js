(() => {
  'use strict';
  const dialog = document.querySelector('#note-editor');
  if (!dialog) return;
  const content = dialog.querySelector('#note-editor-content');
  let opener = null,
    busy = false,
    loading = false;
  const drafts = new NcleanEditorDrafts(content);
  const size = () =>
    document.documentElement.style.setProperty('--notes-height', `${visualViewport?.height || innerHeight}px`);
  size();
  visualViewport?.addEventListener('resize', size);
  const formError = (form, text) => {
    const error = form.querySelector('.note-error') || form.closest('.memo-card')?.querySelector('.note-error');
    if (error) {
      if (/termin|godzin/i.test(text)) form.querySelector('.note-options')?.setAttribute('open', '');
      error.textContent = text;
      error.scrollIntoView({ block: 'nearest' });
    }
  };
  const reindex = () => {
    content.querySelectorAll('.note-step-editor').forEach((row, index) => {
      for (const [attr, prefix] of [
        ['data-step-id', 'step_id_'],
        ['data-step-text', 'step_text_'],
        ['data-step-done', 'step_done_'],
      ])
        row.querySelector(`[${attr}]`).name = prefix + index;
    });
  };
  const reminderState = () => {
    const form = content.querySelector('#note-form');
    if (!form) return;
    const mode = form.elements.reminder_frequency.value;
    form.querySelector('[data-recurring-status]').textContent = mode === 'NONE' ? '' : '· włączone';
    form.querySelector('#reminder-fields').hidden = mode === 'NONE';
    form.querySelector('#reminder-weekdays').hidden = mode !== 'WEEKDAYS';
    form.querySelector('#reminder-interval-field').hidden = mode !== 'INTERVAL';
    for (const name of ['reminder_starts', 'reminder_time']) {
      form.elements[name].required = mode !== 'NONE';
      form.elements[name].disabled = mode === 'NONE';
    }
    form.elements.reminder_interval.required = mode === 'INTERVAL';
    form.elements.reminder_interval.disabled = mode !== 'INTERVAL';
    for (let day = 1; day <= 7; day++) form.elements['reminder_weekday_' + day].disabled = mode !== 'WEEKDAYS';
  };
  function optionsState() {
    const f = content.querySelector('#note-form');
    if (!f) return;
    const parts = [];
    if (f.elements.due.value)
      parts.push(
        f.elements.due.value.split('-').reverse().join('.') +
          (f.elements.due_time.value ? ' ' + f.elements.due_time.value : ''),
      );
    if (f.elements.todayPinned.checked) parts.push('Dzisiaj');
    if (f.elements.pinned.checked) parts.push('Podsumowanie');
    if (f.elements.mainGoal.checked && !f.elements.mainGoal.disabled) parts.push('Główny cel');
    f.querySelector('[data-note-options-status]').textContent = parts.join(' · ');
  }
  const stepState = () => {
    const form = content.querySelector('#note-form');
    if (!form) return;
    const count = form.querySelectorAll('.note-step-editor').length;
    form.querySelector('.main-goal-choice').hidden = form.elements.kind.value !== 'GOAL';
    form.elements.mainGoal.disabled = form.elements.kind.value !== 'GOAL';
    form.querySelector('#note-steps-section').hidden = form.elements.kind.value !== 'GOAL' && !count;
    form.querySelector('#add-note-step').disabled = count >= 30;
    optionsState();
  };
  const newStep = () => {
    if (content.querySelectorAll('.note-step-editor').length >= 30) return;
    const row = document.createElement('li');
    row.className = 'note-step-editor';
    const id = document.createElement('input');
    id.type = 'hidden';
    id.dataset.stepId = '';
    id.value = crypto.randomUUID();
    const done = document.createElement('input');
    done.type = 'checkbox';
    done.dataset.stepDone = '';
    done.setAttribute('aria-label', 'Krok ukończony');
    const text = document.createElement('input');
    text.dataset.stepText = '';
    text.maxLength = 300;
    text.required = true;
    text.setAttribute('aria-label', 'Treść kroku');
    const remove = document.createElement('button');
    remove.type = 'button';
    remove.className = 'icon-button';
    remove.dataset.removeStep = '';
    remove.textContent = '×';
    remove.setAttribute('aria-label', 'Usuń krok');
    row.append(id, done, text, remove);
    content.querySelector('#note-steps').append(row);
    reindex();
    stepState();
    NcleanDrafts.changed(content.querySelector('#note-form'));
    text.focus();
  };
  async function open(url, pin, todayPin = false) {
    if (busy || loading) return;
    loading = true;
    opener = document.activeElement;
    const status = document.querySelector('.note-live');
    if (status) status.textContent = 'Otwieranie…';
    try {
      const loaded = await drafts.load(
        url,
        async () => {
          const response = await fetch(url);
          if (!response.ok || response.redirected) throw Error('Nie udało się otworzyć. Sprawdź połączenie i sesję.');
          const parsed = new DOMParser().parseFromString(await response.text(), 'text/html'),
            form = parsed.querySelector('#note-form');
          if (!form) throw Error('Sesja mogła wygasnąć. Zaloguj się ponownie.');
          return { nodes: [form] };
        },
        () => open(url, pin, todayPin),
      );
      const form = content.querySelector('#note-form');
      if (!loaded.restored) {
        if (pin) form.elements.pinned.checked = true;
        if (todayPin) form.elements.todayPinned.checked = true;
      }
      stepState();
      reminderState();
      window.NcleanReminders?.mount(form);
      dialog.showModal();
      form.elements.title.focus();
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
      throw Error('Zapisano. Odśwież listę po sprawdzeniu połączenia lub sesji.');
    const parsed = new DOMParser().parseFromString(await response.text(), 'text/html');
    if (sequence !== refreshSequence) return;
    for (const selector of ['.notes-list', '.notes-pagination', '.notes-empty', '.pinned-notes', '.today-notes']) {
      const old = document.querySelector(selector),
        fresh = parsed.querySelector(selector);
      if (old && fresh) old.replaceWith(fresh);
      else if (old && !fresh) old.remove();
      else if (!old && fresh && selector === '.notes-empty') document.querySelector('.notes-list').before(fresh);
    }
    const status = document.querySelector('.note-live');
    if (status) status.textContent = 'Zapisano.';
  }
  document.addEventListener('nclean:reminders-saved', () =>
    refresh().catch(e => {
      const status = document.querySelector('.note-live');
      if (status) status.textContent = e.message;
    }),
  );
  const editId = new URLSearchParams(location.search).get('entry');
  if (editId && /^\d+$/.test(editId)) open('/notes/editor?id=' + editId, false);
  document.addEventListener('click', event => {
    const add = event.target.closest('[data-note-new]'),
      edit = event.target.closest('[data-note-edit]');
    if (add) {
      event.preventDefault();
      open('/notes/editor', add.dataset.defaultPin === 'true', add.dataset.defaultToday === 'true');
    }
    if (edit) {
      event.preventDefault();
      open(edit.getAttribute('href'), false);
    }
    if (event.target.closest('[data-note-close]') && !busy) dialog.close();
    if (event.target.closest('#add-note-step')) newStep();
    if (event.target.closest('[data-remove-step]')) {
      event.target.closest('li').remove();
      reindex();
      stepState();
      NcleanDrafts.changed(content.querySelector('#note-form'));
    }
  });
  // Enter w kroku dodaje następny krok, zamiast zapisać notatkę w połowie listy.
  content.addEventListener('keydown', event => {
    if (event.key !== 'Enter' || event.isComposing || !event.target.matches('[data-step-text]')) return;
    event.preventDefault();
    if (!event.target.value.trim()) return;
    const next = event.target.closest('li').nextElementSibling?.querySelector('[data-step-text]');
    if (next) next.focus();
    else newStep();
  });
  dialog.addEventListener('close', () => opener?.focus({ preventScroll: true }));
  dialog.addEventListener('cancel', event => {
    if (busy) event.preventDefault();
  });
  document.addEventListener('change', event => {
    if (event.target.closest('#note-form')) optionsState();
    if (event.target.matches('#note-kind')) stepState();
    if (event.target.matches('#reminder-frequency')) reminderState();
    if (event.target.matches('[data-note-toggle]')) {
      const form = event.target.closest('form');
      if (busy) {
        event.target.checked = !event.target.checked;
        return;
      }
      form.requestSubmit();
    }
  });
  document.addEventListener('submit', async event => {
    const form = event.target;
    if (!form.matches('.note-form,.note-action')) return;
    event.preventDefault();
    if (busy) return;
    reindex();
    const body = new URLSearchParams(new FormData(form));
    busy = true;
    form.setAttribute('aria-busy', 'true');
    const buttons = [...form.querySelectorAll('button,input,select,textarea')].map(node => ({
      node,
      disabled: node.disabled,
    }));
    buttons.forEach(b => (b.node.disabled = true));
    formError(form, 'Zapisywanie…');
    let saved = false;
    try {
      const response = await fetch(form.getAttribute('action'), {
        method: 'POST',
        body,
        headers: { Accept: 'application/json' },
      });
      let result;
      try {
        result = await response.json();
      } catch {
        throw Error('Sprawdź połączenie i zalogowanie. Wpisane pola pozostają tutaj.');
      }
      if (!response.ok || result.saved !== true) throw Error(result.message || 'Nie udało się zapisać. Ponów próbę.');
      saved = true;
      drafts.saved(form);
      if (form.matches('.note-form')) dialog.close();
      document.dispatchEvent(new Event('nclean:notes-saved'));
      window.NcleanMotion?.confirmed(
        {
          kind: result.motion || 'updated',
          id: body.get('step'),
          entry: form.closest('[data-note-id]')?.dataset.noteId,
        },
        false,
        form,
      );
      refresh().catch(() => {
        const status = document.querySelector('.note-live');
        if (status)
          status.textContent = 'Dane zapisane. Nie udało się odświeżyć listy. Odśwież widok, bez ponawiania zapisu.';
      });
    } catch (e) {
      if (saved) {
        const status = document.querySelector('.note-live');
        if (status)
          status.textContent = 'Dane zapisane. Nie udało się odświeżyć listy. Odśwież widok, bez ponawiania zapisu.';
      } else formError(form, e.message);
      if (!saved) form.querySelectorAll('[data-note-toggle]').forEach(c => (c.checked = !c.checked));
    } finally {
      busy = false;
      buttons.forEach(b => (b.node.disabled = b.disabled));
      form.removeAttribute('aria-busy');
    }
  });
})();
