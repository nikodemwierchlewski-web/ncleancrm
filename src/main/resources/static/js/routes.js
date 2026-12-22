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
    return base && (pathname === base || pathname.startsWith(base + '/')) ? pathname.slice(base.length) || '/' : pathname;
  }
  function formTarget(form) {
    const origin=location.origin==='null'?'https://preview.invalid':location.origin;
    const current=/^https?:/.test(location.href||'')?location.href:origin+(location.pathname.startsWith('/')?location.pathname:'/');
    return {url:new URL(url(form.getAttribute('action')||current),current).href,
      method:(form.getAttribute('method')||'GET').toUpperCase(),id:form.getAttribute('id')||''};
  }
  const searchText = value => value.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replaceAll('ł','l');
  // A phone photo has several megabytes and the server takes up to 8. 2560 px is enough to read a receipt.
  async function lighterPhoto(file) {
    if (file.size < 1.5e6 || typeof createImageBitmap !== 'function') return file;
    try {
      const image = await createImageBitmap(file, {imageOrientation: 'from-image'});
      const scale = Math.min(1, 2560 / Math.max(image.width, image.height));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(image.width * scale);
      canvas.height = Math.round(image.height * scale);
      canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
      image.close();
      const small = await new Promise(done => canvas.toBlob(done, 'image/jpeg', .88));
      return small && small.size < file.size ? small : file;
    } catch (_) { return file; }
  }
  window.Nclean = Object.freeze({base, url, path, formTarget, searchText, lighterPhoto});
})();
