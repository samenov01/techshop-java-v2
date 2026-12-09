// Administrator screens (screens/Admin.tsx, Operations.tsx, ShopManagement.tsx, OfferManagement.tsx).
// Statistics are drawn with Chart.js.
import { get, post, put, del } from '../api.js';
import { t, has, money, dateLabel, parseMoney, tenge, localName, language, pct } from '../i18n.js';
import { h, fill, frag, icon, button, chip, panel, section, title, muted, strong, productImage, field, empty, status, checkbox,
  confirmSheet, toast, searchBox } from '../ui.js';
import { shop, open, root, back, replace, run, render, categoryName, cityName } from '../shop.js';
import { specDefs } from '../specs.js';
import { value, orderRow } from './orders.js';
import { ticketRow, returnRow, TICKET_STATUSES, RETURN_STATUSES } from './account.js';

export const ADMIN_PAGES = ['dashboard', 'manageProducts', 'warehouse', 'manageOrders', 'deliveryBoard', 'customers', 'adminReviews',
  'support', 'offers', 'bonusSystem', 'loyaltyLevels', 'returnsTitle', 'compensations', 'financeTitle', 'notifications', 'auditLog', 'settings'];
const TILE_ICONS = ['stats-chart-outline', 'cube-outline', 'file-tray-stacked-outline', 'receipt-outline', 'car-outline', 'people-outline',
  'star-outline', 'chatbubbles-outline', 'pricetags-outline', 'wallet-outline', 'trophy-outline', 'return-down-back-outline',
  'gift-outline', 'cash-outline', 'notifications-outline', 'document-text-outline', 'settings-outline'];

const tr = (key, fallback) => (has(key) ? t(key) : fallback ?? key);
const choices = (values, current, onPick, labelOf = v => tr(v)) =>
  h('div', { class: 'wrap' }, values.map(v => chip(labelOf(v), v === current, () => onPick(v))));
/** Filter row at the top of a list: one scrollable line of chips instead of three wrapped rows. */
const filters = (values, current, onPick, labelOf = v => tr(v)) =>
  h('div', { class: 'rail chips', role: 'group' }, values.map(v => chip(labelOf(v), v === current, () => onPick(v))));
/** "Сумма, ₸" → "Сумма": unit suffixes belong on input labels, not on names shown in lists. */
const plain = text => String(text).replace(/,\s*[₸%]$|\s*\([₸%]\)$/, '');
const levelName = code => { const l = shop.meta.levels?.find(x => x.code === code); return l ? localName(l) : code ?? '—'; };
const whole = s => (/^\d+$/.test(String(s).trim()) ? Number(s) : NaN);
const decimal = s => (String(s).trim() === '' ? 0 : parseMoney(s));

// ---------------------------------------------------------------- charts

let pendingCharts = [];
const css = name => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

/** Chart.js canvas; the chart is created once the screen is attached to the page. */
function chart(type, labels, datasets, { money: isMoney = false, horizontal = false, height = 240 } = {}) {
  const canvas = h('canvas', { role: 'img', 'aria-label': datasets.map(d => d.label).join(', ') });
  const box = h('div', { class: 'chart-box', style: { height: height + 'px' } }, canvas);
  pendingCharts.push(() => {
    if (!window.Chart || !canvas.isConnected) return;
    // Brand palette without the pale lime, which is invisible as a line on white.
    const palette = [css('--leaf'), css('--gold'), css('--navy'), css('--sale'), '#8aa29e', '#523b35', '#5f7d6b'];
        const round = type === 'doughnut';
    // axis text and grid follow the light or dark appearance
    window.Chart.defaults.color = css('--muted');
    window.Chart.defaults.borderColor = css('--line');
    window.Chart.defaults.font.family = '-apple-system, BlinkMacSystemFont, "SF Pro Text", sans-serif';
    new window.Chart(canvas, {
      type,
      data: { labels, datasets: datasets.map((d, i) => ({
        borderWidth: round ? 0 : 2, tension: 0.3, borderRadius: type === 'bar' ? 6 : 0, pointRadius: 0, pointHoverRadius: 5, pointHitRadius: 12,
        backgroundColor: round ? palette : d.color || palette[i % palette.length],
        borderColor: d.color || palette[i % palette.length], ...d,
      })) },
      options: {
        responsive: true, maintainAspectRatio: false, animation: false, indexAxis: horizontal ? 'y' : 'x',
        plugins: {
          legend: { display: round || datasets.length > 1, position: 'bottom', labels: { usePointStyle: true, pointStyle: 'circle', boxWidth: 8, boxHeight: 8, padding: 16 } },
          tooltip: { callbacks: { label: c => (c.dataset.label ? c.dataset.label + ': ' : '') + (isMoney ? money(c.raw) : c.raw) } },
        },
        scales: round ? {} : {
          [horizontal ? 'x' : 'y']: { beginAtZero: true, ticks: { precision: 0, callback: v => (isMoney ? money(v).replace(/,\d+/, '') : v) } },
          [horizontal ? 'y' : 'x']: { grid: { display: false }, ticks: { maxRotation: 0, autoSkip: true, autoSkipPadding: 16, maxTicksLimit: 5 } },
        },
      },
    });
  });
  return box;
}
function flushCharts() {
  const list = pendingCharts;
  pendingCharts = [];
  setTimeout(() => list.forEach(f => f()), 0);
}

/** 2026-11-10 → 10 нояб.; 2026-11 → нояб. 2026 (series keys from the dashboard). */
function shortKey(key) {
  const [y, m, d] = key.split('-').map(Number);
  const date = new Date(y, (m || 1) - 1, d || 1);
  const locale = { ru: 'ru-RU', kk: 'kk-KZ', en: 'en-US' }[language()];
  return d ? date.toLocaleDateString(locale, { day: 'numeric', month: 'short' }) : date.toLocaleDateString(locale, { month: 'short', year: 'numeric' });
}
const auditAction = code => { const [base, sub] = code.split(':'); return tr('audit_' + base, base) + (sub ? ' · ' + tr(sub, sub) : ''); };
const auditValue = v => (v == null ? '—' : has(v) ? t(v) : v);

// ---------------------------------------------------------------- panel

