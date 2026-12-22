/*
 * Zgoda na cookies Google. Bez niej strona nie łączy się z Google Tag Managerem.
 * Decyzję pamięta tylko ta przeglądarka, przez 180 dni. Zmiana celu wymaga nowej nazwy klucza.
 */
(() => {
  'use strict';
  const KEY = 'nclean_zgoda_1';
  const DAYS = 180;
  const box = document.getElementById('zgoda');
  if (!box) return;
  let loaded = false;

  function saved() {
    try {
      const [choice, time] = (localStorage.getItem(KEY) || '').split(':');
      const age = Date.now() - Number(time);
      return ['tak', 'nie'].includes(choice) && age >= 0 && age < DAYS * 864e5 ? choice : null;
    } catch { return null; }
  }
  function save(choice) {
    try { localStorage.setItem(KEY, choice + ':' + Date.now()); } catch { /* zapytamy ponownie na następnej stronie */ }
  }

  function gtag() { window.dataLayer.push(arguments); }
  function loadGoogle() {
    if (loaded) return;
    loaded = true;
    window.dataLayer = window.dataLayer || [];
    const granted = { ad_storage: 'granted', ad_user_data: 'granted', ad_personalization: 'granted', analytics_storage: 'granted' };
    // Zgoda musi być w kolejce przed wcześniejszymi zdarzeniami, np. wysłanym formularzem.
    const waiting = window.dataLayer.splice(0);
    gtag('consent', 'default', granted);
    window.dataLayer.push({ 'gtm.start': Date.now(), event: 'gtm.js' }, ...waiting);
    const script = document.createElement('script');
    script.async = true;
    script.src = 'https://www.googletagmanager.com/gtm.js?id=' + encodeURIComponent(box.dataset.gtm);
    document.head.append(script);
  }

  // Cookies Google na nclean.pl. Cookies na adresach Google usuwa się w przeglądarce.
  function clearGoogle() {
    const parts = location.hostname.split('.');
    const domains = [''].concat(parts.map((_, i) => '; domain=.' + parts.slice(i).join('.')));
    for (const cookie of document.cookie.split('; ')) {
      const name = cookie.split('=')[0];
      if (!/^(_gcl|_ga|_gid|_gat|FPAU|FPGCL)/.test(name)) continue;
      for (const domain of domains) document.cookie = name + '=; Max-Age=0; path=/' + domain;
    }
  }

  const choice = saved();
  if (choice === 'tak') {
    // Najpierw treść strony. Wysłane zapytanie zgłaszamy bez czekania.
    const wait = window.dataLayer?.length ? 0 : 3000;
    const later = () => setTimeout(() => { if (saved() === 'tak') loadGoogle(); }, wait);
    if (document.readyState === 'complete') later(); else window.addEventListener('load', later);
  }
  box.hidden = choice !== null;

  let opener = null;
  box.addEventListener('click', event => {
    const button = event.target.closest('[data-zgoda]');
    if (!button) return;
    const answer = button.dataset.zgoda;
    save(answer);
    box.hidden = true;
    opener?.focus();
    opener = null;
    if (answer === 'tak') return loadGoogle();
    clearGoogle();
    // Działającego już znacznika nie da się wyłączyć bez wczytania strony od nowa.
    if (loaded) location.reload();
  });

  for (const button of document.querySelectorAll('[data-zgoda-ustawienia]')) {
    button.hidden = false;
    button.addEventListener('click', () => {
      opener = button;
      box.hidden = false;
      box.querySelector('button').focus();
    });
  }
})();
