/* Number fields take numbers the way they are written in Poland and never change by themselves. */
(() => {
  'use strict';
  const isNumber = node => Boolean(node?.matches?.('input[type=number]'));
  // A browser with another interface language drops the comma: 49,90 became 4990. Every browser takes a dot.
  let inserting = false;
  // Pasted 1.240,50 means 1240.50: the last mark starts the decimals, the earlier ones only split thousands.
  const withDot = text => {
    const last = Math.max(text.lastIndexOf(','), text.lastIndexOf('.'));
    return text.slice(0, last).replace(/[.,]/g, '') + '.' + text.slice(last + 1);
  };
  const insert = (event, text) => {
    const field = event.target;
    if (inserting || !event.cancelable || !isNumber(field) || !text?.includes(',')) return;
    event.preventDefault();
    let accepted = false;
    const heard = answer => { accepted = answer.data === ','; };
    inserting = true;
    field.addEventListener('input', heard);
    if (text === ',') document.execCommand('insertText', false, ',');
    if (!accepted) document.execCommand('insertText', false, withDot(text));
    field.removeEventListener('input', heard);
    inserting = false;
  };
  document.addEventListener('beforeinput', event => insert(event, event.data));
  // Safari removes the comma before „beforeinput” and from pasted text. These two events still have it.
  document.addEventListener('textInput', event => insert(event, event.data));
  document.addEventListener('paste', event => insert(event, event.clipboardData?.getData('text/plain')));
  // The mouse wheel over a typed number changed it silently, for example 80.00 to 79.99. The page should only scroll.
  document.addEventListener('wheel', event => {
    if (isNumber(event.target) && event.target === document.activeElement) event.target.blur();
  }, {passive: true});
  // The same for the up and down keys where one step is a grosz.
  document.addEventListener('keydown', event => {
    if (['ArrowUp', 'ArrowDown'].includes(event.key) && isNumber(event.target) && Number(event.target.step) < 1) event.preventDefault();
  });
})();
