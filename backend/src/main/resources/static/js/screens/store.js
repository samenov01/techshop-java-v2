// Storefront screens: home, catalog with server-side search/filters/sorting, product page,
// favorites, city picker, comparison and the PC build compatibility checker.
import { get, post } from '../api.js';
import { t, money, language, description, dateLabel, parseMoney, pct } from '../i18n.js';
import { h, fill, frag, icon, button, iconButton, chip, panel, section, muted, strong, productImage, field, empty, stars, status,
  sale, sheet, confirmSheet, toast, searchBox } from '../ui.js';
import { shop, open, root, back, run, cityName, categoryName, setCity, render } from '../shop.js';
import { specDefs, specDef, formatSpec, compareGroup, specNumber } from '../specs.js';
import { checkBuild } from '../compatibility.js';

const CATEGORY_ICONS = ['laptop-outline', 'laptop-outline', 'server-outline', 'hardware-chip-outline', 'desktop-outline', 'layers-outline',
  'hardware-chip-outline', 'keypad-outline', 'headset-outline', 'mic-outline', 'tablet-landscape-outline'];
const COLLECTIONS = ['popular', 'newItems', 'bestSellers', 'specials', 'deals', 'recommended'];

const offerLine = p => [p.offerTitle, p.offerEnds && dateLabel(p.offerEnds)].filter(Boolean).join(' · ');

export async function addToCart(id) {
  await run(() => post('/cart', { productId: id, quantity: 1 }), { message: t('addedToCart') === 'addedToCart' ? t('add') + ' ✓' : t('addedToCart') });
}
export const toggleFavorite = id => run(() => post('/favorites/' + id));

function productCard(p) {
  return h('button', { class: 'card pressable', onclick: () => open({ page: 'product', id: p.id }) },
    productImage(p.image, 110, p.name), h('div', { class: 'strong clamp2 name' }, p.name),
    h('div', { class: 'prices' },
      p.discount > 0 && h('div', { class: 'row', style: { gap: '6px' } }, h('span', { class: 'old-price' }, money(p.price)), sale('−' + pct(p.discount) + '%')),
      h('div', { class: 'price' }, money(p.salePrice))));
}

// ---------------------------------------------------------------- home

