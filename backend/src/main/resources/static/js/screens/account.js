// Account screens: sign-in, profile, addresses, loyalty, notifications, coupons, support chat and returns
// (CustomerForms.tsx, AccountScreens.tsx, screens/AfterSales.tsx).
import { get, post, put, del, token } from '../api.js';
import { t, money, dateLabel, localName, language } from '../i18n.js';
import { h, fill, frag, icon, button, iconButton, chip, panel, section, title, muted, strong, productImage, field, empty, status, sheet,
  confirmSheet, toast } from '../ui.js';
import { shop, open, root, back, run, isAdmin, cityName, changeLanguage, refreshCounters, showError, render } from '../shop.js';
import { formatAddress, addressEditor, value } from './orders.js';

const label = (prefix, code) => t(prefix + code);
const choices = (values, current, onPick, prefix = '') =>
  h('div', { class: 'wrap' }, values.map(v => chip(prefix ? label(prefix, v) : t(v), v === current, () => onPick(v))));
const filters = (values, current, onPick, prefix = '') =>
  h('div', { class: 'rail chips', role: 'group' }, values.map(v => chip(prefix ? label(prefix, v) : t(v), v === current, () => onPick(v))));
const plain = text => String(text).replace(/,\s*[₸%]$|\s*\([₸%]\)$/, '');

// ---------------------------------------------------------------- sign in / sign up

export function signIn(route) {
  let signup = false;
  const wrap = h('div', { class: 'stack' });
  const draw = () => {
    const name = field(t('name'), { maxlength: 60, autocomplete: 'name' });
    const phone = field(t('phone'), { type: 'tel', autocomplete: 'tel', maxlength: 30 });
    const email = field(t('email'), { type: 'email', autocomplete: 'email' });
    const password = field(t('password'), { type: 'password', autocomplete: signup ? 'new-password' : 'current-password' });
    const submit = h('button', { type: 'submit', class: 'button' }, t(signup ? 'signUp' : 'signIn'));
    const form = h('form', { class: 'stack', novalidate: true }, signup && name, signup && phone, email, password,
      signup && muted(t('passwordRule')), submit);
    form.addEventListener('submit', async e => {
      e.preventDefault();
      submit.disabled = true;
      try {
        const body = { email: email.input.value.trim(), password: password.input.value };
        const session = signup
          ? await post('/auth/register', { ...body, name: name.input.value.trim(), phone: phone.input.value.trim() })
          : await post('/auth/login', body);
        token.set(session.token);
        shop.user = session.user;
        await refreshCounters();
        const target = route.page === 'signIn' ? route.then || 'profile' : route.page;
        root({ page: shop.user.role === 'admin' && target === 'profile' ? 'adminPanel' : target });
      } catch (err) {
        showError(err);
        submit.disabled = false;
      }
    });
    const demo = (login, pass) => h('button', { type: 'button', class: 'list-row', onclick: () => {
      email.input.value = login;
      password.input.value = pass;
      submit.focus();
    } }, icon('person-circle-outline', 24, 'var(--leaf)'), h('div', { class: 'grow' }, strong(login), muted(pass)), icon('arrow-forward', 18, 'var(--muted)'));
    fill(wrap,
      title(t('account')),
      panel(
        h('div', { class: 'wrap', role: 'tablist' }, chip(t('signIn'), !signup, () => { signup = false; draw(); }), chip(t('signUp'), signup, () => { signup = true; draw(); })),
        muted(t(signup ? 'signUpHint' : 'signInHint')),
        form),
      !signup && panel(section(t('demoAccounts')), muted(t('demoAccountsHint')),
        demo('demo@techshop.local', 'Demo12345'), demo('admin@techshop.local', 'Admin12345')),
    );
  };
  draw();
  return wrap;
}

// ---------------------------------------------------------------- profile

const LINKS = [['chooseCity', 'location-outline'], ['compare', 'git-compare-outline'], ['compatibility', 'hardware-chip-outline'],
  ['myReturns', 'return-down-back-outline'], ['personalOffers', 'pricetag-outline'], ['favorites', 'heart-outline'], ['orders', 'receipt-outline'],
  ['addresses', 'map-outline'], ['loyalty', 'wallet-outline'], ['coupons', 'ticket-outline'], ['notifications', 'notifications-outline'],
  ['support', 'help-circle-outline']];

