/* Refresh CSRF before a deliberate write; never replay a mutation automatically.
   Only a request refused for its key, before any change, is sent once more with a new one. */
(() => {
  const original = window.fetch.bind(window);
  addEventListener('beforeunload', e => {
    if (window.NcleanDrafts?.hasDirty()) {
      e.preventDefault();
      e.returnValue = '';
    }
  });
  const hold = (form, button) => {
    form.dataset.saving = 'true';
    form.setAttribute('aria-busy', 'true');
    if (button) button.disabled = true;
  };
  const release = (form, button) => {
    delete form.dataset.saving;
    delete form.dataset.motionNativePending;
    form.removeAttribute('aria-busy');
    if (button) button.disabled = false;
  };
  const errorPlace = form => {
    let notice = form.querySelector('.session-form-error,.form-error');
    if (!notice) {
      notice = document.createElement('p');
      notice.className = 'session-form-error form-error';
      form.prepend(notice);
    }
    notice.classList.add('session-form-error');
    notice.setAttribute('role', 'alert');
    return notice;
  };
  const explain = (form, message) => {
    const notice = errorPlace(form);
    notice.textContent = message;
    for (let p = notice.parentElement; p && p !== form; p = p.parentElement) if (p.tagName === 'DETAILS') p.open = true;
    notice.scrollIntoView({ block: 'nearest' });
  };
  // The browser itself sends these forms and shows an error page when the key is old, so the key is renewed first.
  async function freshLogin(form) {
    try {
      const page = await original(Nclean.url('/login'), { cache: 'no-store' });
      if (page.redirected && Nclean.path(page.url) !== '/login') {
        location.assign(page.url);
        return false;
      }
      const key = new DOMParser()
        .parseFromString(await page.text(), 'text/html')
        .querySelector('input[name="_csrf"]')?.value;
      const field = form.querySelector('input[name="_csrf"]');
      if (key && field) field.value = key;
    } catch {
      /* Without a connection the browser shows its own page. */
    }
    return true;
  }
  async function freshKey(form, path) {
    const checked = await fetch(Nclean.url('/session'), { method: 'POST', body: new FormData() });
    if (checked.ok) return true;
    if (path === '/logout' && checked.status === 401) {
      location.assign(Nclean.url('/login'));
      return false;
    }
    explain(
      form,
      (await checked.json().catch(() => null))?.message || 'Nie udało się sprawdzić zalogowania. Ponów zapis.',
    );
    return false;
  }
  async function sendByBrowser(form, button, path) {
    hold(form, button);
    let ready = false;
    try {
      ready = await (path === '/login' ? freshLogin(form) : freshKey(form, path));
    } finally {
      release(form, button);
    }
    if (!ready) return;
    window.NcleanDrafts?.saved(form);
    form.dataset.ready = 'true';
    form.requestSubmit(button);
  }
  // The reason in the answer: a short JSON message or the alert of a returned page.
  async function refusal(response) {
    if (response.headers.get('content-type')?.includes('application/json')) {
      const result = await response.json();
      return result?.message || result?.error;
    }
    const page = new DOMParser().parseFromString(await response.text(), 'text/html');
    return page.querySelector('[role=alert]')?.textContent;
  }
  async function sendByScript(form, submitter, target) {
    const body = new FormData(form);
    if (submitter?.name) body.append(submitter.name, submitter.value);
    errorPlace(form);
    const button = submitter || form.querySelector('button[type=submit],button:not([type])');
    hold(form, button);
    try {
      const quote = form.hasAttribute('data-quote') || form.hasAttribute('data-located');
      const response = await fetch(
        target.url,
        quote
          ? { method: 'POST', body: new URLSearchParams(body), headers: { 'X-Nclean-Quote': '1' } }
          : { method: 'POST', body },
      );
      if (!response.ok)
        throw Error(
          (await refusal(response)) ||
            'Zapis nie powiódł się. Sprawdź dane lub sesję. Wpisane pola pozostają w tej karcie.',
        );
      window.NcleanDrafts?.saved(form);
      const destination =
        quote && response.status === 204
          ? new URL(response.headers.get('Location'), location.origin)
          : new URL(response.redirected ? response.url : location.href);
      if (target.id === 'fuel-purchase-form') destination.hash = 'purchases';
      if (destination.href === location.href) location.reload();
      else location.assign(destination.href);
    } catch (e) {
      explain(form, e.message);
    } finally {
      release(form, button);
    }
  }
  // One native-form transport; feature-owned async forms preventDefault before this handler.
  addEventListener('submit', event => {
    const form = event.target;
    if (event.defaultPrevented) return;
    const target = Nclean.formTarget(form);
    if (target.method !== 'POST') return;
    const path = Nclean.path(target.url);
    // A contact action uses a single browser redirect.
    // Fetch followed by a second navigation would consume the one-time status message.
    if (
      form.hasAttribute('data-contact-action') ||
      form.hasAttribute('data-native-post') ||
      ['/login', '/logout'].includes(path)
    ) {
      if (form.dataset.ready) {
        delete form.dataset.ready;
        return;
      }
      event.preventDefault();
      if (!form.dataset.saving) sendByBrowser(form, event.submitter, path);
      return;
    }
    event.preventDefault();
    if (!form.dataset.saving) sendByScript(form, event.submitter, target);
  });

  const answer = (status, message, error) =>
    new Response(JSON.stringify({ message, error }), { status, headers: { 'content-type': 'application/json' } });
  const REPLAY = /^\/(work\/\d+|notes\?entry=\d+|costs\/editor\?id=\d+|fuel\?purchase=\d+)$/;

  // A note above the current form, with a link that opens in a new card, so that nothing typed here is lost.
  function noticeWith(id, message, path, label) {
    const notice = document.createElement('aside');
    notice.id = id;
    notice.className = 'notice';
    notice.setAttribute('role', 'alert');
    const text = document.createElement('p');
    text.textContent = message;
    const link = document.createElement('a');
    link.href = Nclean.url(path);
    link.target = '_blank';
    link.rel = 'noopener';
    link.textContent = label;
    notice.append(text, link);
    return notice;
  }
  const openDialog = () => document.querySelector('dialog[open]');

  // Puts the current key into the request and into every form. Returns the answer to show when that is impossible.
  async function renewKey(body) {
    try {
      const session = await original(Nclean.url('/session'), {
        cache: 'no-store',
        headers: { Accept: 'application/json' },
      });
      if (!session.ok || session.redirected || !session.headers.get('content-type')?.includes('application/json')) {
        if (!document.querySelector('#session-recovery'))
          (openDialog() || document.body).prepend(
            noticeWith(
              'session-recovery',
              'Sesja wygasła. Szkic pozostaje w tej karcie. Po zalogowaniu ponów zapis.',
              '/login',
              'Zaloguj się w nowej karcie',
            ),
          );
        return answer(401, 'Zaloguj się w nowej karcie, a następnie ponów zapis. Szkic zachowano.', 'Sesja wygasła.');
      }
      const csrf = await session.json();
      if (typeof csrf.token !== 'string' || csrf.parameter !== '_csrf') throw Error('Sesja wymaga odnowienia.');
      document.querySelectorAll('input[name="_csrf"]').forEach(n => (n.value = csrf.token));
      body.set(csrf.parameter, csrf.token);
      document.querySelector('#session-recovery')?.remove();
      return null;
    } catch {
      return answer(503, 'Brak połączenia. Zachowano pola — ponów zapis.', 'Brak połączenia.');
    }
  }

  // The same form was already saved once: show where, before the owner corrects it.
  function showReplay(response) {
    const replay = response.headers.get('X-Nclean-Replay');
    const refused = response.status === 409 && replay && REPLAY.test(replay);
    if (refused || response.ok) document.querySelector('#replay-recovery')?.remove();
    if (refused)
      (openDialog() || document.querySelector('main') || document.body).prepend(
        noticeWith(
          'replay-recovery',
          'Wcześniejszy zapis już istnieje. Twoje zmienione pola pozostają w formularzu.',
          replay,
          'Otwórz zapisany wpis w nowej karcie',
        ),
      );
  }

  function writes(url, options) {
    return (
      url.origin === location.origin &&
      !['GET', 'HEAD', 'OPTIONS'].includes((options.method || 'GET').toUpperCase()) &&
      (options.body instanceof FormData || options.body instanceof URLSearchParams)
    );
  }

  window.fetch = async (input, options = {}) => {
    input = Nclean.url(input);
    const url = new URL(typeof input === 'string' ? input : input.url, location.href);
    if (!writes(url, options)) return original(input, options);
    let response;
    // On a remembered device several requests after a break open several sessions; the first key may belong to another one.
    for (const last of [false, true]) {
      const refused = await renewKey(options.body);
      if (refused) return refused;
      response = await original(input, options);
      if (last || response.headers.get('X-Nclean-Csrf') !== 'renew') break;
    }
    // A logout racing the preflight still requires a deliberate retry.
    if (response.status === 403 || (response.redirected && Nclean.path(response.url) === '/login'))
      return answer(
        403,
        'Sesja lub CSRF zmieniły się. Zaloguj się w nowej karcie i ponów zapis. Pola zachowano.',
        'Sprawdź sesję i ponów zapis.',
      );
    showReplay(response);
    return response;
  };
})();
