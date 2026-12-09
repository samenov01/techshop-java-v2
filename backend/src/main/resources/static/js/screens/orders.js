// Cart, checkout with a server-side quote, order history and order details (Orders.tsx, CustomerForms.tsx, AccountScreens.tsx Receipt).
import { get, post, put, del } from '../api.js';
import { t, money, dateLabel, parseMoney, tenge, localName, pct } from '../i18n.js';
import { h, fill, frag, icon, button, iconButton, chip, panel, section, title, muted, strong, productImage, field, empty, status,
  sale, sheet, confirmSheet, toast, searchBox } from '../ui.js';
import { shop, open, root, back, run, isAdmin, cityName, setCity, render, showError, refreshCounters } from '../shop.js';

const ADDRESS_KEYS = ['street', 'house', 'apartment', 'entrance', 'floor', 'note'];

export function formatAddress(a) {
  if (!a) return '';
  return [cityName(a.city), ...ADDRESS_KEYS.filter(k => a[k]).map(k => t(k) + ' ' + a[k])].join(', ');
}

/** Label/value row used in totals and savings. */
export const value = (label, amount, bold = false) => h('div', { class: 'spread' },
  h('span', { class: 'body' }, label), h('span', { class: bold ? 'price' : 'strong' }, amount));

/** City search with chips (CityPicker). */
export function cityPicker(current, onSelect) {
  const list = h('div', { class: 'wrap' });
  const draw = q => {
    const needle = q.trim().toLowerCase();
    const cities = Object.keys(shop.meta.cities).filter(c => !needle || shop.meta.cities[c].some(n => n.toLowerCase().includes(needle)));
    fill(list, ...cities.map(c => chip(cityName(c), c === current, () => onSelect(c))));
    if (!cities.length) list.append(muted(t('nothing')));
  };
  const search = searchBox(t('searchCity'), { oninput: e => draw(e.target.value) });
  draw('');
  return panel(search, list);
}

/** Address form (AddressEditor). Calls done(saved) after saving or going back. */
export function addressEditor(address, done) {
  const fields = { city: address?.city || shop.city };
  const inputs = Object.fromEntries(ADDRESS_KEYS.map(k => [k, field(t(k), { value: address?.[k] || '', maxlength: 300 })]));
  const cityButton = button(cityName(fields.city), () => {
    picker.hidden = !picker.hidden;
  }, { icon: 'location-outline', variant: 'light' });
  const picker = h('div', { hidden: true }, cityPicker(fields.city, c => {
    fields.city = c;
    cityButton.lastChild.textContent = cityName(c);
    picker.hidden = true;
  }));
  const { street, house, apartment, entrance, floor, note } = inputs;
  return panel(cityButton, picker, street, h('div', { class: 'fields' }, house, apartment), h('div', { class: 'fields' }, entrance, floor), note,
    button(t('save'), async () => {
      const body = { city: fields.city, ...Object.fromEntries(ADDRESS_KEYS.map(k => [k, inputs[k].input.value.trim()])) };
      const saved = await run(() => (address ? put('/addresses/' + address.id, body) : post('/addresses', body)), { rerender: false });
      if (saved) done(saved);
    }),
    button(t('back'), () => done(null), { variant: 'light' }));
}

// ---------------------------------------------------------------- cart

export async function cart() {
  const c = await get('/cart');
  if (!c.items.length) {
    return empty('bag-outline', t('emptyCart'), muted(t('cartHint')), button(t('openCatalog'), () => root({ page: 'catalog' })));
  }
  const setQuantity = (id, quantity) => run(() => (quantity > 0 ? put('/cart/' + id, { quantity }) : del('/cart/' + id)));
  return frag(
    title(t('cart')),
    c.items.map(item => {
      const discount = item.listPrice > item.unitPrice ? 100 - (100 * item.unitPrice) / item.listPrice : 0;
      return panel(
        h('button', { class: 'row', style: { textAlign: 'left' }, onclick: () => open({ page: 'product', id: item.productId }) },
          productImage(item.image, 65, item.name),
          h('div', { class: 'grow stack' }, strong(item.name),
            h('div', { class: 'wrap' }, h('span', { class: 'muted' }, money(item.unitPrice)),
              discount > 0 && h('span', { class: 'old-price' }, money(item.listPrice)), discount > 0 && sale('−' + pct(discount) + '%')))),
        item.quantity > item.stock && muted(t('stock')),
        h('div', { class: 'spread' },
          h('div', { class: 'qty' },
            iconButton(item.quantity === 1 ? t('remove') : t('less'), item.quantity === 1 ? 'trash-outline' : 'remove',
              () => setQuantity(item.productId, item.quantity - 1)),
            h('b', null, item.quantity),
            iconButton(t('more'), 'add', () => setQuantity(item.productId, item.quantity + 1), { disabled: item.quantity >= item.stock })),
          h('span', { class: 'price' }, money(item.unitPrice * item.quantity))));
    }),
    panel(
      c.autoDiscount > 0 && value(t('autoDiscount'), '−' + money(c.autoDiscount)),
      h('div', { class: 'spread' }, section(t('subtotal')), h('span', { class: 'price' }, money(c.goods))),
      button(t('checkout'), () => open({ page: shop.user ? 'checkout' : 'signIn', then: 'checkout' }), { icon: 'arrow-forward' }),
      button(t('clearCart'), () => confirmSheet(t('clearCart'), '', t('remove'), () => run(() => del('/cart'))), { variant: 'light' }),
      muted(t('demoInfo'))),
  );
}