export function profile() {
  const user = shop.user;
  const box = h('div', { class: 'stack' });
  const draw = (edit = false) => {
    const name = field(t('name'), { value: user?.name, maxlength: 60 });
    const phone = field(t('phone'), { value: user?.phone, type: 'tel', maxlength: 30 });
    fill(box, 
      panel(
        h('div', { class: 'spread' }, title(user?.name ?? t('profile')),
          user && !edit && iconButton(t('edit'), 'create-outline', () => draw(true))),
        user ? frag(
          edit ? frag(name, phone, button(t('save'), async () => {
            const saved = await run(() => put('/auth/me', { name: name.input.value.trim(), phone: phone.input.value.trim() }), { message: t('saved') });
            if (saved) shop.user = saved;
          }), button(t('back'), () => draw(false), { variant: 'light' })) : null,
          h('div', { class: 'body' }, user.email + (user.phone ? ' · ' + user.phone : '')),
          h('div', { class: 'wrap' }, status(t('loyalty') + ' · ' + money(shop.summary?.balance ?? 0)),
            shop.summary?.loyalty?.enabled && status(localName(shop.summary.loyalty.level) + ' · ' + shop.summary.loyalty.rate + '%'))) :
          button(t('signIn') + ' / ' + t('signUp'), () => open({ page: 'signIn' }))),
      panel(LINKS.map(([page, name]) => h('button', { class: 'list-row', onclick: () => open({ page }) },
        icon(name), h('span', { class: 'grow strong' }, t(page === 'chooseCity' ? 'city' : page) + (page === 'chooseCity' ? ' · ' + cityName(shop.city) : '')),
        page === 'notifications' && shop.summary?.unreadNotifications > 0 && h('span', { class: 'badge static' }, shop.summary.unreadNotifications),
        icon('chevron-forward', 18, 'var(--muted)')))),
      isAdmin() && panel(section(t('manage')), button(t('adminPanel'), () => root({ page: 'adminPanel' }), { variant: 'light', icon: 'settings-outline' })),
      panel(section(t('language')),
        h('div', { class: 'wrap' }, ['ru', 'kk', 'en'].map((l, i) => chip(['Русский', 'Қазақша', 'English'][i], language() === l, () => changeLanguage(l)))),
        muted(t('appVersion'))),
      user && button(t('signOut'), async () => {
        try { await post('/auth/logout'); } catch { /* the token is dropped locally anyway */ }
        token.set(null);
        shop.user = null;
        shop.summary = null;
        await refreshCounters();
        root({ page: 'home' });
      }, { variant: 'danger', icon: 'log-out-outline' }),
    );
  };
  draw();
  return box;
}

// ---------------------------------------------------------------- addresses

export async function addresses(route) {
  const list = await get('/addresses');
  if (route.edit !== undefined) {
    const current = list.find(a => a.id === route.edit);
    return frag(title(t(current ? 'addresses' : 'newAddress')), addressEditor(current, () => { delete route.edit; render(); }));
  }
  return frag(
    title(t('addresses')),
    button(t('newAddress'), () => { route.edit = null; render(); }, { icon: 'add' }),
    !list.length && empty('map-outline', t('emptyList')),
    list.map(a => panel(
      a.main && status(t('primary')),
      h('div', { class: 'body' }, formatAddress(a)),
      h('div', { class: 'wrap' },
        chip(t('edit'), false, () => { route.edit = a.id; render(); }),
        !a.main && chip(t('primary'), false, () => run(() => put('/addresses/' + a.id + '/main'))),
        chip(t('remove'), false, () => confirmSheet(t('remove'), formatAddress(a), t('remove'), () => run(() => del('/addresses/' + a.id))))))),
  );
}

// ---------------------------------------------------------------- loyalty