export async function adminPanel() {
  const d = await get('/admin/dashboard', { period: 'today' });
  const counters = { manageOrders: d.statuses?.new, support: d.freshTickets, adminReviews: d.unanswered, warehouse: d.lowStock.length + d.outOfStock.length, returnsTitle: d.returns };
  return frag(
        title(t('adminPanel')),
    section(tr('period_today', t('today'))),
    h('div', { class: 'cols' },
      h('div', { class: 'stat' }, muted(t('revenueTitle')), h('b', null, money(d.money.revenue))),
      h('div', { class: 'stat' }, muted(t('ordersCount')), h('b', null, d.orders)),
      h('div', { class: 'stat' }, muted(t('newTickets')), h('b', null, d.freshTickets)),
      h('div', { class: 'stat' }, muted(t('outOfStock')), h('b', null, d.outOfStock.length))),
    h('div', { class: 'grid' }, ADMIN_PAGES.map((page, i) => h('button', { class: 'admin-tile pressable', onclick: () => open({ page }) },
      icon(TILE_ICONS[i], 26, 'var(--leaf)'), h('span', { class: 'strong' }, t(page)),
      counters[page] > 0 && h('span', { class: 'badge static' }, counters[page])))),
    button(t('storefront'), () => root({ page: 'home' }), { variant: 'light', icon: 'storefront-outline' }),
  );
}

// ---------------------------------------------------------------- dashboard & finance

const PERIODS = ['today', 'week', 'month30', 'thisMonth', 'all', 'custom'];

function periodPicker(route) {
  const p = (route.period ||= { kind: 'month30', from: '', to: '' });
  const from = field(t('dateFromShort'), { type: 'date', value: p.from });
  const to = field(t('dateToShort'), { type: 'date', value: p.to });
  return frag(
    filters(PERIODS, p.kind, k => { p.kind = k; render(); }, k => tr('period_' + k, k)),
    p.kind === 'custom' && panel(h('div', { class: 'fields' }, from, to),
      button(t('apply'), () => { p.from = from.input.value; p.to = to.input.value; render(); })));
}
function periodQuery(route) {
  const p = route.period || { kind: 'month30' };
  return p.kind === 'custom' ? { period: 'custom', from: p.from, to: p.to } : { period: p.kind };
}

export async function dashboard(route) {
  const picker = periodPicker(route);
  const d = await get('/admin/dashboard', periodQuery(route));
  const m = d.money;
  const series = d.series;
  const node = frag(
    title(t('dashboard')),
    picker,
    !d.orders && muted(t('noOrdersYet')),
    h('div', { class: 'cols' }, [['revenueTitle', money(m.revenue)], ['grossProfit', money(m.grossProfit)], ['averageCheck', money(m.averageCheck)],
      ['ordersCount', d.orders], ['customersCount', d.customers], ['newCustomersCount', d.newCustomers], ['unitsSoldShort', m.units],
      ['averageRating', d.rating == null ? '—' : pct(d.rating)]].map(([k, v]) => h('div', { class: 'stat' }, muted(t(k)), h('b', null, v)))),
    panel(section(t('revenueTrend')),
      chart('line', series.map(s => shortKey(s.key)), [
        { label: t('revenueTitle'), data: series.map(s => s.revenue), fill: false },
        { label: t('grossProfit'), data: series.map(s => s.gross), fill: false },
      ], { money: true })),
    panel(section(t('salesTrend')), chart('bar', series.map(s => shortKey(s.key)), [{ label: t('ordersCount'), data: series.map(s => s.orders) }])),
    h('div', { class: 'chart-cols' },
      panel(section(t('orderStatuses')), Object.keys(d.statuses).length
        ? chart('doughnut', Object.keys(d.statuses).map(k => tr(k + 'Orders', tr(k))), [{ label: t('orderStatuses'), data: Object.values(d.statuses) }])
        : muted(t('noOrdersYet'))),
      panel(section(t('salesByCategory')), d.categories.length
        ? chart('doughnut', d.categories.map(c => categoryName(c.key)), [{ label: t('revenueTitle'), data: d.categories.map(c => c.revenue) }], { money: true })
        : muted(t('noOrdersYet')))),
    panel(section(t('topProducts')), d.top.length
      ? chart('bar', d.top.map(p => p.name.length > 20 ? p.name.slice(0, 19) + '…' : p.name), [{ label: t('unitsSoldShort'), data: d.top.map(p => p.units) }],
        { horizontal: true, height: 60 + d.top.length * 32 })
      : muted(t('noOrdersYet'))),
    h('div', { class: 'chart-cols' },
      panel(section(t('ratingDistribution')), chart('bar', d.ratingSpread.map((_, i) => '★ ' + (i + 1)), [{ label: t('adminReviews'), data: d.ratingSpread }])),
      panel(section(t('loyaltyTiers')), chart('doughnut', d.tiers.map(r => localName(r)), [{ label: t('customersCount'), data: d.tiers.map(r => r.count) }]))),
    panel([['negativeReviews', d.negative, 'adminReviews'], ['unansweredReviews', d.unanswered, 'adminReviews'], ['newTickets', d.freshTickets, 'support'],
      ['openTickets', d.openTickets, 'support'], ['returnsCount', d.returns, 'returnsTitle'], ['promoUses', d.promoUses, 'offers'],
      ['lowStock', d.lowStock.length, 'warehouse'], ['outOfStock', d.outOfStock.length, 'warehouse']].map(([k, v, page]) =>
      h('button', { class: 'list-row', onclick: () => open({ page }) }, h('span', { class: 'grow body' }, t(k)), h('b', null, v), icon('chevron-forward', 16, 'var(--muted)')))),
  );
  flushCharts();
  return node;
}

export async function financeTitle(route) {
  const picker = periodPicker(route);
  const [m, d] = await Promise.all([get('/admin/finance', periodQuery(route)), get('/admin/dashboard', periodQuery(route))]);
  const node = frag(
    title(t('financeTitle')),
    picker,
    panel(
      muted(t('notNetProfit')),
      muted(t('coverageNote').replace('{pct}', Math.round(100 * m.coverage))),
      [['revenueTitle', m.revenue], ['moneyReceived', m.moneyReceived], ['cogs', m.cogs], ['grossProfit', m.grossProfit],
        ['discountsGiven', m.couponDiscounts + m.autoDiscounts], ['bonusAccrued', m.bonusAccrued], ['bonusRedeemed', m.bonusRedeemed],
        ['refundsTitle', m.refundMoney], ['bonusCompensation', m.compensationBonus], ['bonusReserve', m.reserve], ['stockValue', m.stockValue],
        ['resultAfterReserve', m.resultAfterReserve]].map(([k, v]) => value(t(k), money(v))),
      value(t('margin'), m.margin == null ? '—' : pct(m.margin * 100) + '%', true)),
    panel(section(t('profitTrend')), chart('line', d.series.map(s => shortKey(s.key)), [
      { label: t('revenueTitle'), data: d.series.map(s => s.revenue) },
      { label: t('grossProfit'), data: d.series.map(s => s.gross) }], { money: true })),
    panel(section(t('productProfit')),
      !m.products.length && muted(t('noOrdersYet')),
            m.products.map(p => h('div', { class: 'list-row' },
        h('div', { class: 'grow stack tight' }, strong(p.name),
          muted(t('unitsSoldShort') + ': ' + p.units + ' · ' + t('revenueTitle') + ' ' + money(p.revenue))),
        h('div', { class: 'stack tight', style: { textAlign: 'right' } }, muted(t('grossProfit')),
          h('b', null, p.gross == null ? t('unknownCost') : money(p.gross)))))),
  );
  flushCharts();
  return node;
}