// ---------------------------------------------------------------- checkout

const TENDERS = ['cash', 'cardDemo', 'installment', 'bonusPayment'];

export async function checkout(route) {
  const form = (route.form ||= { method: 'courier', tender: 'cash', code: '', spend: '', addressId: null, pick: false, edit: false });
  const [items, addresses] = await Promise.all([get('/cart'), get('/addresses')]);
  if (!items.items.length) return empty('bag-outline', t('emptyCart'), muted(t('cartHint')), button(t('openCatalog'), () => root({ page: 'catalog' })));
  const local = addresses.filter(a => a.city === shop.city);
  if (!local.some(a => a.id === form.addressId)) form.addressId = (local.find(a => a.main) || local[0])?.id ?? null;

  const input = () => ({
    code: form.code.trim(), city: shop.city, method: form.method, tender: form.tender,
    addressId: form.method === 'courier' ? form.addressId : null,
    spend: form.spend.trim() ? parseMoney(form.spend) : 0,
  });

  const root$ = h('div', { class: 'stack' });
  const summary = h('div', { class: 'stack' });
  const bonusBox = h('div', { class: 'stack' });
  const couponNote = h('div', { 'aria-live': 'polite' });
  let timer;
  const refreshQuote = () => { clearTimeout(timer); timer = setTimeout(drawQuote, 250); };

  async function drawQuote() {
    const data = input();
    if (Number.isNaN(data.spend)) { fill(bonusBox, h('div', { class: 'sale', role: 'alert' }, t('invalidAmount'))); fill(summary); return; }
    let base, q;
    try {
      base = await post('/quote', { ...data, spend: 0 });
      q = data.spend ? await post('/quote', data) : base;
    } catch (e) {
      const text = e.code && t(e.code) !== e.code ? t(e.code) : t('error');
      fill(bonusBox, base && limitInfo(base));
      fill(couponNote);
      fill(summary, h('div', { class: 'sale', role: 'alert' }, text));
      return;
    }
    const blocked = (form.method === 'courier' && (form.edit || !form.addressId))
      || (form.tender === 'bonusPayment' && (q.total !== 0 || !data.spend));
    fill(bonusBox, limitInfo(base));
    fill(couponNote, data.code && q.discount > 0 && status(t('couponUsed') + ' · −' + money(q.discount)));
    fill(summary,
      panel(
        value(t('goodsTotal'), money(q.goods)),
        q.autoDiscount > 0 && value(t('autoDiscount'), '−' + money(q.autoDiscount)),
        q.discount > 0 && value(t('couponUsed'), '−' + money(q.discount)),
        q.spend > 0 && value(t('spentBonus'), '−' + money(q.spend)),
        value(t('delivery'), q.fee ? money(q.fee) : t('free')),
        q.earn + q.gift > 0 && value(t('bonusesOnDelivery'), '+' + money(q.earn + q.gift)),
        h('div', { class: 'divider' }),
        value(t('due'), money(q.total), true),
        muted(t('eta') + ' · ' + dateLabel(q.eta)),
        button(t('checkout') + ' · ' + money(q.total), async e => {
          e.target.disabled = true;
          try {
            const order = await post('/orders', { checkout: data, signature: q.signature });
            await refreshCounters();
            toast(t('orderPlaced') !== 'orderPlaced' ? t('orderPlaced') : t('order') + ' #' + order.id);
            root({ page: 'order', id: order.id });
          } catch (err) {
            showError(err);
            e.target.disabled = false;
            if (err.code === 'quoteChanged') drawQuote();
          }
        }, { disabled: blocked, icon: 'checkmark' }),
      ),
    );
  }

  function limitInfo(base) {
    return frag(
      muted(t('availableBonus') + ' · ' + money(base.limit)),
      base.limit > 0 && chip(t('redeemMax') + ' · ' + money(base.limit), input().spend === base.limit, () => {
        form.spend = tenge(base.limit);
        draw();
      }));
  }

  function draw() {
    const coupon = field(t('coupon'), { value: form.code, autocomplete: 'off', oninput: e => { form.code = e.target.value.toUpperCase(); e.target.value = form.code; refreshQuote(); } });
    const spend = field(t('spend'), { value: form.spend, inputmode: 'decimal', oninput: e => { form.spend = e.target.value; refreshQuote(); } });
    fill(root$,
      title(t('checkoutTitle')),
      h('div', { class: 'field-wrap' }, h('span', { class: 'field-label' }, t('deliveryCity')),
        button(cityName(shop.city), () => { form.pick = !form.pick; draw(); }, { variant: 'light', icon: 'location-outline' })),
      form.pick && cityPicker(shop.city, c => { setCity(c); form.pick = false; form.addressId = null; render(); }),
      panel(
        section(t('delivery')),
        h('div', { class: 'wrap' }, ['courier', 'pickup'].map(k => chip(t(k), form.method === k, () => { form.method = k; draw(); }))),
        form.method === 'courier' && frag(
          local.map(a => { const c = chip(formatAddress(a), a.id === form.addressId, () => { form.addressId = a.id; draw(); }); c.classList.add('multiline'); return c; }),
          form.edit
            ? addressEditor(null, saved => { form.edit = false; if (saved) form.addressId = saved.id; render(); })
            : button(t('newAddress'), () => { form.edit = true; draw(); }, { variant: 'light', icon: 'add' })),
        form.method === 'pickup' && muted(t('pickupHint') !== 'pickupHint' ? t('pickupHint') : t('pickup') + ' · ' + cityName(shop.city)),
      ),
      panel(coupon, couponNote, spend, bonusBox),
      panel(
        section(t('paymentMethod')),
        h('div', { class: 'wrap' }, TENDERS.map(k => chip(t(k), form.tender === k, () => { form.tender = k; draw(); }))),
        muted(t('faqPay')),
      ),
      summary,
    );
    drawQuote();
  }
  draw();
  return root$;
}