export function loyaltySummary(v, limit) {
  if (!v?.enabled) return null;
  return panel(
    section(localName(v.level) + ' · ' + v.rate + '%'),
    value(t('completedPurchases'), money(v.spend)),
    v.next && h('div', { class: 'progress', role: 'progressbar', 'aria-valuenow': Math.round(100 * v.progress), 'aria-valuemin': 0, 'aria-valuemax': 100 },
      h('div', { style: { width: Math.round(100 * v.progress) + '%' } })),
    v.next ? value(t('toNextLevel').replace('{level}', localName(v.next)), money(v.toNext)) : h('div', { class: 'body' }, t('maxLevel')),
    limit !== undefined && value(t('redeemableNow'), money(limit)),
    (shop.summary?.balance ?? 0) < 0 && muted(t('bonusDebt')),
    muted(t('loyaltyTerms')));
}

export async function loyalty() {
  const [history, quote] = await Promise.all([get('/account/bonus'),
    get('/cart').then(c => (c.count ? post('/quote', { code: '', spend: 0, city: shop.city, method: 'pickup', addressId: null, tender: 'cash' }) : null)).catch(() => null)]);
  const rules = shop.meta.rules;
  return frag(
    panel(muted(t('bonusBalance')), h('div', { class: 'title' }, money(shop.summary?.balance ?? 0))),
    loyaltySummary(shop.summary?.loyalty, quote?.limit),
    panel(section(t('rewardTerms')), Object.entries(rules).map(([k, n]) => value(plain(t(k)), k === 'bonusRate' ? n + '%' : money(n)))),
    panel(section(t('history')),
      !history.length && muted(t('emptyList')),
      history.map(r => h('div', { class: 'list-row' },
        h('div', { class: 'grow' }, h('div', { class: 'body' }, t(r.reason) + (r.orderId ? ' · #' + r.orderId : '')), muted(dateLabel(r.createdAt, true))),
        h('b', { class: r.amount < 0 ? 'amount-out' : 'amount-in' }, (r.amount > 0 ? '+' : '') + money(r.amount))))),
  );
}

// ---------------------------------------------------------------- notifications

export function notificationTarget(routeJson) {
  let r;
  try { r = JSON.parse(routeJson || '{}'); } catch { return null; }
  if (!r.page) return null;
  return r;
}

export async function notifications(route) {
  const all = await get('/notifications');
  const rows = route.unread ? all.filter(n => !n.read) : all;
  return frag(
    title(t('notifications')),
    h('div', { class: 'wrap' },
      chip(t('unreadOnly'), !!route.unread, () => { route.unread = !route.unread; render(); }),
      chip(t('markAllRead'), false, () => run(() => put('/notifications/read')))),
    !rows.length && empty('notifications-outline', t('emptyList')),
        rows.length > 0 && panel(rows.map(n => {
      const target = notificationTarget(n.route);
      return h('button', { class: 'list-row notice', onclick: async () => {
        if (!n.read) await run(() => put('/notifications/' + n.id + '/read'), { rerender: false });
        if (target) open(target); else render();
      } },
      h('span', { class: 'unread-dot' + (n.read ? ' read' : ''), 'aria-label': n.read ? null : t('unreadOnly') }),
      h('div', { class: 'grow stack tight' },
        h('span', { class: n.read ? 'body' : 'strong' }, t(n.event) + (n.detail ? ' · ' + (/^\d+$/.test(n.detail) ? '#' : '') + n.detail : '')),
        muted(dateLabel(n.createdAt, true))),
      target && icon('chevron-forward', 18, 'var(--muted)'));
    })),
  );
}

// ---------------------------------------------------------------- coupons

function offerAmount(o) {
  if (o.effect === 'percent') return t('discountOff') + ' ' + o.amount + '%';
  if (o.effect === 'fixed') return t('discountOff') + ' ' + money(o.amount);
  return plain(t(o.effect)) + (o.amount ? ' · ' + money(o.amount) : '');
}
const offerTerms = o => [o.minimum ? t('fromAmount') + ' ' + money(o.minimum) : t('noMinimum'), o.ends && t('validUntil') + ' ' + dateLabel(o.ends)].filter(Boolean).join(' · ');

