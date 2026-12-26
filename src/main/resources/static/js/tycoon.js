/* Cosmetic world animation + authoritative, transaction-backed milestones. */
(() => {
  'use strict';
  document.documentElement.dataset.uiTheme = 'pixel-tycoon';
  const root = document.documentElement,
    media = matchMedia('(prefers-reduced-motion: reduce)'),
    panel = document.querySelector('#tycoon-progress');
  let reduced = false,
    lastData = null,
    busy = false,
    toast = null,
    hydrated = false,
    notifying = false,
    waitingBadge = null;
  try {
    reduced = localStorage.getItem('nclean.tycoon.reduce-motion') === 'true';
  } catch {}
  const el = (tag, text, cls) => {
    const n = document.createElement(tag);
    if (text != null) n.textContent = text;
    if (cls) n.className = cls;
    return n;
  };
  function motion() {
    const off = reduced || media.matches;
    root.classList.toggle('tycoon-motion-off', off);
    root.classList.toggle('tycoon-hidden', document.hidden);
    document.querySelectorAll('[data-motion-toggle]').forEach(b => {
      b.setAttribute('aria-pressed', String(off));
      const label = off ? 'Animacje ograniczone' : 'Ogranicz animacje';
      if (b.textContent !== label) b.textContent = label;
    });
    window.NcleanMotion?.suspend();
  }
  media.addEventListener('change', motion);
  document.addEventListener('visibilitychange', () => {
    motion();
    if (hydrated) notify();
  });
  motion();
  document.addEventListener('click', e => {
    if (e.target.closest('[data-motion-toggle]')) {
      reduced = !reduced;
      try {
        localStorage.setItem('nclean.tycoon.reduce-motion', String(reduced));
      } catch {}
      motion();
    }
  });
  async function world(img) {
    try {
      let text;
      if (img.src.startsWith('data:image/svg+xml;base64,')) text = atob(img.src.split(',')[1]);
      else {
        const r = await fetch(img.src);
        if (!r.ok) return;
        text = await r.text();
      }
      const svg = new DOMParser().parseFromString(text, 'image/svg+xml').documentElement;
      if (svg.localName !== 'svg') return;
      svg.classList.add('tycoon-world');
      svg.setAttribute('aria-hidden', 'true');
      svg.removeAttribute('width');
      svg.removeAttribute('height');
      img.replaceWith(svg);
      window.NcleanMotion?.world(svg);
      if ('IntersectionObserver' in window)
        new IntersectionObserver(entries =>
          entries.forEach(e => {
            e.target.classList.toggle('pixel-paused', !e.isIntersecting);
            if (!e.isIntersecting) window.NcleanMotion?.pause(e.target);
          }),
        ).observe(svg);
    } catch {
      /* Static artwork remains a complete fallback. */
    }
  }
  if (window.NcleanMotion) window.NcleanMotion.hydrate = world;
  document.querySelectorAll('.tycoon-base img').forEach(world);
  if ('IntersectionObserver' in window) {
    const observer = new IntersectionObserver(entries =>
      entries.forEach(e => e.target.classList.toggle('pixel-paused', !e.isIntersecting)),
    );
    document.querySelectorAll('[data-main-goal],.today-notes,.today-reminders').forEach(card => observer.observe(card));
  }
  const csrf = () => document.querySelector('input[name=_csrf]')?.value;
  function render(data) {
    if (!panel) return;
    const summary = panel.querySelector('[data-tycoon-summary]');
    summary.replaceChildren();
    summary.append(
      el('strong', data.total ? `Uzupełnione zlecenia: ${data.complete} z ${data.total}` : 'Brak zleceń tego dnia'),
    );
    if (data.total || data.closed)
      summary.append(el('p', data.closed ? 'Dzień sprawdzony.' : 'Wizyty wykonane i anulowane z tego dnia.'));
    if (data.total) {
      const bar = el('progress');
      bar.max = data.total;
      bar.value = data.complete;
      bar.setAttribute('aria-label', 'Kompletność dokumentacji dnia');
      summary.append(bar);
      window.NcleanMotion?.progress(bar, 'day:' + data.date);
    }
    const list = panel.querySelector('[data-tycoon-badges]');
    list.replaceChildren();
    for (const badge of data.badges) {
      const card = el('article', null, 'tycoon-badge' + (badge.earned ? ' is-earned' : '')),
        img = el('img');
      img.src = Nclean.url('/pixel/badge-' + badge.icon + '.svg');
      img.width = 40;
      img.height = 45;
      img.alt = '';
      card.append(img, el('strong', badge.title), el('small', badge.description));
      if (badge.earned)
        card.append(
          el(
            'small',
            (badge.origin === 'HISTORY' ? 'Rozpoznano w historii: ' : 'Zdobyto: ') +
              new Date(badge.earnedAt.replace(' ', 'T')).toLocaleDateString('pl-PL'),
          ),
        );
      if (badge.current !== null) card.append(el('small', `${badge.current} / ${badge.target} obecnie`));
      if (!badge.earned && badge.current === null) card.append(el('small', 'Jeszcze przed Tobą'));
      list.append(card);
    }
    panel.querySelector('[data-tycoon-error]').textContent = '';
  }
  function present(badge) {
    root.classList.add('tycoon-notifying');
    toast = el('aside', null, 'tycoon-toast');
    toast.setAttribute('role', 'status');
    const img = el('img');
    img.src = Nclean.url('/pixel/badge-' + badge.icon + '.svg');
    img.width = 32;
    img.height = 36;
    img.alt = '';
    const copy = el('div');
    copy.append(el('small', 'Nowe osiągnięcie'), el('strong', badge.title));
    const close = el('button', '×', 'icon-button');
    close.type = 'button';
    close.setAttribute('aria-label', 'Zamknij osiągnięcie');
    const current = toast;
    const dismiss = () => {
      current.remove();
      if (toast === current) {
        toast = null;
        root.classList.remove('tycoon-notifying');
        document.dispatchEvent(new Event('nclean:visual-idle'));
      }
    };
    close.onclick = dismiss;
    toast.append(img, copy, close);
    document.body.append(toast);
    setTimeout(dismiss, 8000);
  }
  async function notify() {
    if (
      !lastData ||
      toast ||
      notifying ||
      document.hidden ||
      root.classList.contains('tycoon-celebrating') ||
      window.NcleanMotion?.feedbackBusy?.() ||
      document.querySelector('dialog[open],form[aria-busy=true],.tycoon-action-feedback,.ncleanek-panel:not([hidden])')
    )
      return;
    if (waitingBadge) {
      const badge = waitingBadge;
      waitingBadge = null;
      present(badge);
      return;
    }
    const badge = lastData.badges.find(b => b.pending);
    if (!badge || !csrf()) return;
    badge.pending = false;
    notifying = true;
    try {
      const response = await fetch('/tycoon/achievements/' + badge.code + '/ack', {
        method: 'POST',
        body: new URLSearchParams({ _csrf: csrf() }),
      });
      if (!response.ok) return;
      const result = await response.json();
      if (result.claimed) waitingBadge = badge;
    } catch {
      /* History remains available after a failed claim. */
    } finally {
      notifying = false;
      if (waitingBadge) notify();
    }
  }
  async function refresh() {
    if (busy || document.querySelector('.access-page')) return;
    busy = true;
    try {
      const date = panel?.dataset.date || '';
      const r = await fetch('/tycoon/progress' + (date ? '?date=' + encodeURIComponent(date) : ''));
      if (!r.ok || r.redirected) throw Error();
      lastData = await r.json();
      if (!Array.isArray(lastData.badges)) throw Error();
      render(lastData);
      notify();
    } catch {
      if (panel)
        panel.querySelector('[data-tycoon-error]').textContent =
          'Nie udało się odczytać postępu. Odśwież stronę po sprawdzeniu połączenia.';
    } finally {
      busy = false;
    }
  }
  let timer;
  const last = new WeakMap();
  function observe() {
    motion();
    for (const node of document.querySelectorAll('#calendar-status,.cost-live,.note-live,.save-success')) {
      const text = node.textContent.trim();
      if (last.get(node) === text) continue;
      last.set(node, text);
      if (/^Zapisano(?:\b|[.!])/i.test(text)) {
        node.classList.remove('tycoon-saved');
        requestAnimationFrame(() => node.classList.add('tycoon-saved'));
        clearTimeout(timer);
        timer = setTimeout(refresh, 120);
      }
    }
    if (hydrated) notify();
  }
  new MutationObserver(observe).observe(document.body, {
    childList: true,
    subtree: true,
    characterData: true,
    attributes: true,
    attributeFilter: ['open', 'aria-busy'],
  });
  document.addEventListener('nclean:notes-saved', () => {
    clearTimeout(timer);
    timer = setTimeout(refresh, 120);
  });
  document.addEventListener('nclean:visual-idle', () => {
    if (hydrated) notify();
  });
  hydrated = true;
  refresh();
})();