// ---------------------------------------------------------------- products

export async function manageProducts(route) {
  const all = await get('/admin/products');
  const q = (route.q ?? '').toLowerCase();
  const list = all.filter(p => !q || (p.name + ' ' + (p.sku || '')).toLowerCase().includes(q));
  const search = searchBox(t('searchProducts'), { value: route.q });
  search.input.addEventListener('change', e => { route.q = e.target.value; render(); });
  return frag(
    title(t('manageProducts')),
    button(t('addProduct'), () => open({ page: 'editProduct' }), { icon: 'add' }),
    search,
    list.map(p => h('button', { class: 'panel pressable', style: { textAlign: 'left', width: '100%' }, onclick: () => open({ page: 'editProduct', id: p.id }) },
      h('div', { class: 'row' }, productImage(p.image, 54, p.name),
        h('div', { class: 'grow' }, strong(p.name), muted(money(p.salePrice) + ' · ' + p.stock + ' ' + t('units') + ' · ' + categoryName(p.category)),
          !p.active && status(t('hidden'), true)),
        icon('chevron-forward', 18, 'var(--muted)')))),
  );
}

const META_KEYS = ['sku', 'model', 'subcategory', 'costPrice', 'warrantyMonths', 'minStock'];

export async function editProduct(route) {
  const all = route.id ? await get('/admin/products') : [];
  const p = all.find(x => x.id === route.id);
  let category = p?.category || shop.meta.categories[0].code;
  const name = field(t('productName'), { value: p?.name, maxlength: 120 });
  const image = field(t('image') !== 'image' ? t('image') : 'URL', { value: p?.image, placeholder: '/img/products/…' });
  const descriptions = [['description', p?.description], ['descriptionKk', p?.descriptionKk], ['descriptionEn', p?.descriptionEn]]
    .map(([k, v]) => field(tr(k, t('description') + ' ' + k.slice(-2)), { value: v, multiline: true, maxlength: 2000 }));
  const price = field(t('price'), { value: p ? tenge(p.price) : '', inputmode: 'decimal' });
  const discount = field(t('discount'), { value: String(p?.ownDiscount ?? 0), inputmode: 'numeric' });
  const stock = field(t('initialStock'), { value: '0', inputmode: 'numeric' });
  const meta = {
    sku: field(t('sku'), { value: p?.sku }), model: field(t('model'), { value: p?.model }), subcategory: field(t('subcategory'), { value: p?.subcategory }),
    costPrice: field(t('costPrice'), { value: p?.cost == null ? '' : tenge(p.cost), inputmode: 'decimal' }),
    warrantyMonths: field(t('warrantyMonths'), { value: String(p?.warrantyMonths ?? 12), inputmode: 'numeric' }),
    minStock: field(t('minStock'), { value: String(p?.minStock ?? 2), inputmode: 'numeric' }),
  };
  const reason = field(t('reasonLabel'), { maxlength: 300 });
  const specs = { ...(p?.specs || {}) };
  const specBox = h('div', { class: 'stack' });
  const categoryBox = h('div');
  const drawSpecs = () => {
    const keys = [...new Set([...(specDefs[category] || []).map(d => d.key), ...Object.keys(specs)])];
    fill(specBox, ...keys.map(k => {
      const f = field(tr('spec_' + k, k), { value: specs[k] || '' });
      f.input.addEventListener('input', e => (specs[k] = e.target.value));
      return f;
    }));
  };
  const drawCategories = () => fill(categoryBox, h('div', { class: 'field-label' }, t('category')),
    choices(shop.meta.categories.map(c => c.code), category, c => { category = c; drawCategories(); drawSpecs(); }, c => categoryName(c)));
  drawCategories();
  drawSpecs();

  async function save() {
    const draft = {
      category, name: name.input.value.trim(), description: descriptions[0].input.value.trim(), descriptionKk: descriptions[1].input.value.trim(),
      descriptionEn: descriptions[2].input.value.trim(), price: decimal(price.input.value), stock: p ? p.stock : whole(stock.input.value),
      discount: whole(discount.input.value), sku: meta.sku.input.value.trim(), model: meta.model.input.value.trim(),
      subcategory: meta.subcategory.input.value.trim(), cost: meta.costPrice.input.value.trim() ? decimal(meta.costPrice.input.value) : null,
      warrantyMonths: whole(meta.warrantyMonths.input.value), minStock: whole(meta.minStock.input.value), image: image.input.value.trim(),
    };
    if ([draft.price, draft.stock, draft.discount, draft.warrantyMonths, draft.minStock].some(Number.isNaN) || Number.isNaN(draft.cost)) {
      toast(t('invalidAmount'), true);
      return;
    }
    const filled = Object.fromEntries(Object.entries(specs).filter(([, v]) => String(v).trim()));
    const ok = await run(async () => {
      let id = p?.id;
      if (id) await put('/admin/products/' + id, { product: draft, reason: reason.input.value.trim() });
      else id = (await post('/admin/products', { product: draft, reason: reason.input.value.trim() })).id;
      await put('/admin/products/' + id + '/specs', { specs: filled, order: Object.keys(filled) });
      return id;
    }, { message: t('saved'), rerender: false });
    if (ok) back();
  }

  return frag(
    title(t(p ? 'editProduct' : 'addProduct')),
    panel(name, image, categoryBox, price, discount, !p && stock,
      p && button(t('warehouse') + ' · ' + p.stock, () => open({ page: 'warehouse', id: p.id }), { variant: 'light', icon: 'file-tray-stacked-outline' })),
    panel(...descriptions),
    panel(section(t('details') !== 'details' ? t('details') : t('sku')), h('div', { class: 'cols' }, Object.values(meta))),
    panel(section(t('editSpecs')), specBox),
    panel(reason, button(t('save'), save, { icon: 'checkmark' }),
      p && button(t(p.active ? 'hide' : 'show'), () => confirmSheet(t(p.active ? 'hide' : 'show'), p.name, t(p.active ? 'hide' : 'show'),
        async () => { if (await run(() => put('/admin/products/' + p.id + '/active', { active: !p.active, reason: reason.input.value.trim() }), { rerender: false })) back(); }),
      { variant: p.active ? 'danger' : 'light' })),
  );
}