// ---------------------------------------------------------------- orders

export async function orders() {
  const list = await get('/orders');
  return frag(
    title(t('orders')),
    !list.length && empty('receipt-outline', t('emptyOrders'), button(t('openCatalog'), () => root({ page: 'catalog' }))),
    list.map(o => orderRow(o)),
  );
}

export function orderRow(o, admin = false) {
  return h('button', { class: 'panel pressable', style: { textAlign: 'left', width: '100%' }, onclick: () => open({ page: 'order', id: o.id, admin }) },
    h('div', { class: 'spread' }, section(t('order') + ' #' + o.id), status(t(o.stage), o.stage === 'cancelled')),
    muted(dateLabel(o.createdAt, true) + (admin && o.buyer ? ' · ' + o.buyer : '')),
    muted(t(o.payment) + ' · ' + t(o.method) + ' · ' + cityName(o.city)),
    h('div', { class: 'spread' }, h('span', { class: 'price' }, money(o.total)), icon('chevron-forward', 19, 'var(--muted)')));
}

function reviewSheet(order, line) {
  sheet(close => {
    let rating = 5;
    const starsRow = h('div', { class: 'star-pick', role: 'radiogroup', 'aria-label': t('rating') });
    const drawStars = () => fill(starsRow, ...[1, 2, 3, 4, 5].map(n =>
      h('button', { type: 'button', 'aria-label': n + '/5', 'aria-checked': String(n === rating), role: 'radio', onclick: () => { rating = n; drawStars(); } },
        n <= rating ? '★' : '☆')));
    drawStars();
    const text = field(t('reviewText') !== 'reviewText' ? t('reviewText') : t('review'), { multiline: true, maxlength: 2000 });
    return frag(
      h('div', { class: 'section' }, t('leaveReview')), muted(line.name), starsRow, text,
      button(t('send'), async () => {
        if (!text.input.value.trim()) { toast(t('validation'), true); return; }
        const ok = await run(() => post('/orders/' + order.id + '/reviews', { productId: line.productId, rating, text: text.input.value.trim() }),
          { message: t('reviewSaved') !== 'reviewSaved' ? t('reviewSaved') : t('thanks') });
        if (ok) close();
      }),
      button(t('back'), close, { variant: 'light' }));
  });
}

const levelName = code => {
  const level = shop.meta.levels?.find(l => l.code === code);
  return level ? localName(level) : code ?? '—';
};