export async function home() {
  const [specials, ...lists] = await Promise.all([get('/catalog/products', { collection: 'specials' }),
    ...COLLECTIONS.map(c => get('/catalog/products', { collection: c }))]);
  const banners = specials.filter((p, i, all) => all.findIndex(x => x.offerId === p.offerId) === i).slice(0, 5);
  const search = h('input', { type: 'search', placeholder: t('search'), 'aria-label': t('search'), enterkeyhint: 'search' });
  const go = () => open({ page: 'catalog', query: search.value });
  search.addEventListener('keydown', e => e.key === 'Enter' && go());
  const rules = shop.meta.rules;
  return frag(
    h('div', { class: 'spread' },
      h('button', { class: 'row tap', 'aria-label': t('city') + ': ' + cityName(shop.city), onclick: () => open({ page: 'chooseCity' }) }, icon('location-outline'), h('span', { class: 'strong' }, cityName(shop.city)), icon('chevron-down', 16)),
      h('div', { class: 'row' },
        iconButton(t('compatibility'), 'hardware-chip-outline', () => open({ page: 'compatibility' })),
        iconButton(t('favorites'), 'heart-outline', () => open({ page: 'favorites' })))),
    h('div', { class: 'search' }, icon('search-outline', 22, 'var(--muted)'), search),
    h('div', { class: 'rail' },
      banners.map((p, i) => h('button', { class: 'banner pressable', style: { background: i % 2 ? '#313958' : 'var(--deep)' },
        onclick: () => open({ page: 'catalog', offerId: p.offerId, title: p.offerTitle }) },
        h('div', { class: 'grow' }, h('div', { class: 'eyebrow' }, t('specials')), h('div', { class: 'banner-head' }, p.offerTitle),
          h('div', { class: 'banner-link' }, t('openCatalog') + ' →')),
        h('div', { class: 'banner-photo' }, productImage(p.image, 99, p.name)))),
      h('button', { class: 'banner pressable', style: { background: '#523b35' }, onclick: () => open({ page: 'catalog', collection: 'deals' }) },
        h('div', { class: 'grow' }, h('div', { class: 'eyebrow' }, 'TechShop'), h('div', { class: 'banner-head' }, t('deals')),
          h('div', { class: 'banner-link' }, t('openCatalog') + ' →')),
        icon('pricetags-outline', 54, 'var(--lime)'))),
    section(t('catalog')),
    h('div', { class: 'rail' }, shop.meta.categories.map((c, i) => h('button', { class: 'category pressable', onclick: () => open({ page: 'catalog', category: c.code }) },
      icon(CATEGORY_ICONS[i] || 'cube-outline'), h('span', { class: 'strong' }, categoryName(c.code))))),
    h('button', { class: 'wallet pressable', onclick: () => open({ page: shop.user ? 'loyalty' : 'signIn' }) },
      icon('wallet-outline'),
      h('div', { class: 'grow' }, strong(t('loyalty')),
        muted(shop.user ? money(shop.summary?.balance ?? 0) : rules.bonusRate + '% · ' + t('purchaseBonus'))),
      icon('chevron-forward')),
    COLLECTIONS.map((key, i) => h('div', { class: 'stack' },
      h('button', { class: 'spread tap', onclick: () => open({ page: 'catalog', collection: key }) }, section(t(key)), icon('arrow-forward')),
      !lists[i].length && muted(t('emptyList')),
      h('div', { class: 'rail' }, lists[i].slice(0, 6).map(productCard)))),
  );
}

// ---------------------------------------------------------------- catalog

const SORTS = [['default', 'sortDefault'], ['popular', 'popular'], ['priceAsc', 'sortLow'], ['priceDesc', 'sortHigh'], ['rating', 'sortRating']];
const blankFilters = () => ({ min: '', max: '', sort: 'default', brand: '', sub: '', specs: {}, stock: false, sale: false });

