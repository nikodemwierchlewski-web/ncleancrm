/* One context-path contract for native navigation and the session-aware HTTP client. */
(() => {
  'use strict';
  const base = (document.querySelector('meta[name="crm-base"]')?.content || '/').replace(/\/$/, '');
  function url(value) {
    if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//')) return value;
    if (!base || value === base || value.startsWith(base + '/') || value.startsWith(base + '?')) return value;
    return base + value;
  }
  function path(value = location.pathname) {
    const pathname = new URL(value, location.origin === 'null' ? 'https://preview.invalid' : location.origin).pathname;
    return base && (pathname === base || pathname.startsWith(base + '/'))
      ? pathname.slice(base.length) || '/'
      : pathname;
  }
  function formTarget(form) {
    const origin = location.origin === 'null' ? 'https://preview.invalid' : location.origin;
    const current = /^https?:/.test(location.href || '')
      ? location.href
      : origin + (location.pathname.startsWith('/') ? location.pathname : '/');
    return {
      url: new URL(url(form.getAttribute('action') || current), current).href,
      method: (form.getAttribute('method') || 'GET').toUpperCase(),
      id: form.getAttribute('id') || '',
    };
  }
  const searchText = value =>
    value
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replaceAll('ł', 'l');
  // The same rules as PhoneNumber on the server.
  const phone = value =>
    value
      .replace(/[\p{Z}\p{C}\p{Pd}()./]/gu, '')
      .replace(/^00/, '+')
      .replace(/^(?:0|48)?([1-9]\d{8})$/, '+48$1');
  // price × quantity as the server counts it: exact digits, then half up. In plain numbers 1.005 × 100 is 100.49999…
  function multiply(price, quantity, places = 2) {
    const digits = value => {
      const text = String(value).trim().replace(',', '.');
      const [whole, part = ''] = (/^\d*\.?\d*$/.test(text) ? text : (Number(text) || 0).toFixed(16)).split('.');
      return [BigInt(whole + part || 0), part.length];
    };
    const [a, scaleA] = digits(price),
      [b, scaleB] = digits(quantity);
    const unit = 10n ** BigInt(scaleA + scaleB);
    return Number((a * b * 10n ** BigInt(places) * 2n + unit) / (unit * 2n)) / 10 ** places;
  }
  // A phone photo has several megabytes and would travel long from a car. 2560 px is enough to read a receipt.
  async function lighterPhoto(file) {
    if (file.size < 1.5e6 || typeof createImageBitmap !== 'function') return file;
    try {
      const image = await createImageBitmap(file, { imageOrientation: 'from-image' });
      const scale = Math.min(1, 2560 / Math.max(image.width, image.height));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(image.width * scale);
      canvas.height = Math.round(image.height * scale);
      canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
      image.close();
      const small = await new Promise(done => canvas.toBlob(done, 'image/jpeg', 0.88));
      return small && small.size < file.size ? small : file;
    } catch (_) {
      return file;
    }
  }
  window.Nclean = Object.freeze({ base, url, path, formTarget, searchText, phone, multiply, lighterPhoto });
})();