function savingsPanel(v) {
  if (!v) return null;
  const rows = [
    ['originalPrice', v.original], ['autoDiscount', v.automatic], ['couponDiscount', v.coupon], ['bonusesSpent', v.bonusSpent],
    ['deliveryCost', v.fee], ['actuallyPaid', v.paid], [v.purchaseBonusExpected ? 'bonusPurchaseExpected' : 'bonusPurchase', v.purchaseBonus],
    ['bonusReview', v.reviewBonus], ['bonusPromo', v.campaignBonus], ['bonusCompensation', v.compensationBonus],
    ['moneySaved', v.moneySaved], ['bonusesEarned', v.bonusEarned], ['potentialBenefit', v.potential],
  ];
  const r = shop.meta.rules;
  return panel(
    section(t('yourSavings')),
    rows.filter(([, n]) => n !== 0).map(([k, n]) => value(t(k), n === null || n === undefined ? t('noData') : money(n))),
    v.original === null && muted(t('oldOrderNote')),
    v.rate !== null && h('div', { class: 'body' }, t('rateFixed').replace('{rate}', v.rate).replace('{level}', levelName(v.level))),
    muted(t('bonusCaveat').replace('{min}', money(r.bonusMinimum)).replace('{cap}', money(r.bonusCap))));
}

export async function order(route) {
  const admin = isAdmin();
  const o = await get((admin ? '/admin/orders/' : '/orders/') + route.id);
  const mine = shop.user && o.userId === shop.user.id;
  const delivered = o.stage === 'delivered';
  const canCancel = o.stage === 'created' || o.stage === 'confirmed';
  const at = o.route.indexOf(o.stage);
  const next = o.stage !== 'cancelled' && !delivered ? o.route[at + 1] : null;
  const reached = new Map(o.history.map(x => [x.stage, x.at]));
  const base = admin ? '/admin/orders/' : '/orders/';

  return frag(
    panel(
      title(t('order') + ' #' + o.id),
      muted(dateLabel(o.createdAt, true) + (admin ? ' · ' + o.buyer : '')),
      h('div', { class: 'wrap' }, status(t(o.stage), o.stage === 'cancelled'), status(t(o.payment), o.payment === 'unpaid'), t(o.status) !== t(o.stage) && status(t(o.status))),
      h('div', { class: 'body' }, t(o.method) + ' · ' + (o.address ? formatAddress(o.address) : cityName(o.city))),
      muted(t('eta') + ' · ' + dateLabel(o.eta))),
    panel(
      o.lines.map(l => h('div', { class: 'line-item' },
        h('button', { class: 'row', style: { textAlign: 'left' }, onclick: () => open({ page: 'product', id: l.productId }) },
          productImage(l.image, 52, l.name),
          h('div', { class: 'grow' }, strong(l.name), muted(l.quantity + ' × ' + money(l.unitPrice))),
          h('span', { class: 'strong' }, money(l.quantity * l.unitPrice))),
        delivered && mine && h('div', { class: 'wrap' },
          l.returnable > 0 && chip(t('requestReturn'), false, () => open({ page: 'requestReturn', id: o.id, productId: l.productId })),
          !l.reviewed && chip(t('leaveReview'), false, () => reviewSheet(o, l))))),
      h('div', { class: 'divider' }),
      value(t('goodsTotal'), money(o.goods)),
      o.couponDiscount > 0 && value(t('couponUsed'), '−' + money(o.couponDiscount)),
      o.spent > 0 && value(t('spentBonus'), '−' + money(o.spent)),
      value(t('delivery'), o.fee ? money(o.fee) : t('free')),
      value(t('due'), money(o.total), true),
      muted([t(o.tender), o.couponCode].filter(Boolean).join(' · '))),
    panel(
      section(t('history')),
      h('div', { class: 'timeline' }, (o.stage === 'cancelled' ? o.history.map(x => x.stage) : o.route).map(stage =>
        h('div', { class: 'step' + (reached.has(stage) ? ' done' : '') }, h('span', { class: 'dot' }),
          h('div', null, strong(t(stage)), reached.has(stage) && muted(dateLabel(reached.get(stage), true))))))),
    savingsPanel(o.savings),
    o.payment === 'unpaid' && o.stage !== 'cancelled' && (mine || admin) && panel(
      button(t('demoPay'), () => run(() => post(base + o.id + '/pay'), { message: t('paid') }), { icon: 'card-outline' }),
      muted(t('demoInfo'))),
    admin && next && button(t('advanceTo') + ' · ' + t(next), () => run(() => post('/admin/orders/' + o.id + '/advance', { expected: o.stage }))),
    canCancel && (mine || admin) && button(t('cancelOrder'), () => confirmSheet(t('cancelOrder'), t('cancelPrompt'), t('confirmCancel'),
      () => run(() => post(base + o.id + '/cancel', { expected: o.stage }))), { variant: 'danger' }),
    mine && button(t('support'), () => open({ page: 'support', orderId: o.id }), { variant: 'light', icon: 'help-circle-outline' }),
  );
}