export async function catalog(route) {
  route.filters ||= blankFilters();
  route.category ||= 'all';
  route.query ??= '';
  const f = route.filters;
  const favoritesPage = route.page === 'favorites';
  const query = { q: route.query, category: route.category === 'all' ? '' : route.category, brand: f.brand, subcategory: f.sub,
    minPrice: f.min ? parseMoney(f.min) : '', maxPrice: f.max ? parseMoney(f.max) : '', inStock: f.stock, sale: f.sale,
    offerId: route.offerId, collection: route.collection, sort: f.sort === 'default' ? '' : f.sort };
  for (const [k, v] of Object.entries(f.specs)) if (v) query['spec.' + k] = v;
  let products = await get('/catalog/products', query);
  if (favoritesPage) products = products.filter(p => shop.favorites.has(p.id));
  const filtered = JSON.stringify(f) !== JSON.stringify(blankFilters());
  const featured = route.page === 'catalog' && !route.collection && !route.offerId && !route.query && route.category === 'all' && !filtered
    ? products.find(p => p.discount > 0 && p.stock > 0) : null;

  const search = h('input', { type: 'search', placeholder: t('searchShort'), 'aria-label': t('searchShort'), value: route.query, enterkeyhint: 'search' });
  let timer;
  search.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(() => { route.query = search.value; render().then(() => focusEnd()); }, 350); });
  const focusEnd = () => { const el = document.querySelector('.content .search input'); if (el) { el.focus(); el.setSelectionRange(el.value.length, el.value.length); } };

  return frag(
    h('div', { class: 'row' },
      h('div', { class: 'search grow' }, icon('search-outline', 19, 'var(--muted)'), search),
      iconButton(t('filters'), 'options-outline', () => filterSheet(route, products), { filled: filtered })),
    !favoritesPage && h('div', { class: 'rail', style: { gap: '8px' } }, ['all', ...shop.meta.categories.map(c => c.code)].map(code =>
      chip(code === 'all' ? t('all') : categoryName(code), route.category === code, () => { route.category = code; f.sub = ''; f.specs = {}; render(); }))),
    featured && h('button', { class: 'hero pressable', onclick: () => open({ page: 'product', id: featured.id }) },
      h('div', { class: 'grow' }, h('div', { class: 'eyebrow' }, t('featured')), h('div', { style: { fontSize: '22px', fontWeight: 800, margin: '6px 0', lineHeight: '27px' } }, featured.name),
        h('div', { class: 'wrap' }, h('span', { style: { fontSize: '20px', fontWeight: 800 } }, money(featured.salePrice)), sale('−' + pct(featured.discount) + '%'))),
      h('div', { class: 'img-frame', style: { borderRadius: '16px', padding: '7px' } }, productImage(featured.image, 99, featured.name))),
    products.length > 0 && h('div', { class: 'spread' }, section(route.title || (route.collection ? t(route.collection) : favoritesPage ? t('allProducts')
      : route.category !== 'all' ? categoryName(route.category) : t('allProducts'))), muted(String(products.length))),
    !products.length && (favoritesPage
      ? empty('heart-outline', t('favoritesEmpty'), muted(t('favoritesHint')), button(t('openCatalog'), () => root({ page: 'catalog' })))
      : empty('search-outline', t('nothing'), muted(t('nothingHint')), (route.query || filtered) && button(t('resetSearch'), () => { route.query = ''; route.filters = blankFilters(); render(); }, { variant: 'light' }))),
    h('div', { class: 'grid' }, products.map(tile)),
  );
}

function tile(p) {
  const fav = shop.favorites.has(p.id), compared = shop.compare.includes(p.id);
  return h('div', { class: 'tile' },
    h('button', { class: 'stack', style: { gap: 'var(--s2)', textAlign: 'left' }, onclick: () => open({ page: 'product', id: p.id }) },
      h('div', { class: 'img-frame', style: { position: 'relative' } }, p.image ? h('img', { src: p.image, alt: p.name, loading: 'lazy' }) : icon('cube-outline', 50),
        p.discount > 0 && h('span', { class: 'sale', style: { position: 'absolute', left: 'var(--s2)', top: 'var(--s2)' } }, '−' + pct(p.discount) + '%')),
      h('div', { class: 'muted clamp2', style: { WebkitLineClamp: 1 } }, p.name.startsWith(p.brand) ? categoryName(p.category) : p.brand + ' · ' + categoryName(p.category)),
      h('div', { class: 'strong clamp2' }, p.name),
      p.reviewCount > 0 && h('div', { class: 'muted' }, '★ ' + pct(p.rating) + ' · ' + p.reviewCount)),
    p.offerTitle && muted(offerLine(p)),
    h('button', { class: 'tile-fav', 'aria-label': t('favorites'), onclick: () => toggleFavorite(p.id) }, icon(fav ? 'heart' : 'heart-outline', 18, fav ? 'var(--sale)' : undefined)),
    h('div', { style: { marginTop: 'auto' } },
      p.discount > 0 && h('div', { class: 'old-price' }, money(p.price)),
      h('div', { class: 'price' }, money(p.salePrice)),
      !p.stock && muted(t('soldOut'))),
    h('div', { class: 'tile-actions' },
      iconButton(t(compared ? 'inCompare' : 'addToCompare'), 'git-compare-outline', () => compare(p), { filled: compared }),
      p.stock > 0 && h('button', { type: 'button', class: 'button', 'aria-label': t('add') + ': ' + p.name, onclick: () => addToCart(p.id) }, icon('bag-add-outline', 20))),
  );
}

