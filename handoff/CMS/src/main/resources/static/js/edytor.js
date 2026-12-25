// Edytor treści, w którym pisanie wygląda jak gotowa strona. Wczytuje się przed panel.js, a ten przy zapisie woła panelEditors().
(() => {
  'use strict';
  const opened = new Map(), BAR = { toolbar_mode: 'sliding', toolbar_sticky: true };

  // Starsze podstrony i wpisy mają dawny wygląd wpisany w znaczniki. Strona go nie pokazuje: PageLook.java po tych
  // stylach rozpoznaje cenę, zaletę czy przycisk i nadaje im klasę z site.scss. Edytor robi to samo, ale tylko na ekranie.
  // Prawdziwe style i klasy czekają w data-styl i data-klasa, a przy zapisie wracają na swoje miejsce.
  const style = (element, name) => new RegExp('(?:^|;)\\s*' + name + '\\s*:\\s*([^;!]+)', 'i').exec(element.getAttribute('style') || '')?.[1].trim().toLowerCase() || '';
  const color = element => style(element, 'background(?:-color)?').replaceAll(' ', '');
  const dark = element => ['#111', '#1a7f3c'].includes(color(element)) && Boolean(element.querySelector('h2, h3'));
  const NOTHING = ['nclean', 'zakres usług', 'proces czyszczenia', 'korzyści dla klienta', 'zobacz także'];

  function dress(html, page) {
    const root = new DOMParser().parseFromString(html, 'text/html').body, names = new Map();
    const each = (selector, look) => { for (const element of root.querySelectorAll(selector)) if (!names.has(element)) { const name = look(element); if (name != null) names.set(element, name); } };
    const link = a => a.getAttribute('href') || '', inside = a => /^(?:\.\.)?\/(?!\/)/.test(link(a));
    const big = a => a.matches('p > a[href^="tel:"]:only-child') && a.parentElement.textContent.trim() === a.textContent.trim();

    // Tych rzeczy strona też nie pokazuje: pustych akapitów, ptaszka, który zastąpiła gwiazdka z logo,
    // etykiet, które nic nie mówią, i drugiego przycisku z telefonem obok dużego numeru.
    each('p, h1, h2, h3', line => line.children.length || line.textContent.trim() ? null : 'panel-hide');
    each('div, span', mark => mark.textContent.trim() === '✓' ? 'panel-hide' : null);
    each('div', box => {
      const label = box.classList.contains('nclean-badge') || !box.children.length && color(box) && !box.closest('.nclean-price-grid')
        && (style(box, 'display') === 'inline-block' || style(box, 'position') === 'absolute');
      const text = box.textContent.trim();
      return !label || !text ? null : NOTHING.includes(text.toLowerCase()) ? 'panel-hide' : text.startsWith('★') ? 'proof' : 'caption';
    });
    each('div, section', box => {
      const calls = dark(box) ? [...box.querySelectorAll('a[href^="tel:"]')] : [];
      if (calls.some(big)) for (const call of calls) names.set(call, big(call) ? 'callBig' : 'panel-hide');
      return null;
    });
    each('a', call => big(call) ? 'callBig' : null);
    each('.nclean-price-grid', () => 'priceRows');
    each('.nclean-price-card-inner', () => 'priceRow');
    each('.nclean-price-grid > div', card => card.querySelector('.nclean-price-card-inner') ? null : 'priceRow');
    each('.nclean-price-badge, .nclean-price-grid > div > div:last-child', amount => amount.children.length ? null : 'priceAmount');
    each('div[style*="relative"]', box => box.querySelector('img') ? 'shot' : null);
    each('div[class^="nclean-grid"], .nclean-service-grid, .nclean-facts, div[style*="grid"]', grid => {
      const cells = [...grid.children];
      if (cells.some(cell => cell.matches('details'))) return 'qa';
      const cards = cells.some(cell => cell.matches('div') && style(cell, 'border-left'));
      let kind = null;
      for (const cell of cells) {
        if (names.get(cell) === 'shot') kind = 'shots';
        else if (cell.matches('a') && style(cell, 'border-left')) names.set(cell, 'linkCard'), kind = 'linkCards';
        else if (cards) {
          names.set(cell, 'card'), kind = 'cards';
          for (const a of cell.querySelectorAll(':scope > a, :scope > p > a[href*="#Kontakt"]')) names.set(a, link(a).includes('#Kontakt') ? 'btn' : 'more');
        }
        else if (color(cell)) kind = grid.matches('.nclean-facts') ? 'facts' : 'points', names.set(cell, kind.slice(0, -1));
      }
      return kind;
    });
    each('a', button => {
      if (!button.classList.contains('nclean-button') && !(style(button, 'display') && color(button))) return null;
      const row = button.parentElement;
      if (style(row, 'display') === 'flex') names.set(row, 'go');
      return link(button).includes('#Kontakt') ? 'btn' : link(button).startsWith('#') ? 'more' : 'btn btn--line';
    });
    // Same linki jeden pod drugim, na przykład „Zobacz także”, i dzielnice rozdzielone kropkami.
    each('section', section => {
      const rows = [...section.children].filter(part => !part.matches('h2, h3') && !names.has(part)), links = rows.filter(part => part.matches('a') && inside(part));
      if (links.length > 1 && rows.every(part => links.includes(part) || part.matches('br'))) for (const a of links) names.set(a, 'linkCard');
      return null;
    });
    each('p', line => {
      const own = [...line.childNodes].filter(part => part.nodeType === 3).map(part => part.data).join('');
      return line.children.length && /^[•\s]*$/.test(own) && (own.includes('•') || names.get(line.parentElement) === 'card')
        && [...line.children].every(a => /^(?:\/|(?:\.\.\/)+)wroclaw\//.test(link(a))) ? 'chips' : null;
    });
    each('p.nclean-small-text', () => 'small');
    if (page) {
      const EFFECT = 'Efekt przed i po', effect = root.textContent.includes(EFFECT);
      let mist = false, gallery = false;
      // Wstęp z cenami jest cały na niebieskim. W dzielnicach niebieski jest tylko nagłówek, a reszta stoi pod nim.
      each('section.nclean-hero-inner', top => {
        const lead = [...top.children].find(part => part.matches('p') && !names.has(part)), title = top.querySelector('h1');
        if (lead) names.set(lead, 'lead');
        gallery = [...top.querySelectorAll('.nclean-facts')].some(facts => facts.textContent.includes('zł'));
        if (gallery) {
          // Krótkie zdania zostają pod przyciskami, a dłuższy akapit strona przenosi niżej, na białe tło.
          let room = 200;
          for (const line of top.querySelectorAll(':scope > p')) if (!names.has(line)) {
            room -= line.textContent.replace(/\s+/g, ' ').trim().length;
            if (room > 0) names.set(line, 'small');
            else mist = true;
          }
          return 'hero onDark';
        }
        if (title) names.set(title, 'panel-hero');
        return 'band';
      });
      each('section', section => {
        if (dark(section)) return 'band band--deep onDark';
        if (section.querySelector('h2')) mist = !mist;
        const look = 'band' + (mist ? '' : ' band--mist');
        // Za tą sekcją strona usługi ma galerię zdjęć, więc białe i jasnoniebieskie tła zamieniają się miejscami.
        if (gallery && (effect ? section.textContent.includes(EFFECT) : section.querySelector('.nclean-price-grid'))) gallery = false, mist = !mist;
        return look;
      });
    }
    each('div, section', box => dark(box) ? 'callout onDark' : color(box) === '#e6f7ed' ? 'note' : box.matches('section') ? ''
      : color(box) === '#ffffff' ? 'plain' : !page && box.querySelector(':scope > section') ? 'text' : null);

    for (const [element, name] of names) {
      element.dataset.klasa = element.className;
      element.className = name;
    }
    for (const element of root.querySelectorAll('[style]')) {
      // Na stronie działają tylko reguły bez „!important”, na przykład wyśrodkowanie z paska edytora.
      const rules = element.getAttribute('style').split(';').map(rule => rule.trim()).filter(Boolean);
      const old = rules.filter(rule => /!important|^line-height/i.test(rule)), own = rules.filter(rule => !old.includes(rule));
      if (!old.length) continue;
      element.dataset.styl = old.join('; ');
      if (own.length) element.setAttribute('style', own.join('; '));
      else element.removeAttribute('style');
    }
    // Zdjęcie z panelu w rozmiarze ekranu, także gdy adres zaczyna się od „../”. Przy zapisie edytor bierze data-mce-src.
    for (const image of root.querySelectorAll('img[src]')) {
      const source = image.getAttribute('src'), own = /^(?:(?:https?:\/\/(?:www\.)?nclean\.pl)?\/|(?:\.\.\/)+)(?:uploads|images)\/([^/?#]+\.(?:jpe?g|png|webp))$/i.exec(source);
      if (!own) continue;
      image.dataset.mceSrc = source;
      image.setAttribute('src', '/uploads/mini/800/' + own[1]);
    }
    return root.innerHTML;
  }

  /** Przy zapisie i w oknie z kodem HTML treść ma swoje prawdziwe klasy i style. */
  function undress(editor) {
    editor.serializer.addAttributeFilter('data-klasa', nodes => nodes.forEach(node => {
      node.attr('class', node.attr('data-klasa') || null);
      node.attr('data-klasa', null);
    }));
    editor.serializer.addAttributeFilter('data-styl', nodes => nodes.forEach(node => {
      // Edytor ma własną kopię stylu i czasem nadpisuje nią wynik dopiero po nas, więc zmieniamy oba miejsca.
      const kept = node.attr('data-mce-style'), all = [node.attr('data-styl'), kept ?? node.attr('style')].filter(Boolean).join('; ') + ';';
      node.attr('style', all);
      if (kept != null) node.attr('data-mce-style', all);
      node.attr('data-styl', null);
    }));
  }

  window.tinymce?.init({
    selector: 'textarea.editor',
    plugins: 'link lists media code emoticons autosave autoresize',
    toolbar: 'blocks | bold italic | bullist numlist | link media | undo redo | alignleft aligncenter alignright alignjustify | outdent indent | code emoticons restoredraft',
    block_formats: 'Zwykły tekst=p; Nagłówek=h2; Mniejszy nagłówek=h3',
    menubar: false,
    elementpath: false,
    visual: false,
    // Pole rośnie z tekstem, więc przewija się tylko strona, a pasek z przyciskami zostaje na górze ekranu.
    ...BAR,
    mobile: BAR,
    min_height: 360,
    autoresize_bottom_margin: 16,
    // Ten sam arkusz co na stronie: te same litery, nagłówki, listy i linki.
    content_css: [...document.querySelectorAll('link[data-wyglad]')].map(sheet => sheet.href),
    // Odpowiedzi na pytania są w edytorze rozwinięte, żeby dało się je zmienić. Na stronie zostają zwinięte.
    details_initial_state: 'expanded',
    details_serialized_state: 'collapsed',
    language: 'pl',
    promotion: false,
    paste_as_text: true,
    entity_encoding: 'raw',
    // Bez tych dwóch ustawień edytor sam przerabia linki i odstępy w gotowych podstronach.
    convert_urls: false,
    remove_trailing_brs: false,
    autosave_retention: '1440m',
    setup(editor) {
      const field = editor.getElement(), html = field.value, page = field.name === 'pageBody';
      // Dwóch podpowiedzi nie ma w polskim tłumaczeniu. Dopisane wcześniej zatrzymałyby wczytanie całej reszty.
      editor.on('ScriptsLoaded', () => window.tinymce.addI18n('pl', { 'Reveal or hide additional toolbar items': 'Więcej narzędzi', 'Block {0}': 'Rodzaj tekstu: {0}' }));
      editor.on('BeforeSetContent', event => {
        if (event.format !== 'raw' && !event.selection && /\s(?:style|class|src)=/.test(event.content)) event.content = dress(event.content, page);
      });
      editor.on('PreInit', () => {
        undress(editor);
        editor.getBody().classList.add(page && html.includes('nclean-hero-inner') ? 'panel-page' : 'text');
      });
      editor.on('init', () => opened.set(editor, { field, html, shown: editor.getContent() }));
    }
  });

  /** Edytor zapisuje HTML po swojemu. Treść, której nikt nie zmienił, wraca do bazy co do znaku. */
  window.panelEditors = () => {
    window.tinymce?.triggerSave();
    for (const [editor, { field, html, shown }] of opened) if (editor.getContent() === shown) field.value = html;
  };
})();
