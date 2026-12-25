// Panel właściciela: edytor treści, zdjęcia z telefonu i zapis, który nie gubi wpisanego tekstu.
(() => {
  'use strict';
  const MB = 1024 * 1024, ONE = 15 * MB, ALL = 75 * MB, SIDE = 2560;

  // Po zapisaniu długiego formularza wracamy tam, gdzie był palec, a nie na samą górę.
  const PLACE = 'panel-miejsce', here = location.pathname, stored = (sessionStorage.getItem(PLACE) || '').split('|');
  sessionStorage.removeItem(PLACE);
  addEventListener('load', () => { if (stored[0] === here && document.querySelector('.panel-toast')) scrollTo(0, Number(stored[1])); });

  const opened = new Map();

  if (window.tinymce) tinymce.init({
    selector: 'textarea.editor',
    plugins: 'link lists media code emoticons autosave',
    toolbar: 'blocks bold italic | bullist numlist | link | alignleft aligncenter alignright alignjustify | outdent indent | code emoticons restoredraft',
    block_formats: 'Zwykły tekst=p; Nagłówek=h2; Mniejszy nagłówek=h3',
    toolbar_mode: 'floating',
    language: 'pl',
    promotion: false,
    paste_as_text: true,
    entity_encoding: 'raw',
    // Bez tych dwóch ustawień edytor sam przerabia linki i odstępy w gotowych podstronach.
    convert_urls: false,
    remove_trailing_brs: false,
    autosave_retention: '1440m',
    setup(editor) {
      const field = editor.getElement(), html = field.value;
      editor.on('init', () => opened.set(editor, { field, html, shown: editor.getContent() }));
    }
  });

  /** Edytor zapisuje HTML po swojemu. Treść, której nikt nie zmienił, wraca do bazy co do znaku. */
  function saveEditors() {
    if (!window.tinymce) return;
    tinymce.triggerSave();
    for (const [editor, { field, html, shown }] of opened) if (editor.getContent() === shown) field.value = html;
  }

  /** Zmniejsza zdjęcie jeszcze w telefonie. Gdy się nie uda, zrobi to serwer. */
  async function shrink(file) {
    if (file.type !== 'image/jpeg') return file;
    const image = new Image(), address = URL.createObjectURL(file);
    try {
      image.src = address;
      await image.decode();
      const scale = SIDE / Math.max(image.naturalWidth, image.naturalHeight);
      if (scale >= 1) return file;
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(image.naturalWidth * scale);
      canvas.height = Math.round(image.naturalHeight * scale);
      canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
      const small = await new Promise(done => canvas.toBlob(done, 'image/jpeg', 0.88));
      return small && small.size < file.size ? new File([small], file.name, { type: 'image/jpeg' }) : file;
    } catch {
      return file;
    } finally {
      URL.revokeObjectURL(address);
    }
  }

  /** Zwraca powód, dla którego nie można wysłać zdjęć, albo pusty tekst. */
  async function photos(form, say) {
    const inputs = [...form.querySelectorAll('input[type=file]')].filter(input => input.files.length);
    const count = inputs.reduce((sum, input) => sum + input.files.length, 0);
    let done = 0, total = 0;
    if (count > 100) return 'Dodaj najwyżej 100 zdjęć naraz.';
    for (const input of inputs) {
      const ready = [];
      for (const file of input.files) {
        if (!/\.(jpe?g|png|webp|gif|avif)$/i.test(file.name)) return `„${file.name}” to nie jest zdjęcie JPG, PNG ani WebP.`;
        say(`Przygotowuję zdjęcia: ${++done} z ${count}…`);
        const small = await shrink(file);
        if (small.size > ONE) return `„${file.name}” ma ponad 15 MB. Wybierz mniejsze zdjęcie.`;
        total += small.size;
        ready.push(small);
      }
      try {
        const box = new DataTransfer();
        ready.forEach(file => box.items.add(file));
        input.files = box.files;
      } catch { /* Starsza przeglądarka wyśle oryginały. */ }
    }
    return total > ALL ? 'Zdjęcia mają razem ponad 75 MB. Część dodaj teraz, resztę po zapisaniu.' : '';
  }

  /** Po długim pisaniu sesja mogła wygasnąć. Sprawdzamy to przed wysłaniem, a nie po stracie tekstu. */
  async function session(form) {
    const answer = await fetch('/panel-blog', { cache: 'no-store' }).catch(() => null);
    if (!answer) return 'Brak internetu. Tekst został na tej stronie, spróbuj ponownie za chwilę.';
    if (!answer.ok || new URL(answer.url).pathname !== '/panel-blog')
      return 'Sesja wygasła. Zaloguj się w nowej karcie, wróć tutaj i spróbuj jeszcze raz. Tekst zostaje na tej stronie.';
    const page = new DOMParser().parseFromString(await answer.text(), 'text/html');
    const token = page.querySelector('input[name=_csrf]'), field = form.querySelector('input[name=_csrf]');
    if (token && field) field.value = token.value;
    return '';
  }

  for (const form of document.querySelectorAll('form[data-panel]')) {
    const button = form.querySelector('[type=submit]:not([formaction], [disabled])');
    if (!button) continue;
    const message = document.createElement('p');
    message.className = 'panel-message';
    message.setAttribute('role', 'status');
    button.before(message);
    let busy = false;
    const say = (text, bad) => {
      message.textContent = text;
      message.classList.toggle('panel-message-bad', Boolean(bad));
    };
    form.addEventListener('submit', async event => {
      if (event.submitter?.hasAttribute('formaction')) {
        // Podgląd w nowej karcie nie potrzebuje wysyłania zdjęć.
        const files = form.querySelectorAll('input[type=file]');
        files.forEach(input => { input.disabled = true; });
        setTimeout(() => files.forEach(input => { input.disabled = false; }));
        return;
      }
      event.preventDefault();
      if (busy) return;
      busy = true;
      const problem = await photos(form, say) || (say(form.dataset.panel || 'Zapisuję…'), await session(form));
      if (problem) {
        busy = false;
        say(problem, true);
        return;
      }
      saveEditors();
      sessionStorage.setItem(PLACE, here + '|' + Math.round(scrollY));
      // Wprost z przeglądarki, bo edytor podmienia form.submit() i znów wpisałby swoją wersję.
      HTMLFormElement.prototype.submit.call(form);
    });
    // Powrót przyciskiem „Wstecz” ma dać formularz gotowy do ponownego zapisania.
    addEventListener('pageshow', () => { busy = false; say(''); });
  }

  // Listy w usłudze: kroki, pytania, cennik. Nowy wiersz powstaje z ukrytego wzoru.
  for (const box of document.querySelectorAll('[data-rows]')) {
    const add = box.querySelector('[data-add]');
    let next = box.querySelectorAll('[data-row]').length;
    box.addEventListener('click', event => {
      event.target.closest('[data-remove]')?.closest('[data-row]').remove();
      if (!event.target.closest('[data-add]')) return;
      const row = box.querySelector('template').content.firstElementChild.cloneNode(true);
      row.querySelectorAll('[name]').forEach(field => { field.name = field.name.replace('#', next); });
      next++;
      add.before(row);
      row.querySelector('input').focus();
    });
  }

  // Szukanie na liście, także bez polskich liter.
  const search = document.querySelector('[data-search]');
  if (search) {
    const plain = text => text.toLowerCase().replaceAll('ł', 'l').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
    search.hidden = false;
    search.addEventListener('input', () => {
      for (const row of document.querySelectorAll('.panel-list > li')) row.hidden = !plain(row.querySelector('h2').textContent).includes(plain(search.value.trim()));
      for (const group of document.querySelectorAll('.panel section')) group.hidden = !group.querySelector('li:not([hidden])');
    });
  }
})();