async function compare(p) {
  if (shop.compare.length && !shop.compare.includes(p.id)) {
    const first = await get('/catalog/products/' + shop.compare[0]).catch(() => null);
    if (first && compareGroup(first.product.category) !== compareGroup(p.category)) {
      confirmSheet(t('compareCategory'), t('compareReplace'), t('confirm'), () => run(() => post('/compare/' + p.id, {}, { replace: true })), 'solid');
      return;
    }
  }
  run(() => post('/compare/' + p.id));
}

function filterSheet(route, products) {
  const draft = structuredClone(route.filters);
  const category = route.category;
  const brands = shop.meta.brands;
  const pool = products;
  sheet(close => {
    const body = h('div', { class: 'block' });
    const draw = () => {
      const min = field(t('from'), { value: draft.min, inputmode: 'decimal', oninput: e => (draft.min = e.target.value) });
      const max = field(t('to'), { value: draft.max, inputmode: 'decimal', oninput: e => (draft.max = e.target.value) });
      const error = h('div', { class: 'body', role: 'alert' });
      fill(body, 
        h('div', { class: 'spread' }, h('div', { class: 'section' }, t('filters')), iconButton(t('close'), 'close', close)),
        section(t('brand')),
        h('div', { class: 'wrap' }, brands.map(b => chip(b, draft.brand === b, () => { draft.brand = draft.brand === b ? '' : b; draw(); }))),
        category !== 'all' && (specDefs[category] || []).filter(d => d.filter).map(d => {
          const values = [...new Set(pool.map(p => p.specs[d.key]).filter(Boolean))];
          return values.length > 0 && h('div', { class: 'stack' }, strong(t('spec_' + d.key)),
            h('div', { class: 'wrap' }, values.map(v => chip(formatSpec(d, v, language()), draft.specs[d.key] === v,
              () => { draft.specs[d.key] = draft.specs[d.key] === v ? '' : v; draw(); }))));
        }),
        section(t('subcategory')),
        h('div', { class: 'wrap' }, [...new Set(pool.map(p => p.subcategory).filter(Boolean))].map(s =>
          chip(t(s), draft.sub === s, () => { draft.sub = draft.sub === s ? '' : s; draw(); }))),
                section(t('availability')),
        h('div', { class: 'wrap' },
          chip(t('inStock'), draft.stock, () => { draft.stock = !draft.stock; draw(); }),
          chip(t('deals'), draft.sale, () => { draft.sale = !draft.sale; draw(); })),
        section(t('price')),
        h('div', { class: 'fields' }, min, max), error,
        section(t('sort')),
        h('div', { class: 'wrap' }, SORTS.map(([key, label]) => chip(t(label), draft.sort === key, () => { draft.sort = key; draw(); }))),
        button(t('apply'), () => {
          const lo = draft.min.trim() ? parseMoney(draft.min) : 0, hi = draft.max.trim() ? parseMoney(draft.max) : Infinity;
          if (Number.isNaN(lo) || Number.isNaN(hi) || hi < lo) { error.textContent = t('invalidRange'); return; }
          route.filters = draft; close(); render();
        }),
        button(t('reset'), () => { route.filters = blankFilters(); close(); render(); }, { variant: 'light' }),
      );
    };
    draw();
    return body;
  });
}

// ---------------------------------------------------------------- product