// ---------------------------------------------------------------- warehouse

const OPERATIONS = ['receipt', 'writeOff', 'adjustment', 'defectiveWriteOff'];

export async function warehouse(route) {
  const [products, moves] = await Promise.all([get('/admin/products'), get('/admin/movements', { productId: route.id ?? '' })]);
  const p = products.find(x => x.id === route.id);
  const f = (route.f ||= { q: '', filter: 'stockFilterAll', sort: 'sortStock', op: 'receipt' });
  const movementList = panel(section(t('movements')),
    !moves.length && muted(t('emptyList')),
    moves.slice(0, 80).map(m => h('div', { class: 'list-row' },
      h('div', { class: 'grow' }, h('div', { class: 'strong' }, (route.id ? '' : m.product + ' · ') + tr('mv_' + m.kind, m.kind)),
        muted(dateLabel(m.at, true) + ' · ' + (m.actor || '') + (m.reason ? ' · ' + m.reason : '') + (m.orderId ? ' · #' + m.orderId : ''))),
      h('b', { style: { color: m.delta < 0 ? 'var(--sale)' : 'var(--leaf)' } }, (m.delta > 0 ? '+' : '') + m.delta + ' → ' + m.stockAfter))));
  if (p) {
    const prices = await get('/admin/products/' + p.id + '/prices');
    const qty = field(t('quantity'), { inputmode: 'numeric' });
    const reason = field(t('reasonLabel'), { maxlength: 300 });
    return frag(
      panel(
        h('div', { class: 'row' }, productImage(p.image, 56, p.name), h('div', { class: 'grow' }, section(p.name), muted(p.sku || ''))),
        h('div', { class: 'cols' }, h('div', { class: 'stat' }, muted(t('sellableStock')), h('b', null, p.stock)),
          h('div', { class: 'stat' }, muted(t('defectiveStock')), h('b', null, p.defective ?? 0)),
          h('div', { class: 'stat' }, muted(t('minStock')), h('b', null, p.minStock ?? 0))),
        choices(OPERATIONS, f.op, v => { f.op = v; render(); }),
        qty, reason,
        button(t('stockOperation'), () => {
          const n = Number(qty.input.value);
          if (!Number.isInteger(n) || !reason.input.value.trim()) { toast(t('validation'), true); return; }
          confirmSheet(t(f.op), p.name + ' · ' + n, t('save'), () => run(() => post('/admin/products/' + p.id + '/stock',
            { operation: f.op, quantity: n, reason: reason.input.value.trim() }), { message: t('saved') }), 'solid');
        }, { icon: 'swap-vertical-outline' }),
        button(t('editProduct'), () => open({ page: 'editProduct', id: p.id }), { variant: 'light' })),
      panel(section(t('priceHistory')), !prices.length && muted(t('emptyList')),
        prices.map(x => h('div', { class: 'body' }, dateLabel(x.at, true) + ' · ' + money(x.oldPrice) + ' → ' + money(x.newPrice) + ' · ' + x.oldDiscount + '% → '
          + x.newDiscount + '% · ' + t('costPrice') + ' ' + (x.oldCost == null ? '—' : money(x.oldCost)) + ' → ' + (x.newCost == null ? '—' : money(x.newCost))))),
      movementList,
    );
  }
  const search = searchBox(t('searchProducts'), { value: f.q });
  search.input.addEventListener('change', e => { f.q = e.target.value; render(); });
  const items = products.filter(x => (x.name + ' ' + (x.sku || '')).toLowerCase().includes(f.q.toLowerCase())
    && (f.filter === 'stockFilterAll' || (f.filter === 'outOfStock' ? x.stock === 0 : f.filter === 'defectiveStock' ? (x.defective ?? 0) > 0 : x.stock <= (x.minStock ?? 0))))
    .sort((a, b) => (f.sort === 'sortStock' ? a.stock - b.stock : a.name.localeCompare(b.name)));
  return frag(
    title(t('warehouse')),
    search,
    filters(['stockFilterAll', 'outOfStock', 'needsRestock', 'defectiveStock'], f.filter, v => { f.filter = v; render(); }),
    filters(['sortStock', 'sortName'], f.sort, v => { f.sort = v; render(); }),
    panel(items.map(x => h('button', { class: 'list-row', onclick: () => open({ page: 'warehouse', id: x.id }) },
      productImage(x.image, 40, x.name), h('span', { class: 'grow strong' }, x.name),
      status(String(x.stock), x.stock <= (x.minStock ?? 0))))),
    movementList,
  );
}

// ---------------------------------------------------------------- orders & delivery

const STAGES = ['created', 'confirmed', 'packing', 'courierHanded', 'inTransit', 'delivered', 'cancelled'];

export async function manageOrders(route) {
  const list = await get('/admin/orders', { stage: route.stage || '', q: route.q || '' });
  const search = searchBox(t('searchOrders'), { value: route.q });
  search.input.addEventListener('change', e => { route.q = e.target.value; render(); });
  const revenue = list.reduce((n, o) => n + (o.status === 'completed' && o.payment === 'paid' ? o.total : 0), 0);
  return frag(
    title(t('manageOrders')),
    panel(muted(t('revenue')), h('div', { class: 'price' }, money(revenue))),
    search,
    filters(STAGES, route.stage, v => { route.stage = route.stage === v ? '' : v; render(); }),
    !list.length && empty('receipt-outline', t('emptyOrders')),
    list.map(o => orderRow(o, true)),
  );
}

export async function deliveryBoard(route) {
  const list = await get('/admin/orders');
  const active = STAGES.filter(s => list.some(o => o.stage === s));
  const rows = list.filter(o => !route.stage || o.stage === route.stage);
  return frag(
    title(t('deliveryBoard')),
    filters(active, route.stage, v => { route.stage = route.stage === v ? '' : v; render(); }, v => t(v) + ' · ' + list.filter(o => o.stage === v).length),
    panel(rows.map(o => h('button', { class: 'list-row', onclick: () => open({ page: 'order', id: o.id }) },
      icon(o.method === 'pickup' ? 'storefront-outline' : 'car-outline', 22, 'var(--leaf)'),
      h('div', { class: 'grow stack tight' },
        h('div', { class: 'spread' }, h('span', { class: 'strong' }, '#' + o.id + ' · ' + cityName(o.city)), status(t(o.stage), o.stage === 'cancelled')),
        muted(o.buyer + ' · ' + dateLabel(o.eta))),
      icon('chevron-forward', 18, 'var(--muted)')))),
  );
}

