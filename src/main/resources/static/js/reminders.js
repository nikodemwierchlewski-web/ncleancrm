/* In-app reminders only; no browser notifications or background delivery claims. */
(() => {
  'use strict';
  const panel = document.querySelector('.today-reminders');
  if (!panel) return;
  const list = panel.querySelector('[data-reminder-list]'),
    error = panel.querySelector('[data-reminder-error]');
  let busy = false,
    reading = false,
    refreshQueued = false;
  const claims = new Set(),
    node = (tag, text, cls) => {
      const e = document.createElement(tag);
      if (text != null) e.textContent = text;
      if (cls) e.className = cls;
      return e;
    };
  function form(r, action) {
    const f = node('form', null, 'reminder-action');
    f.method = 'post';
    f.setAttribute('action', Nclean.url('/notes/reminders/' + r.id));
    for (const [name, value] of Object.entries({ revision: r.revision, occurrence: r.occurrence, action })) {
      const input = node('input');
      input.type = 'hidden';
      input.name = name;
      input.value = value;
      f.append(input);
    }
    return f;
  }
  function card(r) {
    const article = node('article', null, 'reminder-card');
    Object.assign(article.dataset, {
      reminder: r.id,
      revision: r.revision,
      occurrence: r.occurrence,
      seen: String(r.seen),
    });
    const a = node('a', r.title, 'reminder-title');
    a.href = Nclean.url('/notes/editor?id=' + r.id);
    a.dataset.noteEdit = '';
    article.append(a, node('small', 'Przypomnienie: ' + r.occurrence.split('-').reverse().join('.'), 'numeric'));
    const actions = node('div', null, 'reminder-actions'),
      done = form(r, 'done'),
      button = node('button', r.frequency === 'ONCE' ? 'Zrobione' : 'Zrobione na dziś', 'button secondary');
    button.type = 'submit';
    done.append(button);
    const later = form(r, 'snooze');
    later.classList.add('reminder-snooze');
    const label = node('label', 'Odłóż przypomnienie', 'sr-only'),
      select = node('select');
    select.name = 'minutes';
    select.id = 'snooze-' + r.id;
    label.htmlFor = select.id;
    for (const [v, text] of [
      [15, '15 min'],
      [60, '1 godz.'],
      [180, '3 godz.'],
    ]) {
      const option = node('option', text);
      option.value = v;
      option.selected = v === 60;
      select.append(option);
    }
    const delay = node('button', 'Odłóż', 'text-button');
    delay.type = 'submit';
    later.append(label, select, delay);
    actions.append(done, later);
    article.append(actions);
    return article;
  }
  function watch() {
    document.querySelectorAll('[data-reminder]').forEach(c => (observer ? observer.observe(c) : claim(c)));
  }
  function render(rows) {
    const main = document.querySelector('.main-goal-card'),
      slot = main?.querySelector('[data-goal-reminder]'),
      id = Number(main?.dataset.goalId);
    if (slot) {
      slot.replaceChildren();
      const own = rows.find(r => r.id === id);
      if (own) slot.append(card(own));
    }
    rows = rows.filter(r => r.id !== id);
    const focused = document.activeElement?.closest('.reminder-card')?.dataset.reminder;
    list.replaceChildren();
    if (!rows.length)
      list.append(
        node('p', 'Wszystko na bieżąco. Kolejne przypomnienia pokażą się zgodnie z harmonogramem.', 'field-help'),
      );
    rows.slice(0, 3).forEach(r => list.append(card(r)));
    if (rows.length > 3) {
      const more = node('details');
      more.append(node('summary', 'Pokaż pozostałe (' + (rows.length - 3) + ')'));
      rows.slice(3).forEach(r => more.append(card(r)));
      list.append(more);
    }
    watch();
    if (focused) list.querySelector('button,a')?.focus({ preventScroll: true });
  }
  async function post(url, body) {
    const response = await fetch(url, { method: 'POST', body, headers: { Accept: 'application/json' } });
    let data;
    try {
      data = await response.json();
    } catch {
      throw Error('Sprawdź połączenie i sesję. Ponów zapis.');
    }
    if (!response.ok || !data.saved) throw Error(data.message || 'Nie udało się zapisać przypomnienia.');
    return data;
  }
  async function claim(c) {
    if (document.hidden || c.dataset.seen === 'true' || !c.getClientRects().length) return;
    const key = [c.dataset.reminder, c.dataset.revision, c.dataset.occurrence].join(':');
    if (claims.has(key)) return;
    claims.add(key);
    try {
      const data = await post(
        Nclean.url('/notes/reminders/' + c.dataset.reminder),
        new URLSearchParams({ revision: c.dataset.revision, occurrence: c.dataset.occurrence, action: 'seen' }),
      );
      c.dataset.seen = 'true';
      if (data.claimed)
        window.NcleanMotion?.animate(
          c,
          [{ boxShadow: 'inset 0 0 0 2px #39a2ba' }, { boxShadow: 'inset 0 0 0 0 transparent' }],
          400,
          'reminder',
        );
    } catch {
      claims.delete(key);
    }
  }
  const observer =
    'IntersectionObserver' in window
      ? new IntersectionObserver(entries =>
          entries.forEach(e => {
            if (e.isIntersecting) claim(e.target);
          }),
        )
      : null;
  async function refresh() {
    if (document.hidden) return;
    if (busy || reading) {
      refreshQueued = true;
      return;
    }
    reading = true;
    try {
      const response = await fetch(Nclean.url('/notes/reminders'), { headers: { Accept: 'application/json' } });
      if (!response.ok || response.redirected) throw Error('Nie udało się odczytać przypomnień.');
      const data = await response.json();
      if (!Array.isArray(data.reminders)) throw Error('Sprawdź sesję aplikacji.');
      render(data.reminders);
      error.textContent = '';
    } catch (e) {
      error.textContent = e.message;
    } finally {
      reading = false;
      if (refreshQueued) {
        refreshQueued = false;
        refresh();
      }
    }
  }
  document.addEventListener('submit', async event => {
    const f = event.target;
    if (!f.matches('.reminder-action')) return;
    event.preventDefault();
    if (busy) return;
    const body = new URLSearchParams(new FormData(f));
    busy = true;
    f.setAttribute('aria-busy', 'true');
    list.querySelectorAll('button,select').forEach(e => (e.disabled = true));
    error.textContent = '';
    try {
      const data = await post(f.getAttribute('action'), body);
      render(data.reminders);
      document.dispatchEvent(new Event('nclean:reminders-saved'));
      window.NcleanMotion?.confirmed({ kind: 'updated' }, false, panel);
    } catch (e) {
      error.textContent = e.message;
    } finally {
      busy = false;
      f.removeAttribute('aria-busy');
      list.querySelectorAll('button,select').forEach(e => (e.disabled = false));
      if (refreshQueued) {
        refreshQueued = false;
        refresh();
      }
    }
  });
  document.addEventListener('nclean:notes-saved', refresh);
  document.addEventListener('nclean:goal-rendered', refresh);
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) refresh();
  });
  const timer = setInterval(refresh, 60000);
  addEventListener('pagehide', () => {
    clearInterval(timer);
    observer?.disconnect();
  });
  watch();
})();