export async function product(route) {
  const [detail, recs] = await Promise.all([get('/catalog/products/' + route.id), get('/catalog/products/' + route.id + '/recommendations')]);
  const p = detail.product;
  const cart = await get('/cart');
  const inCart = cart.items.find(i => i.productId === p.id)?.quantity ?? 0;
  const eligible = shop.user && !shop.user.role.includes('admin') ? (await get('/orders')).find(o => o.stage === 'delivered'
    && o.lines.some(l => l.productId === p.id && !l.reviewed)) : null;
  const compared = shop.compare.includes(p.id);
  const fav = shop.favorites.has(p.id);
  const reviewBox = h('div', { class: 'stack' });
  const writeReview = () => {
    let rating = 5;
    const text = field(t('reviewPlaceholder'), { multiline: true, maxlength: 2000 });
    const starRow = h('div', { class: 'wrap star-pick' });
    const drawStars = () => fill(starRow, ...[1, 2, 3, 4, 5].map(n => h('button', { 'aria-label': t('rating') + ' ' + n, onclick: () => { rating = n; drawStars(); } }, n <= rating ? '★' : '☆')));
    drawStars();
    fill(reviewBox, panel(starRow, text, button(t('publish'), async () => {
      if (await run(() => post('/orders/' + eligible.id + '/reviews', { productId: p.id, rating, text: text.input.value }), { message: t('saved') })) {}
    })));
  };
  if (eligible) reviewBox.append(button(t('leaveReview') + ' · +' + money(shop.meta.rules.reviewBonus), writeReview, { variant: 'light', icon: 'chatbox-outline' }));
  else reviewBox.append(muted(t('reviewEligibility')));

  const specRows = Object.entries(p.specs).map(([k, v]) => h('div', { class: 'spread' }, h('span', { class: 'muted' }, t('spec_' + k)),
    h('span', { class: 'strong', style: { textAlign: 'right' } }, formatSpec(specDef(p.category, k), v, language()))));
  return frag(
    h('div', { class: 'img-frame', style: { borderRadius: '23px', padding: '20px', width: '100%' } }, productImage(p.image, Math.min(innerWidth - 80, 320), p.name)),
    h('div', { class: 'stack' },
      muted(p.brand + ' · ' + categoryName(p.category)),
      h('h1', { class: 'title' }, p.name),
      h('div', { class: 'wrap' }, h('span', { class: 'price' }, money(p.salePrice)), p.discount > 0 && h('span', { class: 'old-price' }, money(p.price)),
        p.discount > 0 && sale('−' + pct(p.discount) + '%')),
      muted(p.stock ? `${t('inStock')} · ${p.stock} ${t('units')}` : t('soldOut'))),
    button(inCart ? `${t('add')} · ${inCart}` : t('add'), () => addToCart(p.id), { icon: 'bag-add-outline', disabled: inCart >= p.stock }),
    button(t('favorites'), () => toggleFavorite(p.id), { variant: 'light', icon: fav ? 'heart' : 'heart-outline' }),
    p.offerTitle && h('div', null, status(offerLine(p))),
    h('div', { class: 'body pre' }, description(p)),
    panel(
      section(t('specifications')),
      p.sku && h('div', { class: 'spread' }, h('span', { class: 'muted' }, t('sku')), h('span', { class: 'strong' }, p.sku)),
      p.model && h('div', { class: 'spread' }, h('span', { class: 'muted' }, t('model')), h('span', { class: 'strong' }, p.model)),
      h('div', { class: 'spread' }, h('span', { class: 'muted' }, t('warranty')), h('span', { class: 'strong' }, p.warrantyMonths === 1200 ? t('lifetime') : p.warrantyMonths + ' ' + t('months'))),
      specRows,
      button(t(compared ? 'inCompare' : 'addToCompare'), () => compare(p), { icon: 'git-compare-outline', variant: 'light' }),
      shop.compare.length > 0 && button(t('compare') + ' · ' + shop.compare.length, () => open({ page: 'compare' }), { variant: 'light' }),
      !p.stock && button(t(detail.stockAlert ? 'notifyInStockOn' : 'notifyInStock'),
        () => shop.user ? run(() => post('/products/' + p.id + '/stock-alert')) : open({ page: 'signIn' }), { variant: 'light', icon: 'notifications-outline' })),
    h('div', { class: 'spread' }, section(t('reviews')), detail.reviews.length > 0 && strong('★ ' + pct(p.rating) + ' · ' + detail.reviews.length)),
    !detail.reviews.length && muted(t('noReviews')),
    reviewBox,
    detail.reviews.map(r => panel(
      h('div', { class: 'spread' }, h('span', { class: 'strong grow' }, r.author || t('buyer')), stars(r.rating)),
      h('div', { class: 'body pre' }, r.body),
      r.reply && h('div', { class: 'stack', style: { background: 'var(--sage)', borderRadius: '14px', padding: '11px', gap: '4px' } },
        strong(t('officialReply')), h('div', { class: 'body pre' }, r.reply), muted(dateLabel(r.replyAt, true))),
      h('div', { class: 'wrap' }, r.verified && status(t('verifiedPurchase') === 'verifiedPurchase' ? '✓' : t('verifiedPurchase')), muted(dateLabel(r.createdAt))))),
    Object.entries(recs).map(([key, list]) => list.length > 0 && h('div', { class: 'stack' },
      section(t(key === 'deals' ? 'bestDeals' : key)), h('div', { class: 'rail' }, list.map(productCard)))),
  );
}