// ---------------------------------------------------------------- customers

export async function customers(route) {
  if (route.id) return customerCard(route);
  const list = await get('/admin/customers', { q: route.q || '', sort: route.sort || 'spent' });
  const search = searchBox(t('searchCustomers'), { value: route.q });
  search.input.addEventListener('change', e => { route.q = e.target.value; render(); });
  return frag(
    title(t('customers')),
    search,
    filters(['spent', 'orders', 'level', 'registered', 'name'], route.sort || 'spent', v => { route.sort = v; render(); },
      v => tr('sort' + v[0].toUpperCase() + v.slice(1), v)),
    panel(!list.length && muted(t('emptyList')), list.map(c => h('button', { class: 'list-row', onclick: () => open({ page: 'customers', id: c.id }) },
            h('div', { class: 'grow stack tight' },
        h('div', { class: 'spread' }, strong(c.name), strong(money(c.spent))),
        h('div', { class: 'muted', style: { overflowWrap: 'anywhere' } }, c.email),
        muted([c.phone, levelName(c.level), t('ordersCount') + ': ' + c.orders].filter(Boolean).join(' · '))),
      icon('chevron-forward', 18, 'var(--muted)')))),
  );
}

async function customerCard(route) {
  const card = await get('/admin/customers/' + route.id);
  const c = card.customer;
  const note = field((n => n ? n[0].toUpperCase() + n.slice(1) : t('internalNotes'))(t('internalNotes').match(/\((.*)\)/)?.[1]), { multiline: true, maxlength: 1000 });
  const link = (label, onclick, right, sub) => h('button', { class: 'list-row', onclick }, h('span', { class: 'grow' }, h('span', { class: 'body' }, label), sub && muted(sub)), right, icon('chevron-forward', 16, 'var(--muted)'));
  return frag(
    panel(section(c.name), h('div', { class: 'body' }, c.email + (c.phone ? ' · ' + c.phone : '')),
      muted(t('registered') + ' · ' + (c.createdAt ? dateLabel(c.createdAt) : t('unknownDate'))),
      value(t('currentLevel'), levelName(c.level)), value(t('ordersCount'), c.orders), value(t('completedOrders'), c.completed),
      value(t('totalSpent'), money(c.spent)), value(t('averageCheck'), money(c.average)), value(t('bonusBalance'), money(c.balance)),
      button(t('grantCompensation'), () => open({ page: 'compensations', userId: c.id }), { icon: 'gift-outline' }),
      button(t('personalOfferShort'), () => open({ page: 'offers', userId: c.id, email: c.email }), { variant: 'light', icon: 'pricetag-outline' })),
    panel(section(t('orders')), !card.orders.length && muted(t('emptyList')),
      card.orders.map(o => link('#' + o.id + ' · ' + t(o.stage), () => open({ page: 'order', id: o.id }), h('b', null, money(o.total)), dateLabel(o.createdAt)))),
    panel(section(t('adminReviews')), !card.reviews.length && muted(t('emptyList')),
      card.reviews.map(r => link(r.product + ' · ★ ' + r.rating + ' · ' + r.body, () => open({ page: 'adminReviews', id: r.id })))),
    panel(section(t('support')), !card.tickets.length && muted(t('emptyList')),
      card.tickets.map(r => link('#' + r.id + ' · ' + t('topic_' + r.topic) + ' · ' + t('ticket_' + r.status), () => open({ page: 'ticket', id: r.id })))),
    panel(section(t('returnsTitle')), !card.returns.length && muted(t('emptyList')),
      card.returns.map(r => link('#' + r.id + ' · ' + t('return_' + r.status), () => open({ page: 'returnAdmin', id: r.id })))),
    panel(section(t('compensations')), !card.compensations.length && muted(t('emptyList')),
      card.compensations.map(r => h('div', { class: 'body' }, tr('comp_' + r.kind, r.kind) + ' · ' + r.reason))),
    panel(section(t('favorites')), !card.favorites.length && muted(t('emptyList')), card.favorites.map(r => link(r.name, () => open({ page: 'product', id: r.id })))),
    panel(section(t('history') + ' · ' + t('loyalty')), !card.bonus.length && muted(t('emptyList')),
      card.bonus.map(r => value(t(r.reason) + (r.orderId ? ' · #' + r.orderId : ''), (r.amount > 0 ? '+' : '') + money(r.amount)))),
    panel(section(t('internalNotes').replace(/\s*\(.*\)$/, '')),
      card.notes.map(n => h('div', { class: 'bubble' }, h('div', { class: 'strong' }, n.admin), h('div', { class: 'body pre' }, n.body), muted(dateLabel(n.at, true)))),
      note, button(t('addNote'), () => run(() => post('/admin/customers/' + c.id + '/notes', { body: note.input.value.trim() })))),
  );
}

// ---------------------------------------------------------------- reviews

