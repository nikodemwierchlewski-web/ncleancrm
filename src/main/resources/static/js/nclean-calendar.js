(() => {
  'use strict';
  function locationHint(area) {
    if (!area || area.form.querySelector('[data-location-hint]')) return;
    const hint = document.createElement('details');
    hint.dataset.locationHint = '';
    hint.innerHTML = `<summary>Nie znasz dzielnicy?</summary>
      <label>Wpisz osiedle, np. Jagodno<input type="text" maxlength="120" autocomplete="off"></label>
      <p role="status"></p>`;
    area.closest('div').after(hint);
    const input = hint.querySelector('input'),
      note = hint.querySelector('p');
    // No name on the input: only the confirmed district ID is included in the URL.
    let automatic = false;
    area.addEventListener('change', () => {
      automatic = false;
      input.value = '';
      note.textContent = '';
    });
    input.addEventListener('input', () => {
      const key = input.value
        .toLowerCase()
        .normalize('NFD')
        .replace(/ł/g, 'l')
        .replace(/\p{M}/gu, '')
        .replace(/[^a-z0-9]+/g, ' ')
        .trim();
      const matches = Array.from(area.options).filter(option =>
        option.dataset.names?.split('|').some(name => name && (' ' + key + ' ').includes(' ' + name + ' ')),
      );
      if (automatic) area.value = '';
      automatic = false;
      note.textContent = key
        ? 'Wybierz dzielnicę ręcznie lub doprecyzuj nazwę osiedla. Mieszkasz pod Wrocławiem? Poproś o wycenę, dojeżdżamy też tam.'
        : '';
      if (matches.length === 1) {
        const option = matches[0];
        if (!area.value) {
          area.value = option.value;
          automatic = true;
        }
        note.textContent =
          area.value === option.value
            ? 'Sprawdź wybraną dzielnicę · ' + option.text
            : 'Osiedle sugeruje obszar ' + option.text + '. Sprawdź swój wybór powyżej.';
      }
    });
  }
  locationHint(document.querySelector('body.public-form form[method=get] select[name=area]'));
  // Nowa strona ma gotowe miejsce z nagłówkiem, opisem i linkiem. Na starej kalendarz dokłada całą sekcję.
  const place = document.querySelector('#nc-termin[data-calendar-slot]');
  const hero = document.querySelector('main #Home');
  if (location.pathname !== '/' || document.getElementById('nc-picker') || (!place && !hero)) return;
  const booking = '/crm/rezerwacja';
  const css = document.createElement('link');
  css.rel = 'stylesheet';
  css.href = '/crm/css/nclean-calendar.css?v=4'; // Starsze wydania kazały przeglądarce trzymać ten plik przez rok.
  document.head.append(css);
  const section = place || document.createElement('section');
  if (!place) {
    section.id = 'nc-termin';
    section.setAttribute('aria-labelledby', 'nc-heading');
    section.innerHTML = `
    <h2 id="nc-heading">Wolne terminy we Wrocławiu</h2>
    <p>Dojazd we Wrocławiu jest gratis. A gdy danego dnia i tak pracujemy w Twojej dzielnicy, <strong>za usługę płacisz 10% mniej</strong>.</p>
    <a href="${booking}" data-load>Pokaż wolne godziny</a>
    <p><a href="#Kontakt">Poproś o wycenę przez formularz kontaktowy</a></p>`;
    hero.after(section);
    const phone = hero.querySelector('a[href^="tel:"]'),
      cta = document.createElement('a');
    cta.className = 'nc-calendar-link';
    cta.href = '#nc-termin';
    cta.textContent = 'Sprawdź termin';
    phone?.after(cta);
  }
  const load = section.querySelector('[data-load]');
  load.insertAdjacentHTML(
    'afterend',
    `
    <form hidden id="nc-picker">
      <div class="nc-where">
        <p id="nc-where">Gdzie mamy przyjechać?</p>
        <div class="nc-areas" role="group" aria-labelledby="nc-where"></div>
        <select name="area" hidden></select>
      </div>
      <p class="nc-tip" role="status" data-tip></p>
      <div class="nc-board">
        <div class="nc-month">
          <p class="nc-name" data-month></p>
          <div class="nc-week" aria-hidden="true"><span>Pn</span><span>Wt</span><span>Śr</span><span>Cz</span><span>Pt</span><span>So</span><span>Nd</span></div>
          <div class="nc-grid" role="group" aria-label="Dni, najbliższe 3 tygodnie"></div>
        </div>
        <div class="nc-day">
          <h3 data-title></h3>
          <p class="nc-deal" data-deal></p>
          <div data-times role="group" aria-label="Godzina rozpoczęcia"></div>
          <p class="nc-hint" role="status" data-hint></p>
          <div class="nc-fields">
            <label>Co czyścimy?<select name="service"></select></label>
            <label><span data-unit>Ilość</span><input type="number" inputmode="decimal" step="0.01" min="0.01" max="9999" name="qty" value="1" required></label>
          </div>
          <details data-extras>
            <summary>Dodaj kolejną rzecz</summary>
            <div data-items></div>
          </details>
          <p class="nc-hint" role="status" data-note></p>
          <p class="nc-price" role="status" data-price></p>
          <a class="nc-go" data-go></a>
          <a data-ask>Zapytaj o inny termin</a>
        </div>
      </div>
    </form>
    <p role="status" data-status></p>`,
  );
  const one = selector => section.querySelector(selector);
  const form = one('form'),
    status = one('[data-status]'),
    tip = one('[data-tip]'),
    hint = one('[data-hint]');
  const grid = one('.nc-grid'),
    chips = one('.nc-areas'),
    times = one('[data-times]'),
    go = one('[data-go]');
  const { area, service, qty } = form.elements;
  // Kolory obszarów w CRM to blade tła, na małych kropkach byłyby niewidoczne.
  const COLORS = ['#004aad', '#1a7f3c', '#d9480f', '#9c36b5', '#c2255c', '#0b7285', '#5c4400', '#495057'];
  const DAY = { weekday: 'long', day: 'numeric', month: 'long' };
  const name = (date, format) => new Date(date + 'T12:00').toLocaleDateString('pl-PL', format);
  let controller,
    catalog,
    fitting = null,
    chosen = '',
    hour = '',
    ready = false,
    loading = null,
    timer,
    applied = '',
    missing = [];

  async function get(query = '') {
    controller?.abort();
    const current = (controller = new AbortController());
    const timeout = setTimeout(() => current.abort(), 10000);
    try {
      const response = await fetch(booking + '/kalendarz' + query, {
        signal: current.signal,
        cache: 'no-store',
        redirect: 'error',
      });
      if (response.status === 400) {
        const error = await response.json();
        return controller === current ? { message: error.message || 'Sprawdź usługę i ilość.' } : null;
      }
      if (!response.ok) throw Error();
      const data = await response.json();
      return current === controller ? data : null;
    } catch {
      return controller === current
        ? { message: 'Kalendarz jest chwilowo niedostępny. Zadzwoń lub skorzystaj z formularza kontaktowego.' }
        : null;
    } finally {
      clearTimeout(timeout);
    }
  }

  // Godziny z przeglądu dotyczą najkrótszej usługi. Po wyborze usługi zostają te, w których zdążymy z całością.
  const hours = day => (fitting ? fitting.get(day.date) || [] : day.hours);
  const near = day => area.value !== '' && day.near.includes(Number(area.value));
  const label = () => catalog.areas.find(row => String(row.id) === area.value)?.label;
  const percent = () => catalog.discount + '%';
  const zl = cents =>
    (cents / 100).toLocaleString('pl-PL', { minimumFractionDigits: cents % 100 ? 2 : 0, maximumFractionDigits: 2 }) +
    '\u00a0zł';
  const priced = item =>
    item.label +
    (item.price > 0 ? ' · od ' + zl(Math.round(item.price * 100)) + (item.unit === 'm²' ? '/m²' : '') : '');
  /** Ceny „od” z cennika, nie niższe niż minimalne zamówienie. Usługa bez ceny jest wyceniana osobno, więc wtedy nie ma sumy. */
  function cost() {
    let usual = 0,
      lower = 0;
    for (const item of catalog.services) {
      const amount = String(item.id) === service.value ? qty.value : form.elements['extra_' + item.id]?.value;
      if (!(amount > 0)) continue;
      if (!(item.price > 0)) return null;
      const unit = Math.round(item.price * 100);
      usual += Math.round(unit * amount);
      lower += Math.round((unit - Math.round((unit * catalog.discount) / 100)) * amount);
    }
    const least = (catalog.minimum || 0) * 100;
    return usual ? { usual: Math.max(usual, least), lower: Math.max(lower, least), small: usual < least } : null;
  }
  /** Warunek usługi, na przykład pogoda przy myciu auta. */
  function drawNote() {
    const line = one('[data-note]');
    const notes = catalog.services
      .filter(item => item.note && (String(item.id) === service.value || form.elements['extra_' + item.id]?.value > 0))
      .map(item => item.note);
    // Np. suszenie w procentach. Strona dolicza je do wyceny, a kalendarz liczy same usługi.
    const later = missing.filter(name => catalog.quoted?.includes(name)),
      others = missing.filter(name => !later.includes(name));
    if (others.length)
      notes.push('Ta cena nie obejmuje: ' + others.join(', ') + '. Przypomnij o tym, gdy potwierdzimy termin.');
    // Np. korekta lakieru: w kalendarzu jej nie ma, bo czas zależy od wyceny.
    if (later.length)
      notes.push(
        later.map(name => '„' + name + '”').join(', ') + ': najpierw podamy cenę, a potem razem ustalimy termin.',
      );
    line.hidden = !notes.length;
    line.textContent = notes.join(' ');
  }
  function drawPrice() {
    drawNote();
    const line = one('[data-price]'),
      sum = service.value ? cost() : null,
      day = catalog.days.find(row => row.date === chosen);
    line.hidden = !sum;
    if (!sum) return;
    const deal = day && near(day),
      amount = document.createElement('strong');
    amount.textContent = 'od ' + zl(deal ? sum.lower : sum.usual);
    line.replaceChildren(
      'Cena ',
      amount,
      deal && sum.lower < sum.usual ? ' zamiast ' + zl(sum.usual) : '',
      sum.small ? '. To minimalne zamówienie, w tej kwocie wyczyścimy coś jeszcze.' : '',
      '. Dokładną kwotę potwierdzimy przed przyjazdem.'.slice(sum.small ? 1 : 0),
    );
  }

  function drawDays() {
    const best = catalog.days.filter(day => near(day) && hours(day).length);
    const open = catalog.days.filter(day => hours(day).length);
    if (!open.some(day => day.date === chosen)) chosen = (best[0] || open[0])?.date || '';
    grid.replaceChildren();
    const first = (new Date(catalog.days[0].date + 'T12:00').getDay() + 6) % 7;
    for (let i = 0; i < first; i++) grid.append(document.createElement('span'));
    catalog.days.forEach((day, index) => {
      const free = hours(day).length > 0,
        deal = free && near(day),
        cell = document.createElement('button');
      const places = catalog.areas.filter(row => day.near.includes(row.id));
      cell.type = 'button';
      cell.dataset.date = day.date;
      cell.disabled = !free;
      cell.className = deal ? 'nc-near' : '';
      cell.setAttribute('aria-pressed', String(day.date === chosen));
      const number = document.createElement('b'),
        note = document.createElement('small');
      number.textContent = Number(day.date.slice(8));
      if (index === 0 || day.date.endsWith('-01')) {
        const month = document.createElement('em');
        month.textContent = ' ' + name(day.date, { month: 'short' });
        number.append(month);
      }
      let state = day.state === 'closed' ? 'nieczynne' : 'zajęte';
      if (!free) note.textContent = index === 0 ? 'dziś' : day.state === 'closed' ? '' : 'zajęte';
      else if (area.value) {
        note.textContent = deal ? '−' + percent() : 'wolne';
        state = deal ? 'wolne, ' + percent() + ' taniej' : 'zwykła cena';
      } else {
        for (const row of places) {
          const dot = document.createElement('i'),
            town = document.createElement('span');
          dot.style.background = row.color;
          town.textContent = row.label;
          note.append(dot, town, ' ');
        }
        if (!places.length) note.textContent = 'wolne';
        state = places.length ? 'wolne, pracujemy w tych dzielnicach' : 'wolne';
      }
      // Nazwa dla czytnika i sterowania głosem zaczyna się od tego, co widać na przycisku.
      cell.setAttribute(
        'aria-label',
        [
          (number.textContent + ' ' + note.textContent).trim(),
          name(day.date, DAY),
          state === note.textContent ? '' : state,
        ]
          .filter(Boolean)
          .join(', '),
      );
      cell.append(number, ' ', note);
      grid.append(cell);
    });
    for (const chip of chips.children) chip.setAttribute('aria-pressed', String(chip.dataset.area === area.value));
    if (!area.value) tip.textContent = 'Wybierz dzielnicę, a zaznaczymy dni z ceną niższą o ' + percent() + '.';
    else if (best.length)
      tip.textContent =
        label() + ': dni z ceną niższą o ' + percent() + ' są żółte. Najbliższy to ' + name(best[0].date, DAY) + '.';
    else
      tip.textContent =
        label() +
        ': w najbliższych 3 tygodniach nie ma jeszcze dnia z rabatem. Możesz wybrać każdy wolny termin w zwykłej cenie.';
    drawDay();
  }

  function url(slot) {
    const query = new URLSearchParams();
    for (const [key, value] of new FormData(form)) if (value !== '') query.set(key, value);
    query.set('preferred', slot);
    return booking + '?' + query + '#terminy';
  }
  function drawDay() {
    const day = catalog.days.find(row => row.date === chosen);
    one('[data-title]').textContent = day ? name(day.date, DAY) : 'Brak wolnych godzin';
    const deal = one('[data-deal]');
    deal.hidden = !day || !near(day);
    const sum = service.value ? cost() : null;
    deal.textContent = deal.hidden
      ? ''
      : 'Tego dnia pracujemy w Twojej dzielnicy. ' +
        (sum && sum.lower === sum.usual
          ? 'Rabat ' + percent() + ' działa od zamówień powyżej ' + catalog.minimum + ' zł.'
          : 'Płacisz ' + percent() + ' mniej.');
    times.replaceChildren();
    const list = day ? hours(day) : [];
    if (hour && !list.includes(hour)) {
      hint.textContent = 'O ' + hour + ' nie zdążymy z całością. Wybierz inną godzinę.';
      hour = '';
    }
    for (const start of list) {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = start;
      button.setAttribute('aria-pressed', String(start === hour));
      times.append(button);
    }
    drawGo();
  }
  function drawGo() {
    drawPrice();
    const picked = area.value && service.value;
    go.textContent = hour
      ? 'Rezerwuj: ' + name(chosen, { weekday: 'short', day: 'numeric', month: 'long' }) + ', ' + hour
      : 'Wybierz godzinę';
    go.href = picked && hour ? url(chosen + 'T' + hour) : booking;
    one('[data-ask]').href = picked ? url('ask') : '#Kontakt';
  }

  // Sprawdza godziny dla całego zlecenia. Dzielnica zmienia tylko cenę, więc nie wymaga nowego pytania.
  async function check() {
    clearTimeout(timer);
    ready = false;
    if (!service.value) {
      controller?.abort();
      controller = null;
      fitting = null;
      hint.textContent = '';
      return drawDays();
    }
    if (!form.checkValidity()) {
      hint.textContent = 'Sprawdź ilość.';
      return;
    }
    hint.textContent = 'Sprawdzanie godzin…';
    const query = new URLSearchParams();
    for (const [key, value] of new FormData(form)) if (value !== '') query.set(key, value);
    if (!area.value) query.set('area', catalog.areas[0].id);
    const data = await get('?' + query);
    if (!data) return;
    if (!Array.isArray(data.slots)) {
      hint.textContent = data.message;
      return;
    }
    fitting = new Map();
    for (const slot of data.slots)
      if (slot.free) {
        const key = slot.time.slice(0, 10);
        if (!fitting.has(key)) fitting.set(key, []);
        fitting.get(key).push(slot.time.slice(11, 16));
      }
    ready = true;
    hint.textContent = fitting.size
      ? 'Zajmie ok. ' + data.minutes + ' min. Pokazujemy godziny, w których zdążymy.'
      : 'Nie ma tylu wolnych godzin z rzędu. Zapytaj o inny termin.';
    drawDays();
  }

  // Strona podaje, co klient już wybrał: [[pozycja z cennika, ilość]] i osiedle. Nieznaną nazwę klient wybiera sam.
  function known() {
    const address = new URLSearchParams(location.search);
    const picks = window.ncleanWybrane?.length
      ? window.ncleanWybrane
      : address.getAll('wybrane').map(row => {
          const cut = row.lastIndexOf('*');
          return [row.slice(0, cut), Number(row.slice(cut + 1))];
        });
    const counts = new Map(),
      unknown = picks
        .filter(([name, count]) => count > 0 && !catalog.services.some(item => item.site?.[name]))
        .map(([name]) => name);
    for (const [name, count] of picks)
      for (const item of catalog.services) {
        const units = item.site?.[name];
        if (units && count > 0)
          counts.set(item.id, Math.round(((counts.get(item.id) || 0) + units * count) * 100) / 100);
      }
    return { counts, unknown, town: window.ncleanOkolica || address.get('dzielnica') || '' };
  }
  function lockMain() {
    one('[data-unit]').textContent =
      catalog.services.find(item => String(item.id) === service.value)?.unit === 'm²' ? 'Ile m²' : 'Ilość';
    for (const field of section.querySelectorAll('[data-items] input')) {
      field.disabled = field.name === 'extra_' + service.value;
      field.parentElement.hidden = field.disabled;
      if (field.disabled) field.value = '';
    }
  }
  function apply() {
    const { counts, unknown, town } = known(),
      same = JSON.stringify([...counts, unknown]) + town;
    if (same === applied) return;
    applied = same;
    missing = unknown;
    if (town && !area.value) {
      const field = one('[data-location-hint] input');
      field.value = town;
      field.dispatchEvent(new Event('input'));
    }
    if (counts.size) {
      const [[main, amount], ...others] = counts;
      service.value = String(main);
      qty.value = amount;
      for (const field of section.querySelectorAll('[data-items] input')) field.value = '';
      lockMain();
      for (const [id, count] of others) form.elements['extra_' + id].value = count;
      one('[data-extras]').open = others.length > 0;
      check();
    } else drawDays();
  }

  async function start() {
    status.textContent = 'Wczytywanie kalendarza…';
    const data = await get();
    status.textContent = '';
    if (!data?.services?.length || !data.areas?.length || !data.days?.some(day => day.hours.length)) {
      status.textContent =
        data?.message || 'Nie ma teraz wolnych godzin online. Zadzwoń lub zapytaj przez formularz kontaktowy.';
      return false;
    }
    catalog = data;
    one('[data-month]').textContent = [...new Set(catalog.days.map(day => name(day.date, { month: 'long' })))].join(
      ' – ',
    );
    catalog.areas.forEach((row, index) => (row.color = COLORS[index % COLORS.length]));
    area.append(new Option('', ''));
    for (const row of catalog.areas) {
      const option = new Option(row.label, String(row.id)),
        chip = document.createElement('button'),
        dot = document.createElement('i');
      option.dataset.names = row.names.join('|');
      area.add(option);
      chip.type = 'button';
      chip.dataset.area = row.id;
      dot.style.background = row.color;
      chip.append(dot, row.label);
      chips.append(chip);
    }
    locationHint(area);
    // Lista jest ukryta, więc podpowiedź osiedla od razu zaznacza dzielnicę w kalendarzu.
    one('[data-location-hint] input').addEventListener('input', event => {
      event.stopPropagation();
      drawDays();
    });
    service.append(new Option('Wybierz', ''));
    const items = one('[data-items]');
    one('[data-extras]').hidden = catalog.services.length < 2;
    let group = null;
    for (const item of catalog.services) {
      if (item.group && item.group !== group?.label) {
        group = document.createElement('optgroup');
        group.label = item.group;
        service.append(group);
      }
      (group || service).append(new Option(priced(item), String(item.id)));
      const row = document.createElement('label'),
        field = document.createElement('input');
      row.textContent = priced(item);
      Object.assign(field, {
        type: 'number',
        inputMode: 'decimal',
        step: '0.01',
        min: '0.01',
        max: '9999',
        placeholder: 'Ilość',
        name: 'extra_' + item.id,
      });
      row.append(field);
      items.append(row);
    }
    if (catalog.demo) {
      const demo = document.createElement('p');
      demo.textContent = 'Tryb testowy. Używaj tylko fikcyjnych danych i zdjęć.';
      form.prepend(demo);
    }
    chips.addEventListener('click', event => {
      const chip = event.target.closest('button');
      if (!chip) return;
      area.value = area.value === chip.dataset.area ? '' : chip.dataset.area;
      area.dispatchEvent(new Event('change'));
      chosen = hour = ''; // Nowa dzielnica zaczyna od najbliższego dnia z rabatem.
      drawDays();
    });
    grid.addEventListener('click', event => {
      const cell = event.target.closest('button');
      if (!cell) return;
      chosen = cell.dataset.date;
      hour = '';
      for (const other of grid.querySelectorAll('button')) other.setAttribute('aria-pressed', String(other === cell));
      drawDay();
      // Na telefonie godziny są pod kalendarzem.
      one('.nc-day').scrollIntoView?.({
        block: 'nearest',
        behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
      });
    });
    times.addEventListener('click', event => {
      const button = event.target.closest('button');
      if (!button) return;
      hour = button.textContent;
      for (const other of times.children) other.setAttribute('aria-pressed', String(other === button));
      drawGo();
    });
    // Przycisk działa zawsze: gdy czegoś brakuje, prowadzi do tego miejsca.
    go.addEventListener('click', event => {
      if (ready && hour && area.value) return;
      event.preventDefault();
      const [field, where, text] = !hour
        ? [times.querySelector('button'), hint, 'Wybierz godzinę.']
        : !service.value
          ? [service, hint, 'Wybierz, co czyścimy.']
          : !area.value
            ? [chips.querySelector('button'), tip, 'Wybierz dzielnicę, żeby zarezerwować godzinę.']
            : [];
      if (!field) return void check(); // Ilość właśnie się zmieniła albo połączenie zawiodło.
      where.textContent = text;
      field.focus();
    });
    service.addEventListener('change', () => {
      lockMain();
      check();
    });
    form.addEventListener('input', event => {
      if (event.target === service) return;
      clearTimeout(timer);
      ready = false; // Stare godziny mogą nie pasować do nowej ilości.
      timer = setTimeout(check, 400);
    });
    form.addEventListener('submit', event => {
      event.preventDefault();
      check();
    });
    load.hidden = true;
    form.hidden = false;
    drawDays();
    return true;
  }
  /** Wczytuje kalendarz raz, a po błędzie próbuje znowu przy następnym dotknięciu. */
  async function open() {
    const ok = await (loading ||= start());
    if (ok) apply();
    else loading = null;
  }
  load.addEventListener('click', event => {
    event.preventDefault();
    open();
  });
  // Każdy link „Sprawdź termin” podaje kalendarzowi rzeczy wybrane w oknie wyceny.
  document.addEventListener('click', event => {
    const link = event.target.closest?.('a[href$="#nc-termin"]');
    if (link && link.pathname === location.pathname) open();
  });
  if (!window.IntersectionObserver || location.hash === '#nc-termin') open();
  else {
    const watch = new IntersectionObserver(
      rows => {
        if (!rows.some(row => row.isIntersecting)) return;
        watch.disconnect();
        open();
      },
      { rootMargin: '900px' },
    );
    watch.observe(section);
  }
})();
