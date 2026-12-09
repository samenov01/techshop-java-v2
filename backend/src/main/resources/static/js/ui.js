// Small DOM toolkit mirroring the React Native components of the mobile app (ui.tsx).
import { glyphs } from './glyphs.js';
import { t } from './i18n.js';

/** h('div', {class: 'row', onclick}, child, ...) creates an element. Strings become text nodes. */
export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const [key, value] of Object.entries(attrs)) {
      if (value === undefined || value === null || value === false) continue;
      if (key.startsWith('on') && typeof value === 'function') el.addEventListener(key.slice(2), value);
      else if (key === 'style' && typeof value === 'object') Object.assign(el.style, value);
      else if (key === 'value') el.value = value;
      else if (key === 'checked') el.checked = !!value;
      else el.setAttribute(key, value === true ? '' : value);
    }
  }
  append(el, children);
  return el;
}
function append(el, children) {
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false || child === '') continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
}
export const frag = (...children) => { const f = document.createDocumentFragment(); append(f, children); return f; };

export function icon(name, size = 22, color) {
  const code = glyphs[name] ?? glyphs['help-circle-outline'];
  return h('i', { class: 'icon', 'aria-hidden': 'true', style: { fontSize: size + 'px', color } }, String.fromCodePoint(code));
}

export function button(label, onclick, { icon: name, variant = 'solid', disabled = false, type = 'button' } = {}) {
  return h('button', { type, class: 'button' + (variant === 'solid' ? '' : ' ' + variant), onclick, disabled },
    name && icon(name, 19), label);
}
export function iconButton(label, name, onclick, { filled = false, disabled = false } = {}) {
  return h('button', { type: 'button', class: 'icon-button' + (filled ? ' filled' : ''), 'aria-label': label, title: label, onclick, disabled }, icon(name, 20));
}
export function chip(label, active, onclick) {
  return h('button', { type: 'button', class: 'chip' + (active ? ' active' : ''), 'aria-pressed': String(!!active), onclick }, label);
}
export const panel = (...children) => h('div', { class: 'panel' }, ...children);
export const section = text => h('h2', { class: 'section' }, text);
export const title = text => h('h1', { class: 'title' }, text);
export const muted = text => h('div', { class: 'muted' }, text);
export const strong = text => h('div', { class: 'strong' }, text);

export function productImage(image, size, name) {
  return h('div', { class: 'img-frame', style: { width: size + 'px', height: size + 'px' } },
    image ? h('img', { src: image, alt: name || '', loading: 'lazy' }) : icon('cube-outline', size * 0.42));
}

/** Labeled input. Returns the wrapper; the control is wrapper.input. */
export function field(label, { value = '', type = 'text', multiline = false, placeholder, inputmode, maxlength, autocomplete, oninput } = {}) {
  const input = multiline
    ? h('textarea', { class: 'field', placeholder, maxlength, oninput })
    : h('input', { class: 'field', type, placeholder, inputmode, maxlength, autocomplete, oninput });
  input.value = value ?? '';
  const wrap = h('label', { class: 'field-wrap' }, h('span', { class: 'field-label' }, label), input);
  wrap.input = input;
  return wrap;
}
export function select(label, options, value, onchange) {
  const control = h('select', { class: 'field', onchange: e => onchange && onchange(e.target.value) },
    options.map(([v, text]) => h('option', { value: v, selected: String(v) === String(value) || undefined }, text)));
  const wrap = h('label', { class: 'field-wrap' }, label && h('span', { class: 'field-label' }, label), control);
  wrap.input = control;
  return wrap;
}
export function checkbox(label, checked, onchange) {
  const input = h('input', { type: 'checkbox', checked, onchange: e => onchange && onchange(e.target.checked) });
  const wrap = h('label', { class: 'check' }, input, label);
  wrap.input = input;
  return wrap;
}

/** Search box with a magnifier, the same on the storefront and in the admin lists. */
export function searchBox(placeholder, { value = '', oninput, onenter, grow = false } = {}) {
  const input = h('input', { type: 'search', placeholder, 'aria-label': placeholder, value, enterkeyhint: 'search', oninput });
  if (onenter) input.addEventListener('keydown', e => e.key === 'Enter' && onenter(input.value));
  const box = h('div', { class: 'search' + (grow ? ' grow' : '') }, icon('search-outline', 20, 'var(--muted)'), input);
  box.input = input;
  return box;
}

export function empty(name, text, ...children) {
  return h('div', { class: 'empty' }, h('div', { class: 'empty-icon' }, icon(name, 32)), h('h2', { class: 'section' }, text), ...children);
}
export const loading = () => h('div', { class: 'loading' }, h('div', { class: 'spinner' }), muted(t('loading')));
export const stars = rating => h('span', { class: 'stars', 'aria-label': rating + '/5' }, '★'.repeat(Math.round(rating)) + '☆'.repeat(5 - Math.round(rating)));
export const status = (text, warn = false) => h('span', { class: 'status' + (warn ? ' warn' : '') }, text);
export const sale = text => h('span', { class: 'sale' }, text);

let toastTimer;
export function toast(message, error = false) {
  const el = document.getElementById('toast');
  el.textContent = message;
  el.className = 'toast show' + (error ? ' error' : '');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (el.className = 'toast'), 3200);
}

/** Bottom sheet. content may be a node or a function receiving close(). */
export function sheet(content) {
  const modal = document.getElementById('modal');
  const close = () => { modal.hidden = true; modal.replaceChildren(); };
  const body = h('div', { class: 'sheet', role: 'dialog', 'aria-modal': 'true' });
  append(body, [typeof content === 'function' ? content(close) : content]);
  modal.replaceChildren(body);
  modal.hidden = false;
  modal.onclick = e => { if (e.target === modal) close(); };
  return close;
}
export function confirmSheet(titleText, text, confirmLabel, onConfirm, variant = 'danger') {
  sheet(close => frag(
    h('div', { class: 'section' }, titleText),
    text && h('div', { class: 'body' }, text),
    button(confirmLabel, () => { close(); onConfirm(); }, { variant }),
    button(t('back'), close, { variant: 'light' }),
  ));
}

/** Replaces an element's children, skipping false/null/empty like h() does. */
export function fill(el, ...children) {
  el.replaceChildren(frag(...children));
  return el;
}