export async function adminReviews(route) {
  const f = (route.f ||= { reply: 'all', tone: 'all', sort: 'newest', rating: null, productId: null, from: '', to: '' });
  const query = { reply: f.reply === 'all' ? '' : f.reply, tone: f.tone === 'all' ? '' : f.tone, sort: f.sort, rating: f.rating ?? '', productId: f.productId ?? '', from: f.from, to: f.to };
  const rows = await get('/admin/reviews', route.id ? {} : query);
  if (route.id) {
    const r = rows.find(x => x.id === route.id);
    if (!r) throw new Error('reviewMissing');
    const body = field(t('writeReply'), { multiline: true, value: r.reply || '', maxlength: 2000 });
    return panel(
      h('div', { class: 'strong' }, r.product + ' · ★ ' + r.rating),
      muted((r.customer || r.author) + ' · ' + dateLabel(r.createdAt, true) + (r.orderId ? ' · #' + r.orderId : '')),
      h('div', { class: 'body pre' }, r.body),
      r.purchase != null && muted(t('purchasePrice') + ' · ' + money(r.purchase) + (r.code ? ' · ' + r.code : '') + ' · ' + t('rewardGiven') + ' · ' + money(r.reward)),
      r.reply && h('div', { class: 'bubble mine' }, h('div', { class: 'strong' }, t('officialReply')), h('div', { class: 'body pre' }, r.reply)),
      body,
      button(t('useTemplate'), () => { body.input.value = t(r.rating >= 4 ? 'replyPositive' : r.rating <= 2 ? 'replyNegative' : 'replyNeutral'); }, { variant: 'light' }),
      button(t('publishReply'), () => confirmSheet(t('confirmPublish'), '', t('publishReply'),
        () => run(() => put('/admin/reviews/' + r.id + '/reply', { body: body.input.value.trim() }), { message: t('saved') }), 'solid')),
      r.reply && button(t('deleteReply'), () => confirmSheet(t('confirmDelete'), '', t('deleteReply'), () => run(() => del('/admin/reviews/' + r.id + '/reply'))), { variant: 'danger' }));
  }
  const from = field(t('dateFromShort'), { type: 'date', value: f.from });
  const to = field(t('dateToShort'), { type: 'date', value: f.to });
  from.input.addEventListener('change', e => { f.from = e.target.value; render(); });
  to.input.addEventListener('change', e => { f.to = e.target.value; render(); });
  return frag(
    title(t('adminReviews')),
    h('div', { class: 'fields' }, from, to),
    filters(['all', 'unanswered', 'answered'], f.reply, v => { f.reply = v; render(); }),
    filters(['all', 'positive', 'negative'], f.tone, v => { f.tone = v; render(); }),
    filters(['newest', 'oldest', 'ratingLow', 'ratingHigh'], f.sort, v => { f.sort = v; render(); }),
    filters([1, 2, 3, 4, 5], f.rating, v => { f.rating = f.rating === v ? null : v; render(); }, v => '★ ' + v),
    !rows.length && empty('star-outline', t('emptyList')),
    panel(rows.map(r => h('button', { class: 'list-row', onclick: () => open({ page: 'adminReviews', id: r.id }) },
      h('div', { class: 'grow stack tight' }, h('div', { class: 'strong' }, r.product), h('div', { class: 'muted clamp2' }, '★ ' + r.rating + ' · ' + r.body),
        status(r.reply ? t('answered') : t('unanswered'), !r.reply)),
      icon('chevron-forward', 18, 'var(--muted)')))),
  );
}

// ---------------------------------------------------------------- support (admin list)

export async function adminSupport(route) {
  const rows = await get('/admin/tickets', { status: route.status || '', topic: route.topic || '' });
  return frag(
    title(t('support')),
    muted(t('newTickets') + ' · ' + rows.filter(r => r.status === 'new').length + ' · ' + t('unreadMessages') + ' · ' + rows.reduce((n, r) => n + r.unread, 0)),
    filters(TICKET_STATUSES, route.status, v => { route.status = route.status === v ? '' : v; render(); }, v => t('ticket_' + v)),
    filters(['product', 'delivery', 'payment', 'bonuses', 'coupons', 'return', 'warranty', 'other'], route.topic,
      v => { route.topic = route.topic === v ? '' : v; render(); }, v => t('topic_' + v)),
    !rows.length ? empty('chatbubbles-outline', t('emptyList')) : panel(rows.map(r => ticketRow(r, true))),
  );
}

// ---------------------------------------------------------------- offers & bonus rules

const EFFECTS = ['percent', 'fixed', 'freeDelivery', 'gift'];
const SCOPES = ['all', 'product', 'category', 'brand', 'firstBuyer', 'personal'];
const ITEM_SCOPES = ['all', 'category', 'product', 'brand'];

export async function offers(route) {
  if (route.edit !== undefined || route.userId) return offerEditor(route);
  const list = await get('/admin/offers');
  return frag(
    title(t('offers')),
    button(t('newOffer'), () => { route.edit = null; render(); }, { icon: 'add' }),
    panel(list.map(o => h('button', { class: 'list-row', onclick: () => { route.edit = o.id; render(); } },
      icon(o.active ? 'pricetag-outline' : 'eye-off-outline', 22, o.active ? 'var(--leaf)' : 'var(--muted)'),
            h('div', { class: 'grow stack tight' }, strong(o.title),
        muted([plain(t(o.effect)), o.code !== o.title && o.code, t(o.scope), o.ends && dateLabel(o.ends)].filter(Boolean).join(' · ')),
        muted(t('usedTimes') + ': ' + o.uses)),
      icon('chevron-forward', 18, 'var(--muted)')))),
    await bonusSettings(),
  );
}