export async function coupons() {
  const offers = (await get('/catalog/offers')).filter(o => o.code && !o.userId && o.available);
  return frag(
    title(t('coupons')),
    !offers.length && empty('ticket-outline', t('emptyList')),
    offers.map(o => panel(
      h('div', { class: 'spread' }, h('span', { class: 'section', style: { userSelect: 'all' } }, o.code),
        h('button', { class: 'chip', 'aria-label': t('copyCode') + ' ' + o.code, onclick: () => navigator.clipboard?.writeText(o.code).then(() => toast(t('copied'))) }, icon('copy-outline', 16))),
      o.title && o.title !== o.code && h('div', { class: 'body' }, o.title),
      strong(offerAmount(o)),
      muted(offerTerms(o)))),
  );
}

export async function personalOffers() {
  const offers = await get('/account/personal-offers');
  const target = o => (o.itemScope === 'category' ? t(o.itemTarget) : o.itemTarget || t('all'));
  return frag(
    title(t('personalOffers')),
    !offers.length && empty('pricetag-outline', t('emptyList'), muted(t('personalOffersHint'))),
    offers.map(o => panel(
      h('div', { class: 'section', style: { userSelect: 'all' } }, o.code ?? o.title),
      h('div', { class: 'body' }, o.title),
      h('div', { class: 'body' }, t('appliesTo') + ' · ' + target(o)),
      h('div', { class: 'body' }, t('used') + ' · ' + o.uses + ' / ' + (o.perUserLimit ? 1 : o.maxUses || '∞')),
      strong(offerAmount(o)),
      muted(offerTerms(o)),
      !o.available && status(t('unavailable').replace(/\.$/, ''), true))),
  );
}

// ---------------------------------------------------------------- support

const TOPICS = ['product', 'delivery', 'payment', 'bonuses', 'coupons', 'return', 'warranty', 'other'];
export const TICKET_STATUSES = ['new', 'inProgress', 'awaitingCustomer', 'resolved', 'closed'];
export const PRIORITIES = ['low', 'normal', 'high', 'urgent'];

export function ticketRow(r, admin = false) {
  return h('button', { class: 'list-row', onclick: () => open({ page: 'ticket', id: r.id }) },
    h('div', { class: 'grow stack', style: { gap: '4px' } },
      h('div', { class: 'strong' }, '#' + r.id + ' · ' + label('topic_', r.topic) + (admin ? ' · ' + r.customer : '')),
      h('div', { class: 'muted clamp2' }, r.last),
      h('div', null, status(label('ticket_', r.status), r.status === 'new'))),
    r.unread > 0 && h('span', { class: 'badge static', 'aria-label': t('unreadMessages') + ': ' + r.unread }, r.unread),
    icon('chevron-forward', 18, 'var(--muted)'));
}

export async function support(route) {
  const [list, orders] = await Promise.all([get('/tickets'), get('/orders')]);
  const form = (route.form ||= { topic: 'other', orderId: route.orderId ?? null });
  const body = field(t('message'), { multiline: true, maxlength: 2000 });
  return frag(
    title(t('support')),
    panel(['faqDelivery', 'faqPay', 'faqReturn'].map(k => h('div', { class: 'body' }, t(k)))),
    panel(
      section(t('supportCenter')),
      muted(t('newTickets') + ' · ' + list.filter(r => r.status === 'new').length + ' · ' + t('unreadMessages') + ' · ' + list.reduce((n, r) => n + r.unread, 0)),
      !list.length && muted(t('emptyList')),
      list.map(r => ticketRow(r))),
    panel(
      section(t('newTicket')),
      choices(TOPICS, form.topic, v => { form.topic = v; render(); }, 'topic_'),
      h('div', { class: 'wrap' }, chip(t('general'), !form.orderId, () => { form.orderId = null; render(); }),
        orders.slice(0, 12).map(o => chip('#' + o.id, form.orderId === o.id, () => { form.orderId = o.id; render(); }))),
      body,
      button(t('send'), async () => {
        const created = await run(() => post('/tickets', { message: body.input.value.trim(), orderId: form.orderId, topic: form.topic }), { rerender: false });
        if (created) { route.form = null; open({ page: 'ticket', id: created.id }); }
      }, { icon: 'send-outline' })),
  );
}

