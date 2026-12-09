// Application state and navigation shared by all screens (the web counterpart of shop-context.ts).
import { api, get, token, ApiError } from './api.js';
import { t, has, money, setLanguage, language } from './i18n.js';
import { h, fill, icon, iconButton, toast, loading } from './ui.js';

export const shop = {
  user: null,          // { id, name, email, phone, role }
  summary: null,       // bonus balance, loyalty, unread counters
  meta: null,          // categories, cities, brands, rules, levels
  cartCount: 0,
  favorites: new Set(),
  compare: [],
  city: localStorage.getItem('techshop.city') || 'Алматы',
  screens: {},
  routes: [{ page: 'home' }],
};
export { t, money };
export const isAdmin = () => shop.user?.role === 'admin';

const NEED_LOGIN = new Set(['checkout', 'addresses', 'loyalty', 'notifications', 'orders', 'order', 'ticket', 'support', 'myReturns',
  'return', 'requestReturn', 'personalOffers']);
const NO_TABS = new Set(['signIn', 'checkout', 'addresses', 'editProduct']);
const ADMIN_ONLY = new Set(['dashboard', 'manageProducts', 'editProduct', 'warehouse', 'manageOrders', 'deliveryBoard', 'customers',
  'adminReviews', 'offers', 'bonusSystem', 'loyaltyLevels', 'returnsTitle', 'returnAdmin', 'compensations', 'financeTitle', 'auditLog', 'settings']);
const TABS = [['home', 'home-outline'], ['catalog', 'grid-outline'], ['cart', 'bag-outline'], ['orders', 'receipt-outline'], ['profile', 'person-outline']];

export const active = () => shop.routes[shop.routes.length - 1];
export function open(route) { shop.routes.push(route); render(); }
export function root(route) { shop.routes = [route]; render(); }
export function back() { shop.routes.length > 1 ? shop.routes.pop() : (shop.routes = [{ page: 'home' }]); render(); }
/** Replaces the current screen (for example after saving a form). */
export function replace(route) { shop.routes[shop.routes.length - 1] = route; render(); }

/** Shows a server error code as a translated message. */
export function showError(e) {
  const code = e instanceof ApiError ? e.code : e?.message || String(e);
  let text = has(code) ? t(code) : t('error');
  if (e instanceof ApiError && code === 'validation' && Object.keys(e.fields).length) {
    text += ' (' + Object.keys(e.fields).join(', ') + ')';
  }
  toast(text, true);
  if (e instanceof ApiError && e.status === 401 && shop.user) { shop.user = null; root({ page: 'signIn' }); }
}

/** Runs an API action, then refreshes counters and the screen. Returns the result or undefined. */
export async function run(action, { message, rerender = true } = {}) {
  try {
    const result = await action();
    if (message) toast(message);
    await refreshCounters();
    if (rerender) render();
    return result ?? true;
  } catch (e) {
    showError(e);
    return undefined;
  }
}

export async function refreshCounters() {
  const tasks = [get('/cart').then(c => (shop.cartCount = c.count)), get('/favorites').then(f => (shop.favorites = new Set(f))),
    get('/compare').then(c => (shop.compare = c))];
  if (token.get()) {
    tasks.push(get('/account/summary').then(s => { shop.summary = s; shop.user = s.user; }).catch(e => {
      if (e.status === 401) { shop.user = null; shop.summary = null; }
    }));
  }
  await Promise.allSettled(tasks);
  renderChrome();
}

export function setCity(city) {
  shop.city = city;
  localStorage.setItem('techshop.city', city);
}
export function cityName(city) {
  const names = shop.meta?.cities?.[city];
  return names ? names[['ru', 'kk', 'en'].indexOf(language())] : city;
}
export function categoryName(code) {
  const c = shop.meta?.categories?.find(x => x.code === code);
  return c ? [c.nameRu, c.nameKk, c.nameEn][['ru', 'kk', 'en'].indexOf(language())] : t(code);
}
export function changeLanguage(lang) {
  localStorage.setItem('techshop.lang', lang);
  setLanguage(lang);
  render();
}

// ---------------------------------------------------------------- rendering