async function offerEditor(route) {
  const personal = !!route.userId;
  const [list, products] = await Promise.all([personal ? [] : get('/admin/offers'), get('/admin/products')]);
  const o = list.find(x => x.id === route.edit);
  const s = route.form ||= {
    effect: o?.effect || 'percent', scope: o?.scope || 'all', target: o?.target || '', itemScope: o?.itemScope || 'all',
    itemTarget: o?.itemTarget || '', single: personal || !!o?.perUserLimit, active: o ? o.active : true,
  };
  const titleField = field(t('offerTitle'), { value: o?.title, maxlength: 80 });
  const code = field(t('optionalCode'), { value: o?.code, autocomplete: 'off' });
  const amount = field(t('value') + (s.effect === 'percent' ? ' (%)' : ' (₸)'), { value: o ? (s.effect === 'percent' ? String(o.amount) : tenge(o.amount)) : '', inputmode: 'decimal' });
  const minimum = field(t('minimum'), { value: o ? tenge(o.minimum) : '0', inputmode: 'decimal' });
  const maxUses = field(t('maxUses'), { value: String(o?.maxUses ?? (personal ? 1 : 0)), inputmode: 'numeric' });
  const starts = field(t('starts').replace(/\s*\(.*\)$/, ''), { type: 'date', value: o?.starts || '' });
  const ends = field(t('ends').replace(/\s*\(.*\)$/, ''), { type: 'date', value: o?.ends || '' });
  const keep = () => { route.keep = { title: titleField.input.value, code: code.input.value, amount: amount.input.value, minimum: minimum.input.value, maxUses: maxUses.input.value, starts: starts.input.value, ends: ends.input.value }; };
  if (route.keep) {
    const k = route.keep;
    [[titleField, k.title], [code, k.code], [amount, k.amount], [minimum, k.minimum], [maxUses, k.maxUses], [starts, k.starts], [ends, k.ends]].forEach(([f, v]) => (f.input.value = v));
  }
  const set = change => { keep(); Object.assign(s, change); render(); };
  const targets = scope => scope === 'product' ? products.map(p => [String(p.id), p.name])
    : scope === 'category' ? shop.meta.categories.map(c => [c.code, categoryName(c.code)])
      : scope === 'brand' ? shop.meta.brands.map(b => [b, b]) : [];
  const targetChips = (scope, current, key) => {
    const options = targets(scope);
    return options.length > 0 && h('div', { class: 'wrap scroll-y' }, options.map(([v, label]) => chip(label, current === v, () => set({ [key]: v }))));
  };
  const done = () => { delete route.edit; delete route.form; delete route.keep; if (personal) back(); else render(); };

  async function save() {
    const amountValue = s.effect === 'freeDelivery' ? 0 : s.effect === 'percent' ? whole(amount.input.value) : decimal(amount.input.value);
    const common = {
      title: titleField.input.value.trim(), code: code.input.value.trim() || null, effect: s.effect, amount: amountValue,
      itemScope: s.itemScope, itemTarget: s.itemTarget, minimum: decimal(minimum.input.value), maxUses: whole(maxUses.input.value),
      starts: starts.input.value || null, ends: ends.input.value || null, active: s.active,
    };
    if ([common.amount, common.minimum, common.maxUses].some(Number.isNaN)) { toast(t('invalidAmount'), true); return; }
    const ok = await run(() => personal
      ? post('/admin/customers/' + route.userId + '/offers', { ...common, singleUse: s.single })
      : o ? put('/admin/offers/' + o.id, { ...common, scope: s.scope, target: s.target, perUserLimit: s.single ? 1 : 0 })
        : post('/admin/offers', { ...common, scope: s.scope, target: s.target, perUserLimit: s.single ? 1 : 0 }),
    { message: t('saved'), rerender: false });
    if (ok) done();
  }

  return frag(
    title(personal ? t('personalOffer') : t(o ? 'editOffer' : 'newOffer') === (o ? 'editOffer' : 'newOffer') ? t('offers') : t(o ? 'editOffer' : 'newOffer')),
    personal && route.email && muted(route.email),
    panel(titleField, code,
      choices(EFFECTS, s.effect, v => set({ effect: v, ...(['gift', 'freeDelivery'].includes(v) && ['product', 'category', 'brand'].includes(s.scope) ? { scope: 'all', target: '' } : {}) }), v => plain(tr(v))),
      s.effect !== 'freeDelivery' && amount),
    !personal && panel(section(t('offerScope') !== 'offerScope' ? t('offerScope') : t('appliesTo')),
      choices(SCOPES.filter(k => !['freeDelivery', 'gift'].includes(s.effect) || !['product', 'category', 'brand'].includes(k)), s.scope, v => set({ scope: v, target: '' })),
      s.scope === 'personal' && (() => { const e = field(t('email'), { value: s.target, type: 'email' }); e.input.addEventListener('change', ev => (s.target = ev.target.value.trim())); return e; })(),
      targetChips(s.scope, s.target, 'target')),
    panel(section(t('appliesTo')),
      choices(ITEM_SCOPES, s.itemScope, v => set({ itemScope: v, itemTarget: '' })),
      targetChips(s.itemScope, s.itemTarget, 'itemTarget')),
    panel(h('div', { class: 'fields' }, starts, ends), minimum, maxUses,
      checkbox(t('singleUse'), s.single, v => set({ single: v })), checkbox(t('activeOffer'), s.active, v => set({ active: v })),
      button(t('save'), save, { icon: 'checkmark' }),
      o && button(t(o.active ? 'hide' : 'show'), () => run(() => put('/admin/offers/' + o.id + '/active', { active: !o.active }), { rerender: false }).then(ok => ok && done()), { variant: 'light' }),
      button(t('back'), done, { variant: 'light' })),
  );
}

async function bonusSettings() {
  const rules = await get('/admin/bonus-rules');
  const keys = ['bonusRate', 'bonusMinimum', 'bonusCap', 'reviewBonus'];
  const inputs = Object.fromEntries(keys.map(k => [k, field(t(k), { value: k === 'bonusRate' ? String(rules[k]) : tenge(rules[k]), inputmode: 'decimal' })]));
  return panel(section(t('rewardTerms')), h('div', { class: 'fields' }, Object.values(inputs)),
    button(t('save'), async () => {
      const body = Object.fromEntries(keys.map(k => [k, k === 'bonusRate' ? whole(inputs[k].input.value) : decimal(inputs[k].input.value)]));
      if (Object.values(body).some(Number.isNaN)) { toast(t('invalidAmount'), true); return; }
      const saved = await run(() => put('/admin/bonus-rules', body), { message: t('saved') });
      if (saved) shop.meta.rules = saved;
    }));
}

export async function bonusSystem() {
  return frag(title(t('bonusSystem')), await bonusSettings(), muted(t('loyaltyTerms')));
}

export async function loyaltyLevels(route) {
  const data = route.data ||= await get('/admin/loyalty');
  const keys = [['code', 'levelCode'], ['nameRu', 'nameRu'], ['nameKk', 'nameKk'], ['nameEn', 'nameEn'], ['threshold', 'threshold'], ['rate', 'ratePercent']];
  return frag(
    title(t('loyaltyLevels')),
    panel(checkbox(t('levelsOn'), data.enabled, v => { data.enabled = v; })),
    data.levels.map((l, i) => panel(
      section((localName(l) || l.code || t('addLevel')) + ' · ' + (l.rate ?? 0) + '%'),
      h('div', { class: 'fields' }, keys.map(([k, labelKey]) => {
        const f = field(t(labelKey), { value: k === 'threshold' ? tenge(l.threshold) : String(l[k] ?? ''), inputmode: ['threshold', 'rate'].includes(k) ? 'decimal' : undefined });
        f.input.addEventListener('input', e => { l[k] = k === 'threshold' ? decimal(e.target.value) : k === 'rate' ? whole(e.target.value) : e.target.value; });
        return f;
      })),
      button(t('removeLevel'), () => { data.levels.splice(i, 1); render(); }, { variant: 'danger' }))),
    button(t('addLevel'), () => { data.levels.push({ code: '', nameRu: '', nameKk: '', nameEn: '', threshold: 0, rate: 0 }); render(); }, { variant: 'light', icon: 'add' }),
    button(t('save'), () => confirmSheet(t('loyaltyLevels'), '', t('save'), async () => {
      const levels = data.levels.map(({ code, nameRu, nameKk, nameEn, threshold, rate }) => ({ code, nameRu, nameKk, nameEn, threshold, rate }));
      if (levels.some(l => Number.isNaN(l.threshold) || Number.isNaN(l.rate))) { toast(t('invalidAmount'), true); return; }
      const saved = await run(() => put('/admin/loyalty', { levels, enabled: data.enabled }), { message: t('saved'), rerender: false });
      if (saved) { route.data = null; shop.meta = await get('/meta'); render(); }
    }, 'solid'), { icon: 'checkmark' }),
  );
}

