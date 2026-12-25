/* Menu, zdjęcia przed i po, przewijane karty, galeria i mapa na publicznej stronie. */
(() => {
  'use strict';
  const page = document.documentElement;
  // Płynne przewijanie dopiero po wczytaniu, żeby wejście z kotwicą nie jechało przez całą stronę.
  addEventListener('load', () => setTimeout(() => page.classList.add('ready')));

  // Menu na telefonie.
  const toggle = document.querySelector('.menuButton'), menu = document.getElementById('menu');
  function setMenu(open) {
    menu.classList.toggle('open', open);
    toggle.setAttribute('aria-expanded', open);
    toggle.firstElementChild.className = 'i ' + (open ? 'i-close' : 'i-menu');
  }
  toggle?.addEventListener('click', () => setMenu(!menu.classList.contains('open')));
  menu?.addEventListener('click', event => { if (event.target.closest('a')) setMenu(false); });
  addEventListener('keydown', event => {
    if (event.key !== 'Escape' || !menu?.classList.contains('open')) return;
    setMenu(false);
    toggle.focus();
  });
  document.addEventListener('click', event => {
    for (const account of document.querySelectorAll('.account[open]')) if (!account.contains(event.target)) account.open = false;
  });

  // Przy pisaniu klawiatura zajmuje pół ekranu, więc dolny pasek ustępuje. Wraca dopiero chwilę po puszczeniu palca:
  // wcześniej wjechałby pod palec i dotknięcie „Wyślij zapytanie” trafiłoby w pasek.
  let pressed = false, back = 0;
  function typing() {
    clearTimeout(back);
    if (document.activeElement?.matches('input:not([type=range],[type=hidden]), textarea, select')) page.classList.add('typing');
    else if (!pressed) back = setTimeout(() => page.classList.remove('typing'), 400);
  }
  document.addEventListener('focusin', typing);
  document.addEventListener('focusout', typing);
  document.addEventListener('pointerdown', () => { pressed = true; }, true);
  for (const end of ['pointerup', 'pointercancel']) document.addEventListener(end, () => { pressed = false; typing(); }, true);

  // Dopóki widać „Poproś o wycenę” z pierwszego ekranu, dolny pasek by go tylko powtarzał.
  const first = document.querySelector('.hero .btn'), bar = document.querySelector('.bar');
  if (first && bar) new IntersectionObserver(([entry]) => bar.classList.toggle('bar--off', entry.isIntersecting)).observe(first);

  // Suwak przed i po.
  for (const box of document.querySelectorAll('[data-przed-po]')) {
    const figures = [...box.querySelectorAll('.house')];
    const set = (figure, value) => {
      const at = Math.round(Math.max(0, Math.min(100, value)));
      box.classList.remove('wipe');
      figure.style.setProperty('--x', at + '%');
      figure.querySelector('input').value = at;
    };
    for (const figure of figures) {
      const frame = figure.querySelector('.houseIn');
      const move = event => {
        const area = frame.getBoundingClientRect();
        set(figure, (event.clientX - area.left) / area.width * 100);
      };
      frame.addEventListener('pointerdown', event => {
        if (event.button) return;
        frame.setPointerCapture(event.pointerId);
        move(event);
      });
      frame.addEventListener('pointermove', event => { if (frame.hasPointerCapture(event.pointerId)) move(event); });
      figure.querySelector('input').addEventListener('input', event => set(figure, Number(event.target.value)));
    }
    const buttons = [...box.querySelectorAll('.houseTabs button')];
    buttons.forEach((button, chosen) => button.addEventListener('click', () => {
      figures.forEach((figure, index) => { figure.hidden = index !== chosen; });
      buttons.forEach((other, index) => other.setAttribute('aria-pressed', index === chosen));
    }));
    // Jeden raz suwak sam przeciera zdjęcie, żeby było widać, że da się go przesunąć.
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches) new IntersectionObserver(([entry], watcher) => {
      if (!entry.isIntersecting) return;
      watcher.disconnect();
      const photos = [...figures[0].querySelectorAll('img')];
      Promise.all(photos.map(photo => photo.decode?.())).then(() => { if (!figures[0].style.getPropertyValue('--x')) box.classList.add('wipe'); }, () => {});
    }, { threshold: 0.6 }).observe(figures[0]);
  }

  // Strzałki przy przewijanych kartach. Palcem i klawiaturą karty przewijają się bez nich.
  for (const rail of document.querySelectorAll('[data-szyna]')) {
    const box = document.createElement('div');
    box.className = 'railNav';
    for (const [name, step, icon] of [['Poprzednie', -1, 'left'], ['Następne', 1, 'right']]) {
      const button = document.createElement('button');
      button.type = 'button';
      button.setAttribute('aria-label', name);
      button.innerHTML = `<i class="i i-${icon}"></i>`;
      button.addEventListener('click', () => rail.scrollBy({ left: step * rail.clientWidth * 0.8, behavior: 'smooth' }));
      box.append(button);
    }
    // Na początku i na końcu strzałka, która nic nie zrobi, jest przygaszona.
    const [back, next] = box.children;
    const ends = () => {
      back.setAttribute('aria-disabled', rail.scrollLeft < 2);
      next.setAttribute('aria-disabled', rail.scrollLeft + rail.clientWidth > rail.scrollWidth - 2);
    };
    rail.addEventListener('scroll', ends, { passive: true });
    new ResizeObserver(ends).observe(rail);
    rail.after(box);
  }

  // Strona osiedla: najbliższy dzień z wolną godziną, w którym i tak tam pracujemy. Nazwę dopasowujemy tak jak kalendarz w CRM.
  const deal = document.querySelector('[data-rabat] a');
  if (deal && window.AbortSignal?.timeout) fetch('/crm/rezerwacja/kalendarz', { cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(10000) })
    .then(answer => answer.ok ? answer.json() : Promise.reject()).then(({ areas, days, discount }) => {
      const town = document.querySelector('[data-okolica]').dataset.okolica.toLowerCase().normalize('NFD').replace(/ł/g, 'l')
        .replace(/\p{M}/gu, '').replace(/[^a-z0-9]+/g, ' ').trim();
      const here = areas.filter(area => area.names.some(name => name && ` ${town} `.includes(` ${name} `)));
      const day = here.length === 1 && days.find(({ hours, near }) => hours.length && near.includes(here[0].id));
      if (!day || !discount) return;
      deal.textContent = 'Najbliższy taki dzień: ' + new Date(day.date + 'T12:00').toLocaleDateString('pl-PL', { weekday: 'long', day: 'numeric', month: 'long' });
      deal.previousElementSibling.textContent = `${discount}% taniej`;
    }).catch(() => {});

  // Zdjęcia realizacji w pełnym rozmiarze.
  let viewer = null, photos = [], shown = 0;
  function show(index) {
    shown = (index + photos.length) % photos.length;
    const image = new Image();
    image.alt = photos[shown].querySelector('img').alt;
    image.src = photos[shown].href;
    viewer.querySelector('[data-duze]').replaceChildren(image);
    viewer.querySelector('p').textContent = `${shown + 1} z ${photos.length}`;
  }
  document.addEventListener('click', event => {
    const link = event.target.closest?.('[data-zdjecia] a[href]');
    if (!link || !window.HTMLDialogElement || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    if (!viewer) {
      viewer = document.createElement('dialog');
      viewer.className = 'viewer onDark';
      viewer.setAttribute('aria-label', 'Zdjęcia realizacji');
      viewer.innerHTML = `<div data-duze></div><div class="viewerNav"><button type="button" aria-label="Poprzednie zdjęcie" data-krok="-1"><i class="i i-left"></i></button>
        <p role="status"></p><button type="button" aria-label="Następne zdjęcie" data-krok="1"><i class="i i-right"></i></button>
        <button type="button" aria-label="Zamknij"><i class="i i-close"></i></button></div>`;
      viewer.addEventListener('click', click => {
        const button = click.target.closest('button');
        if (button?.dataset.krok) show(shown + Number(button.dataset.krok));
        else if (button || click.target === viewer || click.target.matches('[data-duze]')) viewer.close();
      });
      viewer.addEventListener('keydown', key => {
        if (key.key === 'ArrowLeft') show(shown - 1);
        if (key.key === 'ArrowRight') show(shown + 1);
      });
      document.body.append(viewer);
    }
    photos = [...link.closest('[data-zdjecia]').querySelectorAll('a[href]')];
    for (const part of viewer.querySelectorAll('[data-krok], p')) part.hidden = photos.length < 2;
    show(photos.indexOf(link));
    viewer.showModal();
  });

  // Mapa Google dopiero po kliknięciu.
  const mapButton = document.querySelector('[data-mapa]');
  if (mapButton) {
    mapButton.hidden = false;
    mapButton.addEventListener('click', () => {
      const map = document.createElement('iframe');
      Object.assign(map, { title: 'Mapa Google', src: mapButton.dataset.mapa, allowFullscreen: true, tabIndex: 0 });
      mapButton.closest('.mapBox').replaceChildren(map);
      map.focus({ preventScroll: true });
    });
  }

  // Gdy CRM nie odpowiada, kalendarz się nie wczyta, a link do rezerwacji pokazałby błąd. Termin można ustalić przez telefon.
  addEventListener('load', () => {
    const link = document.querySelector('[data-calendar-slot] [data-load]');
    if (!link || document.getElementById('nc-picker')) return;
    link.href = 'tel:+48696857244';
    link.textContent = 'Zadzwoń i ustal termin';
  });

  // Link do rozwijanego pytania od razu je otwiera.
  const reveal = () => {
    let target = null;
    try { target = document.getElementById(decodeURIComponent(location.hash.slice(1))); } catch { /* zły adres */ }
    if (target?.matches('details')) target.open = true;
  };
  reveal();
  addEventListener('hashchange', reveal);
})();
