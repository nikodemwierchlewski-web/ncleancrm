(() => {
  const queue = [];
  let busy = false,
    unrefreshed = null;
  const one = selector => document.querySelector(selector);
  const photoForm = () => one('#service-photo-form');
  const status = () => one('#service-photo-form .photo-status');
  const stageLabel = stage => (stage === 'AFTER' ? 'po' : 'przed');
  const retry = shown => {
    const box = one('#service-photo-form .photo-retry');
    if (box) box.hidden = !shown;
  };
  function clock() {
    const node = one('[data-visit-clock]');
    if (!node) return;
    const since = Date.now();
    const tick = () => {
      if (!node.isConnected) return;
      const seconds = Number(node.dataset.seconds) + Math.max(0, Math.floor((Date.now() - since) / 1000));
      node.textContent = [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
        .map(n => String(n).padStart(2, '0'))
        .join(':');
      setTimeout(tick, 1000);
    };
    tick();
  }
  clock();
  if (location.search.includes('camera=') && one('#photos')?.open && !location.hash) {
    one('#photos').scrollIntoView({ block: 'start' });
  }
  // The camera gives names without a time. A photo taken here gets the moment it was taken, gallery names stay.
  const NAMED = /^(?:IMG_|PXL_)?\d{8}[_-]\d{6}|^\d{4}-\d{2}-\d{2}[_ ]\d{2}/i;
  function nameOf(file, camera) {
    if (!camera || NAMED.test(file.name)) return file.name;
    const taken = new Date(file.lastModified || Date.now()),
      two = number => String(number).padStart(2, '0');
    return (
      'IMG_' +
      taken.getFullYear() +
      two(taken.getMonth() + 1) +
      two(taken.getDate()) +
      '_' +
      two(taken.getHours()) +
      two(taken.getMinutes()) +
      two(taken.getSeconds()) +
      '.jpg'
    );
  }
  document.addEventListener('change', event => {
    const input = event.target;
    if (!input.matches('[data-service-files]') || !input.files.length) return;
    for (const file of input.files) {
      queue.push({
        file,
        name: nameOf(file, input.hasAttribute('capture')),
        stage: input.dataset.serviceFiles,
        token: crypto.randomUUID(),
      });
    }
    input.value = '';
    if (!busy) send();
  });
  function pending() {
    if (!busy && !queue.length) return false;
    one('#photos').open = true;
    status().textContent = busy ? 'Poczekaj na zapis zdjęć.' : 'Zdjęcia nie są zapisane. Wyślij je ponownie lub pomiń.';
    status().scrollIntoView({ block: 'center' });
    return true;
  }
  document.addEventListener('click', event => {
    if (event.target.closest('[data-clear-photos]') && !busy) {
      queue.length = 0;
      retry(false);
      status().textContent = 'Pominięto niezapisane zdjęcia.';
      if (unrefreshed !== null) run(status(), null, () => refresh(unrefreshed));
      return;
    }
    if (!event.target.closest('[data-open-finish]') || pending()) return;
    const done = one('#complete-form [name=outcome][value=DONE]');
    if (!done) return;
    done.checked = true;
    done.dispatchEvent(new Event('change', { bubbles: true }));
    one('#complete-form').scrollIntoView({ block: 'start' });
    one('#complete-form [name=final_total]').focus({ preventScroll: true });
  });
  // Stop navigation while files await explicit confirmation or are still uploading.
  document.addEventListener(
    'submit',
    event => {
      if (event.target.id !== 'service-photo-form' && pending()) {
        event.preventDefault();
        event.stopImmediatePropagation();
      }
    },
    true,
  );
  window.addEventListener('beforeunload', event => {
    if (queue.length || busy) {
      event.preventDefault();
      event.returnValue = '';
    }
  });
  document.addEventListener('nclean:refresh', event => {
    if (queue.length || busy) event.preventDefault();
  });
  // The finishing form keeps everything the owner typed; only values from the server are renewed.
  function updateFinish(complete, next) {
    if (!complete || !next) return;
    complete.elements.version.value = next.elements.version.value;
    const minutes = complete.elements.minutes;
    if (minutes.value === (complete.dataset.serverMinutes || '')) {
      minutes.value = next.elements.minutes.value;
      complete.dataset.serverMinutes = minutes.value;
    }
    complete.dataset.timeSource = next.dataset.timeSource;
    for (const selector of ['#work-time-source', '[data-photo-summary]']) {
      const current = complete.querySelector(selector),
        updated = next.querySelector(selector);
      if (current && updated) current.textContent = updated.textContent;
    }
    const reasons = complete.querySelector('.photo-exceptions');
    if (reasons && ![...reasons.querySelectorAll('input')].some(n => n.value !== n.defaultValue)) {
      reasons.open = next.querySelector('.photo-exceptions').open;
    }
  }
  function updateVersions(version) {
    for (const form of document.forms) {
      const path = Nclean.path(Nclean.formTarget(form).url);
      if (path.startsWith('/orders/') || path.endsWith('/timer') || path.endsWith('/address')) {
        const field = form.querySelector('[name=version]');
        if (field) field.value = String(version);
      }
    }
  }
  function updateTimer(fresh) {
    const timer = one('.timer-disclosure');
    if (!timer || !fresh) return;
    fresh.open = timer.open;
    timer.replaceWith(fresh);
    clock();
  }
  async function refresh(version, lastStage) {
    const response = await fetch(location.pathname + location.search).catch(() => null);
    if (!response?.ok) throw Error('Zapisano. Zachowaj wpisane dane i odśwież widok.');
    const parsed = new DOMParser().parseFromString(await response.text(), 'text/html');
    const fresh = parsed.querySelector('#service-photo-form');
    if (Number(fresh?.elements.version.value) !== version)
      throw Error('Zapisano, ale zlecenie zmieniło się w innym oknie. Zachowaj dane i odśwież.');
    updateFinish(one('#complete-form'), parsed.querySelector('#complete-form'));
    updateVersions(version);
    updateTimer(parsed.querySelector('.timer-disclosure'));
    // The camera buttons stay. A photo taken right now would be lost together with a replaced button.
    for (const selector of ['[data-photo-counts]', '[data-photo-times]', '.photo-grid']) {
      one('#photos ' + selector).replaceWith(parsed.querySelector('#photos ' + selector));
    }
    const buttons = [...document.querySelectorAll('#photos .photo-stage label')];
    parsed.querySelectorAll('#photos .photo-stage label').forEach((label, index) => {
      if (buttons[index]) buttons[index].className = label.className;
    });
    photoForm().elements.version.value = String(version);
    const counter = one('[data-visit-photo-total]');
    if (counter) counter.textContent = parsed.querySelector('[data-visit-photo-total]').textContent;
    unrefreshed = null;
    status().textContent = lastStage
      ? 'Zapisano zdjęcie ' + stageLabel(lastStage) + ' ✓'
      : 'Zapisano. Pozostałe wpisane pola zachowane.';
  }
  // One operation at a time. Photos taken meanwhile join the upload that is already running.
  async function run(message, button, task) {
    let done = false;
    busy = true;
    retry(false);
    if (button) button.disabled = true;
    try {
      await task();
      done = true;
    } catch (error) {
      // A dropped connection has only an English browser message.
      message.textContent =
        (error instanceof TypeError ? 'Brak połączenia.' : error.message) +
        (queue.length ? ' Niezapisane zdjęcia: ' + queue.length + '.' : '');
      retry(queue.length > 0);
    } finally {
      busy = false;
      if (button) button.disabled = false;
    }
    if (done && queue.length) send();
  }
  const send = () =>
    run(status(), null, async () => {
      const form = photoForm(),
        message = status();
      let lastStage;
      while (queue.length) {
        const entry = queue[0],
          body = new FormData();
        message.textContent =
          'Wysyłam zdjęcie ' +
          stageLabel(entry.stage) +
          (queue.length > 1 ? ' · czeka ' + (queue.length - 1) : '') +
          '…';
        entry.sent = entry.sent || (await Nclean.lighterPhoto(entry.file));
        body.set('image', entry.sent, entry.name);
        body.set('stage', entry.stage);
        body.set('token', entry.token);
        body.set('version', form.elements.version.value);
        body.set('_csrf', form.querySelector('[name=_csrf]').value);
        const response = await fetch(form.getAttribute('action'), { method: 'POST', body });
        if (!response.headers.get('content-type')?.includes('application/json'))
          throw Error('Sprawdź połączenie lub sesję.');
        const data = await response.json();
        if (!response.ok) throw Error(data.error || 'Nie udało się dodać zdjęcia.');
        unrefreshed = data.version;
        form.elements.version.value = String(data.version);
        lastStage = entry.stage;
        queue.shift();
        if (!queue.length) {
          window.NcleanDrafts?.saved(form);
          await refresh(data.version, lastStage);
        }
      }
    });
  document.addEventListener('submit', event => {
    const form = event.target,
      action = form.getAttribute('action') || '';
    const deleting = /\/photos\/.*\/delete$/.test(action);
    if (!deleting && !['service-photo-form', 'photo-time-form'].includes(form.id)) return;
    event.preventDefault();
    if (busy) return;
    if (form.id === 'service-photo-form') {
      if (queue.length) send();
      return;
    }
    const message = form.querySelector('.photo-status') || status(),
      button = event.submitter || form.querySelector('button');
    if (deleting && !button.dataset.sure) {
      // A photo cannot be brought back, and "Usuń" sits right under the thumb.
      button.dataset.sure = 'true';
      button.textContent = 'Usunąć na stałe?';
      setTimeout(() => {
        delete button.dataset.sure;
        button.textContent = 'Usuń';
      }, 5000);
      return;
    }
    run(message, button, async () => {
      const response = await fetch(action, { method: 'POST', body: new URLSearchParams(new FormData(form)) });
      let version = Number(photoForm().elements.version.value) + 1;
      if (deleting) {
        if (!response.ok) throw Error('Nie udało się usunąć zdjęcia.');
      } else {
        const data = await response.json();
        if (!response.ok) throw Error(data.error || 'Błąd zapisu godzin.');
        version = data.version;
      }
      await refresh(version);
    });
  });
})();