function renderChrome() {
  const route = active();
  const header = document.getElementById('header');
    const first = shop.routes.length === 1;
  fill(header,
    !first && iconButton(t('back'), 'chevron-back', back),
    first && route.page === 'home'
      ? h('button', { class: 'brand', onclick: () => root({ page: 'home' }) }, h('img', { src: '/img/icon.png', alt: '' }), 'TechShop')
      : h('div', { class: 'header-label', id: 'header-label' }, route.title || t(route.page === 'adminPanel' ? 'adminTab' : route.page)),
    h('div', { class: 'header-actions' },
      shop.user && iconButton(t('notifications'), (shop.summary?.unreadNotifications ? 'notifications' : 'notifications-outline'),
        () => open({ page: 'notifications' })),
      route.page !== 'cart' && iconButton(t('cart'), 'bag-outline', () => root({ page: 'cart' }))),
  );
  const bar = document.getElementById('tabbar');
  bar.hidden = NO_TABS.has(route.page);
  bar.replaceChildren(...TABS.map(([key, name]) => {
    if (key === 'orders' && isAdmin()) [key, name] = ['adminPanel', 'settings-outline'];
    const selected = route.page === key && first;
    return h('button', { class: 'tab' + (selected ? ' active' : ''), role: 'tab', 'aria-selected': String(selected), onclick: () => root({ page: key }) },
      h('span', { class: 'tab-icon' }, icon(selected ? name.replace(/-outline$/, '') : name, 24), key === 'cart' && shop.cartCount > 0 && h('span', { class: 'badge' }, shop.cartCount)),
      h('span', { class: 'tab-text' }, t(key === 'adminPanel' ? 'adminTab' : key)));
  }));
}

/** Scroll edge: the navigation bar's hairline shows only while content sits beneath it. */
const screensEl = document.getElementById('screens');
screensEl?.addEventListener('scroll', () => document.getElementById('header')?.classList.toggle('scrolled', screensEl.scrollTop > 2), { passive: true });

/** iOS large-title behaviour: while the screen's own h1 is visible the small header title stays hidden, then fades in on scroll. */
let headingObserver;
function tuckHeader(content) {
  headingObserver?.disconnect();
  const label = document.getElementById('header-label');
  const heading = content.querySelector('h1');
  if (!label || !heading || heading.offsetTop > 320) return;
  label.textContent = heading.textContent;
  label.classList.add('tucked');
  headingObserver = new IntersectionObserver(([entry]) => label.classList.toggle('tucked', entry.isIntersecting),
    { root: document.getElementById('screens') });
  headingObserver.observe(heading);
}

let renderId = 0;
export async function render() {
  const id = ++renderId;
  const route = active();
  renderChrome();
  const container = document.getElementById('screens');
  const content = h('div', { class: 'content' + (route.wide ? ' wide' : '') }, loading());
  container.replaceChildren(content);
  container.scrollTop = 0;
  let page = route.page;
  if ((NEED_LOGIN.has(page) || ADMIN_ONLY.has(page) || page.startsWith('admin')) && !shop.user) page = 'signIn';
  const screen = shop.screens[page];
  try {
    if (!screen) throw new Error('unavailable');
    if (page.startsWith('admin') || route.admin || ADMIN_ONLY.has(page)) { if (!isAdmin()) throw new Error('adminOnly'); }
    const node = await screen(route, content);
    if (id !== renderId) return;
        content.replaceChildren(node);
    tuckHeader(content);
  } catch (e) {
    if (id !== renderId) return;
    const code = e instanceof ApiError ? e.code : e.message;
    content.replaceChildren(h('div', { class: 'empty' }, h('div', { class: 'empty-icon' }, icon('cloud-offline-outline', 32)),
      h('div', { class: 'section' }, has(code) ? t(code) : t('error')),
      h('button', { class: 'button light', onclick: render }, icon('refresh', 19), t('retry'))));
  }
}

export async function boot() {
  setLanguage(localStorage.getItem('techshop.lang') || 'ru');
  try {
    shop.meta = await get('/meta');
  } catch (e) {
    document.getElementById('screens').replaceChildren(h('div', { class: 'content' }, h('div', { class: 'empty' },
      h('div', { class: 'empty-icon' }, icon('cloud-offline-outline', 32)), h('div', { class: 'section' }, t('networkError')),
      h('button', { class: 'button', onclick: boot }, t('retry')))));
    return;
  }
  await refreshCounters();
  render();
}