// ---------------------------------------------------------------- returns & compensations

export async function returnsTitle(route) {
  const rows = await get('/admin/returns', { status: route.status || '' });
  return frag(
    title(t('returnsTitle')),
    filters(RETURN_STATUSES, route.status, v => { route.status = route.status === v ? '' : v; render(); }, v => t('return_' + v)),
    !rows.length ? empty('return-down-back-outline', t('emptyList')) : panel(rows.map(r => returnRow(r, 'returnAdmin'))),
  );
}

const COMP_KINDS = ['bonus', 'percentOffer', 'fixedOffer', 'freeDelivery', 'replacement', 'refund'];

export async function compensations(route) {
  if (!route.userId) {
    const [list, people] = await Promise.all([get('/admin/compensations'), get('/admin/customers')]);
    return frag(
      title(t('compensations')),
      section(t('customers')),
      panel(people.map(c => h('button', { class: 'list-row', onclick: () => open({ page: 'compensations', userId: c.id }) },
        h('span', { class: 'grow' }, strong(c.name), muted(c.email)), icon('chevron-forward', 18, 'var(--muted)')))),
      section(t('history')),
      !list.length && muted(t('emptyList')),
      list.length > 0 && panel(list.map(c => h('div', { class: 'list-row' }, h('div', { class: 'grow' }, h('div', { class: 'strong' }, c.customer + ' · ' + tr('comp_' + c.kind, c.kind)),
        muted(dateLabel(c.createdAt, true) + ' · ' + c.reason + (c.code ? ' · ' + c.code : ''))),
      c.amount > 0 && h('b', null, c.kind === 'percentOffer' ? c.amount + '%' : money(c.amount))))),
    );
  }
  const card = await get('/admin/customers/' + route.userId);
  const f = (route.f ||= { kind: 'bonus', orderId: route.orderId ?? null, productId: null, key: crypto.randomUUID?.() || String(Date.now()) + Math.random() });
  const order = f.orderId ? await get('/admin/orders/' + f.orderId) : null;
  const amount = field(t('amount') + (f.kind === 'percentOffer' ? ' (%)' : ' (₸)'), { inputmode: 'decimal' });
  const qty = field(t('quantity'), { value: '1', inputmode: 'numeric' });
  const reason = field(t('reasonLabel'), { multiline: true, maxlength: 500 });
  const goods = ['replacement', 'refund'].includes(f.kind);
  return frag(
    title(t('grantCompensation')),
    panel(
      h('div', { class: 'strong' }, card.customer.name + ' · ' + card.customer.email),
      route.ticketId && muted(t('ticket') + ' #' + route.ticketId),
      choices(COMP_KINDS, f.kind, v => { f.kind = v; render(); }, v => tr('comp_' + v, v)),
      h('div', { class: 'wrap' }, chip(t('general'), !f.orderId, () => { f.orderId = null; f.productId = null; render(); }),
        card.orders.map(o => chip('#' + o.id, f.orderId === o.id, () => { f.orderId = o.id; f.productId = null; render(); }))),
      goods && order && choices(order.lines.map(l => l.productId), f.productId, v => { f.productId = v; render(); }, v => order.lines.find(l => l.productId === v).name),
      goods && qty,
      ['bonus', 'fixedOffer', 'percentOffer'].includes(f.kind) && amount,
      reason,
      button(t('grantCompensation'), () => confirmSheet(t('grantCompensation'), card.customer.name, t('save'), async () => {
        const raw = String(amount.input.value).trim().replace(',', '.');
        const value = f.kind === 'percentOffer' ? Math.round(Number(raw)) : Math.round(Number(raw || 0) * 100);
        const ok = await run(() => post('/admin/compensations', { userId: route.userId, kind: f.kind, amount: value || 0, reason: reason.input.value.trim(),
          orderId: f.orderId, ticketId: route.ticketId ?? null, productId: f.productId, quantity: Number(qty.input.value) || 1, requestKey: f.key }),
        { message: t('saved'), rerender: false });
        if (ok) back();
      }, 'solid'), { icon: 'gift-outline' })),
  );
}

// ---------------------------------------------------------------- audit & settings

export async function auditLog(route) {
  const all = await get('/admin/audit', { action: route.action || '', entity: route.entity || '', q: route.q || '' });
  const search = searchBox(t('auditSearch'), { value: route.q });
  search.input.addEventListener('change', e => { route.q = e.target.value; render(); });
  const actions = route.actions ||= [...new Set(all.map(r => r.action))];
  const entities = route.entities ||= [...new Set(all.map(r => r.entity))];
  return frag(
    title(t('auditLog')),
    muted(t('auditImmutable')),
    search,
    filters(actions, route.action, v => { route.action = route.action === v ? '' : v; render(); }, auditAction),
    filters(entities, route.entity, v => { route.entity = route.entity === v ? '' : v; render(); }, v => tr('entity_' + v, v)),
    !all.length && empty('document-text-outline', t('emptyList')),
        all.length > 0 && panel(all.map(r => h('div', { class: 'list-row' }, h('div', { class: 'grow stack tight' },
      strong(auditAction(r.action)),
      muted(dateLabel(r.at, true) + ' · ' + r.admin),
      h('div', { class: 'body' }, tr('entity_' + r.entity, r.entity) + (r.entityId ? ' #' + r.entityId : '')),
      (r.oldValue || r.newValue) && h('div', { class: 'body pre' }, r.oldValue == null ? auditValue(r.newValue) : auditValue(r.oldValue) + ' → ' + auditValue(r.newValue)),
      r.reason && muted(r.reason))))),
  );
}

export async function settings() {
  const products = await get('/admin/products');
  return frag(
    title(t('settings')),
    panel(
      value(t('databaseInfo'), 'MySQL · Spring Data JPA'),
      value(t('catalog'), products.length),
      value('API', location.origin + '/api'),
      muted('Java 21 · Spring Boot · Spring Security · Flyway · Chart.js')),
    button(t('profile'), () => open({ page: 'profile' }), { variant: 'light', icon: 'person-outline' }),
  );
}