/** Ticket chat for both sides. Admins get status, priority, templates and links. */
export async function ticket(route) {
  const admin = isAdmin();
  const base = admin ? '/admin/tickets/' : '/tickets/';
  const item = await get(base + route.id);
  refreshCounters();
  const body = field(t('message'), { multiline: true, maxlength: 2000, value: route.draft || '' });
  body.input.addEventListener('input', e => (route.draft = e.target.value));
  const update = change => run(() => put('/admin/tickets/' + item.id, change));
  return frag(
    panel(
      h('div', { class: 'strong' }, '#' + item.id + ' · ' + item.customer + ' · ' + label('topic_', item.topic)),
      h('div', { class: 'wrap' }, status(label('ticket_', item.status)), status(label('priority_', item.priority), item.priority === 'urgent')),
      item.orderId && chip(t('order') + ' #' + item.orderId, false, () => open({ page: 'order', id: item.orderId })),
      admin && frag(
        chip(t('customer'), false, () => open({ page: 'customers', id: item.userId })),
        section(t('status')),
        choices(TICKET_STATUSES, item.status, v => confirmSheet(label('ticket_', v), '', t('save'), () => update({ status: v }), 'solid'), 'ticket_'),
        section(t('priority') !== 'priority' ? t('priority') : 'Priority'),
        choices(PRIORITIES, item.priority, v => update({ priority: v }), 'priority_'),
        button(t('grantCompensation'), () => open({ page: 'compensations', userId: item.userId, ticketId: item.id, orderId: item.orderId }), { variant: 'light' }))),
    h('div', { class: 'stack' }, item.messages.map(m => {
      const fromShop = m.authorRole === 'admin';
      const mine = admin ? fromShop : !fromShop;
      return h('div', { class: 'bubble' + (mine ? ' mine' : '') },
        h('div', { class: 'strong' }, t(fromShop ? 'shopTeam' : 'customer')),
        h('div', { class: 'body pre' }, m.body),
        muted(dateLabel(m.at, true)));
    })),
    item.status !== 'closed' && panel(
      admin && h('div', { class: 'wrap' }, ['tpl_greeting', 'tpl_details', 'tpl_compensation', 'tpl_resolved'].map(k =>
        chip(t(k).slice(0, 28) + '…', false, () => { body.input.value = t(k); route.draft = t(k); }))),
      body,
      button(t('send'), async () => {
        const ok = await run(() => post(base + item.id + '/messages', { body: body.input.value.trim() }), { rerender: false });
        if (ok) { route.draft = ''; render(); }
      }, { icon: 'send-outline' })),
  );
}

// ---------------------------------------------------------------- returns

export const RETURN_STATUSES = ['created', 'reviewing', 'approved', 'rejected', 'awaitingItem', 'received', 'refunded', 'replaced'];

export function returnRow(r, page = 'return') {
  return h('button', { class: 'list-row', onclick: () => open({ page, id: r.id }) },
    productImage(r.image, 44, r.product),
    h('div', { class: 'grow' }, h('div', { class: 'strong' }, '#' + r.id + ' · ' + r.product + ' × ' + r.quantity),
      muted((page !== 'return' ? r.customer + ' · ' : '') + '#' + r.orderId + ' · ' + dateLabel(r.createdAt))),
    status(label('return_', r.status), r.status === 'rejected'));
}

export async function myReturns(route) {
  const rows = await get('/returns', { status: route.status || '' });
  return frag(
    title(t('myReturns')),
    filters(RETURN_STATUSES, route.status, v => { route.status = route.status === v ? null : v; render(); }, 'return_'),
    !rows.length ? empty('return-down-back-outline', t('emptyList')) : panel(rows.map(r => returnRow(r))),
  );
}