// ---------------------------------------------------------------- city picker

export async function chooseCity() {
  const list = h('div', { class: 'panel', style: { gap: 0 } });
  const input = searchBox(t('searchCity'));
  const draw = () => {
    const q = input.input.value.trim().toLowerCase();
    fill(list, ...Object.entries(shop.meta.cities).filter(([, names]) => names.some(n => n.toLowerCase().includes(q)))
      .map(([city]) => h('button', { class: 'list-row', onclick: () => { setCity(city); back(); } },
        icon('location-outline'), h('span', { class: 'grow strong' }, cityName(city)), city === shop.city && icon('checkmark'))));
  };
  input.input.addEventListener('input', draw);
  draw();
  return frag(input, list);
}

// ---------------------------------------------------------------- comparison

function compareRows(products, onlyDifferences) {
  const rows = [];
  const push = (key, values, better) => {
    const differs = new Set(values.map(v => JSON.stringify(v))).size > 1;
    let best = [];
    if (better && differs && values.every(v => typeof v === 'number')) {
      const target = better === 'higher' ? Math.max(...values) : Math.min(...values);
      best = values.flatMap((v, i) => (v === target ? [i] : []));
    }
    if (!onlyDifferences || differs) rows.push({ key, values, best });
  };
  push('price', products.map(p => p.salePrice), 'lower');
  push('rating', products.map(p => (p.reviewCount ? p.rating : null)), 'higher');
  push('stockShort', products.map(p => p.stock), 'higher');
  push('warranty', products.map(p => p.warrantyMonths), 'higher');
  const defs = specDefs[products[0].category] || [];
  const keys = [...new Set([...defs.map(d => d.key), ...products.flatMap(p => Object.keys(p.specs))])];
  for (const key of keys) {
    const def = defs.find(d => d.key === key);
    const values = products.map(p => (p.specs[key] === undefined ? null : def?.unit ? specNumber(p.specs, key) ?? p.specs[key] : p.specs[key]));
    if (values.every(v => v === null)) continue;
    push('spec:' + key, values, def?.better);
  }
  return rows;
}