export async function requestReturn(route) {
  const o = await get('/orders/' + route.id);
  const line = o.lines.find(l => l.productId === route.productId);
  if (!line) throw new Error('orderMissing');
  let kind = 'refund';
  const quantity = field(t('quantity'), { value: '1', type: 'number', inputmode: 'numeric' });
  quantity.input.min = 1;
  quantity.input.max = line.returnable;
  const reason = field(t('returnReason'), { maxlength: 200 });
  const description = field(t('problemDescription'), { multiline: true, maxlength: 2000 });
  const kinds = h('div');
  const drawKinds = () => fill(kinds, h('div', { class: 'wrap' }, ['refund', 'replacement'].map(k =>
    chip(t(k === 'refund' ? 'returnRefund' : 'returnReplacement'), kind === k, () => { kind = k; drawKinds(); }))));
  drawKinds();
  return frag(
    title(t('requestReturn')),
    panel(
      h('div', { class: 'row' }, productImage(line.image, 52, line.name), h('div', { class: 'grow' }, strong(line.name), muted('#' + o.id + ' · ' + t('available') + ' ' + line.returnable))),
      kinds, quantity, reason, description,
      muted(t('refundPolicy')),
      button(t('requestReturn'), async () => {
        const created = await run(() => post('/returns', { orderId: o.id, productId: line.productId, quantity: Number(quantity.input.value),
          kind, reason: reason.input.value.trim(), description: description.input.value.trim() }), { rerender: false });
        if (created) root({ page: 'return', id: created.id });
      })),
  );
}

/** Return details. Admins also see the refund preview and the allowed actions. */
export async function returnDetail(route) {
  const admin = isAdmin();
  const r = await get((admin ? '/admin/returns/' : '/returns/') + route.id);
  let condition = 'sellable';
  const note = field(t('decisionNote'), { maxlength: 500 });
  const conditions = h('div');
  const drawConditions = () => fill(conditions, choices(['sellable', 'defective'], condition, v => { condition = v; drawConditions(); }));
  drawConditions();
  return frag(
    panel(
      h('div', { class: 'row' }, productImage(r.image, 56, r.product), h('div', { class: 'grow' }, h('h1', { class: 'title compact' }, r.product + ' × ' + r.quantity),
        muted(r.customer + ' · #' + r.orderId + ' · ' + t(r.kind === 'refund' ? 'returnRefund' : 'returnReplacement')))),
      status(label('return_', r.status), r.status === 'rejected'),
      r.reason && strong(r.reason),
      r.description && h('div', { class: 'body pre' }, r.description),
      r.decision && muted(r.decision),
      r.refundMoney !== null && frag(value(t('refundMoney'), money(r.refundMoney)), value(t('refundBonus'), money(r.refundBonus ?? 0)),
        value(t('reversedBonus'), money(r.reversedBonus ?? 0))),
      chip(t('order') + ' #' + r.orderId, false, () => open({ page: 'order', id: r.orderId }))),
    panel(section(t('history')),
      h('div', { class: 'timeline' }, r.events.map(e => h('div', { class: 'step done' }, h('span', { class: 'dot' }),
        h('div', null, strong(label('return_', e.status)), e.note && h('div', { class: 'body' }, e.note), muted(dateLabel(e.at, true))))))),
    admin && r.quote && panel(section(t('refundQuote') !== 'refundQuote' ? t('refundQuote') : t('refundMoney')),
      value(t('subtotal'), money(r.quote.lineGoods)), value(t('couponDiscount'), '−' + money(r.quote.coupon)),
      value(t('bonusesSpent'), money(r.quote.bonus)), value(t('refundMoney'), money(r.quote.money), true),
      value(t('reversedBonus'), money(r.quote.reversal))),
    admin && r.actions.length > 0 && panel(note, conditions,
      r.actions.map(a => button(label('act_', a), () => confirmSheet(label('act_', a), note.input.value, t('save'),
        () => run(() => post('/admin/returns/' + r.id + '/' + a, { note: note.input.value.trim(), condition })), a === 'reject' ? 'danger' : 'solid'),
      { variant: a === 'reject' ? 'danger' : 'solid' }))),
  );
}