export async function compareScreen(route) {
  const items = (await get('/catalog/products')).filter(p => shop.compare.includes(p.id))
    .sort((a, b) => shop.compare.indexOf(a.id) - shop.compare.indexOf(b.id));
  if (!items.length) return empty('git-compare-outline', t('compareEmptyTitle'), muted(t('compareEmpty')), button(t('openCatalog'), () => root({ page: 'catalog' })));
  const cell = (row, p, i) => {
    const v = row.values[i];
    if (v === null || v === undefined) return '—';
    if (row.key === 'price') return money(v);
    if (row.key === 'warranty') return v === 1200 ? t('lifetime') : v + ' ' + t('months');
    if (row.key.startsWith('spec:')) return formatSpec(specDef(p.category, row.key.slice(5)), p.specs[row.key.slice(5)], language());
    return String(v);
  };
  const rows = compareRows(items, !!route.diff);
  return frag(
    h('div', { class: 'wrap' }, chip(t('onlyDifferences'), !!route.diff, () => { route.diff = !route.diff; render(); })),
    h('div', { class: 'scroll-x panel' }, h('table', { class: 'data' },
      h('thead', null, h('tr', null, h('th', null, ''), items.map(p => h('th', { class: 'product-col' },
        h('button', { class: 'stack', style: { gap: 'var(--s2)', textAlign: 'left' }, onclick: () => open({ page: 'product', id: p.id }) }, productImage(p.image, 70, p.name), h('span', { class: 'strong' }, p.name)))))),
      h('tbody', null, rows.map(row => h('tr', null, h('th', null, t(row.key.replace('spec:', 'spec_')).replace(/, ₸$/, '')),
        items.map((p, i) => h('td', { class: row.best.includes(i) ? 'best' : '' }, cell(row, p, i))))),
        h('tr', null, h('td', null, ''), items.map(p => h('td', null, h('div', { class: 'tile-actions' },
          iconButton(t('remove') + ': ' + p.name, 'close', () => run(() => post('/compare/' + p.id))),
          p.stock > 0 && h('button', { type: 'button', class: 'button', 'aria-label': t('add') + ': ' + p.name, onclick: () => addToCart(p.id) }, icon('bag-add-outline', 20))))))))),
    button(t('clearCompare'), () => confirmSheet(t('clearCompare'), '', t('confirm'), () => run(() => import('../api.js').then(m => m.del('/compare')))), { variant: 'danger' }),
  );
}

// ---------------------------------------------------------------- compatibility

export async function compatibility(route) {
  route.build ||= {};
  const parts = (await get('/catalog/products')).filter(p => ['motherboards', 'ram', 'gpus', 'ssd', 'laptops', 'macbooks'].includes(p.category));
  const items = parts.filter(p => route.build[p.id] > 0).map(p => ({ product: p, quantity: route.build[p.id], specs: p.specs }));
  const result = checkBuild(items);
  const change = (id, d) => { route.build[id] = Math.max(0, (route.build[id] || 0) + d); render(); };
  return frag(
    h('div', { class: 'body' }, t('compatibilityHint')),
    panel(
      h('div', { class: 'section' }, t(result.verdict)),
      result.checks.map(c => h('div', { class: 'row', style: { alignItems: 'flex-start' } },
        h('b', { style: { color: c.status === 'fail' ? 'var(--sale)' : c.status === 'ok' ? 'var(--leaf)' : 'var(--muted)' } }, c.status === 'ok' ? '✓' : c.status === 'fail' ? '×' : '?'),
        h('span', null, t('check_' + c.code).replace(/\{(\w+)\}/g, (_, k) => String(c.params[k] ?? '—'))))),
      button(t('addAllToCart'), async () => {
        for (const it of items) await post('/cart', { productId: it.product.id, quantity: it.quantity }).catch(() => {});
        await run(async () => {}, { rerender: false });
        root({ page: 'cart' });
      }, { disabled: !items.length || result.verdict === 'incompatible', icon: 'bag-add-outline' })),
    panel(parts.map(p => h('div', { class: 'line-item' },
      h('div', { class: 'row' }, productImage(p.image, 52, p.name), h('div', { class: 'grow' }, strong(p.name), muted(categoryName(p.category)))),
      h('div', { class: 'spread' }, h('span', { class: 'strong' }, money(p.salePrice)),
        h('div', { class: 'qty' }, iconButton(t('less'), 'remove', () => change(p.id, -1), { disabled: !route.build[p.id] }),
          h('b', null, route.build[p.id] || 0), iconButton(t('more'), 'add', () => change(p.id, 1), { disabled: (route.build[p.id] || 0) >= p.stock, filled: true })))))),
  );
}
