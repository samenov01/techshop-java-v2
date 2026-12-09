// Storefront screens: home, catalog with server-side search/filters/sorting, product page and favorites.
import { get, post } from '../api.js';
import { t, money, language, description, dateLabel, parseMoney, pct } from '../i18n.js';
import { h, fill, frag, icon, button, iconButton, chip, panel, section, muted, strong, productImage, field, empty, stars,
  sale, sheet } from '../ui.js';
import { shop, open, root, run, categoryName, render } from '../shop.js';
import { specDefs, specDef, formatSpec } from '../specs.js';

const CATEGORY_ICONS = ['laptop-outline', 'laptop-outline', 'server-outline', 'hardware-chip-outline', 'desktop-outline', 'layers-outline',
  'hardware-chip-outline', 'keypad-outline', 'headset-outline', 'mic-outline', 'tablet-landscape-outline'];
const RAILS = ['popular', 'deals'];

export async function addToCart(id) {
  await run(() => post('/cart', { productId: id, quantity: 1 }), { message: t('addedToCart') });
}
export const toggleFavorite = id => run(() => post('/favorites/' + id));

const discountBadge = p => p.discount > 0 && sale('−' + pct(p.discount) + '%');

function productCard(p) {
  return h('button', { class: 'card pressable', onclick: () => open({ page: 'product', id: p.id }) },
    productImage(p.image, 110, p.name), h('div', { class: 'strong clamp2 name' }, p.name),
    h('div', { class: 'prices' },
      p.discount > 0 && h('div', { class: 'row', style: { gap: '6px' } }, h('span', { class: 'old-price' }, money(p.price)), discountBadge(p)),
      h('div', { class: 'price' }, money(p.salePrice))));
}

/** Section heading with a trailing "See all" link, as in the App Store. */
const railHeader = (text, onclick) => h('div', { class: 'spread' }, section(text),
  h('button', { class: 'link tap', onclick }, t('seeAll')));

// ---------------------------------------------------------------- home

export async function home() {
  const [specials, ...lists] = await Promise.all([get('/catalog/products', { collection: 'specials' }),
    ...RAILS.map(c => get('/catalog/products', { collection: c }))]);
  const banners = specials.filter((p, i, all) => all.findIndex(x => x.offerId === p.offerId) === i).slice(0, 4);
  const search = h('input', { type: 'search', placeholder: t('search'), 'aria-label': t('search'), enterkeyhint: 'search' });
  search.addEventListener('keydown', e => e.key === 'Enter' && open({ page: 'catalog', query: search.value }));
  return frag(
    h('div', { class: 'search' }, icon('search-outline', 20, 'var(--muted)'), search),
    banners.length > 0 && h('div', { class: 'rail' },
      banners.map((p, i) => h('button', { class: 'banner pressable', style: { background: i % 2 ? '#313958' : '#1f3d2d' },
        onclick: () => open({ page: 'catalog', offerId: p.offerId, title: p.offerTitle }) },
        h('div', { class: 'grow' }, h('div', { class: 'banner-head' }, p.offerTitle), h('div', { class: 'banner-link' }, t('openCatalog'))),
        h('div', { class: 'banner-photo' }, productImage(p.image, 96, p.name))))),
    section(t('categories')),
    h('div', { class: 'rail' }, shop.meta.categories.map((c, i) => h('button', { class: 'category pressable', onclick: () => open({ page: 'catalog', category: c.code }) },
      icon(CATEGORY_ICONS[i] || 'cube-outline'), h('span', { class: 'strong' }, categoryName(c.code))))),
    RAILS.map((key, i) => lists[i].length > 0 && h('div', { class: 'stack' },
      railHeader(t(key), () => open({ page: 'catalog', collection: key })),
      h('div', { class: 'rail' }, lists[i].slice(0, 8).map(productCard)))),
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

  const search = h('input', { type: 'search', placeholder: t('searchShort'), 'aria-label': t('searchShort'), value: route.query, enterkeyhint: 'search' });
  let timer;
  search.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(() => { route.query = search.value; render().then(() => focusEnd()); }, 350); });
  const focusEnd = () => { const el = document.querySelector('.content .search input'); if (el) { el.focus(); el.setSelectionRange(el.value.length, el.value.length); } };

  const nothingSaved = favoritesPage && !shop.favorites.size;
  return frag(
    !nothingSaved && h('div', { class: 'row' },
      h('div', { class: 'search grow' }, icon('search-outline', 19, 'var(--muted)'), search),
      iconButton(t('filters'), 'options-outline', () => filterSheet(route, products), { filled: filtered })),
    !favoritesPage && h('div', { class: 'rail', style: { gap: '8px' } }, ['all', ...shop.meta.categories.map(c => c.code)].map(code =>
      chip(code === 'all' ? t('all') : categoryName(code), route.category === code, () => { route.category = code; f.sub = ''; f.specs = {}; render(); }))),
    products.length > 0 && h('div', { class: 'spread' }, section(route.title || (route.collection ? t(route.collection) : favoritesPage ? t('allProducts')
      : route.category !== 'all' ? categoryName(route.category) : t('allProducts'))), muted(String(products.length))),
    !products.length && (favoritesPage
      ? empty('heart-outline', t('favoritesEmpty'), muted(t('favoritesHint')), button(t('openCatalog'), () => root({ page: 'catalog' })))
      : empty('search-outline', t('nothing'), muted(t('nothingHint')), (route.query || filtered) && button(t('resetSearch'), () => { route.query = ''; route.filters = blankFilters(); render(); }, { variant: 'light' }))),
    h('div', { class: 'grid' }, products.map(tile)),
  );
}

function tile(p) {
  const fav = shop.favorites.has(p.id);
  return h('div', { class: 'tile' },
    h('button', { class: 'stack', style: { gap: 'var(--s2)', textAlign: 'left' }, onclick: () => open({ page: 'product', id: p.id }) },
      h('div', { class: 'img-frame', style: { position: 'relative' } }, p.image ? h('img', { src: p.image, alt: p.name, loading: 'lazy' }) : icon('cube-outline', 50),
        p.discount > 0 && h('span', { class: 'sale', style: { position: 'absolute', left: 'var(--s2)', top: 'var(--s2)' } }, '−' + pct(p.discount) + '%')),
      h('div', { class: 'strong clamp2' }, p.name),
      p.reviewCount > 0 && h('div', { class: 'muted' }, '★ ' + pct(p.rating) + ' · ' + p.reviewCount)),
    h('button', { class: 'tile-fav', 'aria-label': t('favorites'), 'aria-pressed': String(fav), onclick: () => toggleFavorite(p.id) },
      icon(fav ? 'heart' : 'heart-outline', 18, fav ? 'var(--sale)' : undefined)),
    h('div', { class: 'tile-foot' },
      h('div', { class: 'grow' },
        p.discount > 0 && h('div', { class: 'old-price' }, money(p.price)),
        h('div', { class: 'price' }, money(p.salePrice)),
        !p.stock && muted(t('soldOut'))),
      p.stock > 0 && h('button', { type: 'button', class: 'add-round', 'aria-label': t('add') + ': ' + p.name, onclick: () => addToCart(p.id) }, icon('add', 22))),
  );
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
        strong(t('sort')),
        h('div', { class: 'wrap' }, SORTS.map(([key, label]) => chip(t(label), draft.sort === key, () => { draft.sort = key; draw(); }))),
        strong(t('price')),
        h('div', { class: 'fields' }, min, max), error,
        h('div', { class: 'wrap' },
          chip(t('inStock'), draft.stock, () => { draft.stock = !draft.stock; draw(); }),
          chip(t('deals'), draft.sale, () => { draft.sale = !draft.sale; draw(); })),
        strong(t('brand')),
        h('div', { class: 'wrap' }, brands.map(b => chip(b, draft.brand === b, () => { draft.brand = draft.brand === b ? '' : b; draw(); }))),
        category !== 'all' && (specDefs[category] || []).filter(d => d.filter).map(d => {
          const values = [...new Set(pool.map(p => p.specs[d.key]).filter(Boolean))];
          return values.length > 0 && h('div', { class: 'stack' }, strong(t('spec_' + d.key)),
            h('div', { class: 'wrap' }, values.map(v => chip(formatSpec(d, v, language()), draft.specs[d.key] === v,
              () => { draft.specs[d.key] = draft.specs[d.key] === v ? '' : v; draw(); }))));
        }),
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
  const fav = shop.favorites.has(p.id);
  const reviewBox = h('div', { class: 'stack' });
  const writeReview = () => {
    let rating = 5;
    const text = field(t('reviewPlaceholder'), { multiline: true, maxlength: 2000 });
    const starRow = h('div', { class: 'wrap star-pick', role: 'radiogroup', 'aria-label': t('rating') });
    const drawStars = () => fill(starRow, ...[1, 2, 3, 4, 5].map(n => h('button', { role: 'radio', 'aria-checked': String(n === rating),
      'aria-label': t('rating') + ' ' + n, onclick: () => { rating = n; drawStars(); } }, n <= rating ? '★' : '☆')));
    drawStars();
    fill(reviewBox, panel(starRow, text, button(t('publish'), () =>
      run(() => post('/orders/' + eligible.id + '/reviews', { productId: p.id, rating, text: text.input.value }), { message: t('saved') }))));
  };
  if (eligible) reviewBox.append(button(t('leaveReview'), writeReview, { variant: 'light', icon: 'chatbox-outline' }));

  const spec = (label, text) => h('div', { class: 'spread' }, h('span', { class: 'muted' }, label), h('span', { class: 'strong', style: { textAlign: 'right' } }, text));
  const similar = recs.similar?.length ? recs.similar : recs.accessories || [];
  return frag(
    h('div', { class: 'img-frame product-photo' }, productImage(p.image, Math.min(innerWidth - 80, 320), p.name)),
    h('div', { class: 'stack tight' },
      muted(p.brand),
      h('h1', { class: 'title compact' }, p.name),
      h('div', { class: 'wrap' }, h('span', { class: 'price large' }, money(p.salePrice)), p.discount > 0 && h('span', { class: 'old-price' }, money(p.price)),
        discountBadge(p)),
      muted(p.stock ? t('inStock') : t('soldOut'))),
    h('div', { class: 'row' },
      p.stock > 0
        ? h('div', { class: 'grow' }, button(inCart ? `${t('add')} · ${inCart}` : t('add'), () => addToCart(p.id), { icon: 'bag-add-outline', disabled: inCart >= p.stock }))
        : h('div', { class: 'grow' }, button(t(detail.stockAlert ? 'notifyInStockOn' : 'notifyInStock'),
          () => shop.user ? run(() => post('/products/' + p.id + '/stock-alert')) : open({ page: 'signIn' }), { variant: 'light', icon: 'notifications-outline' })),
      iconButton(t('favorites'), fav ? 'heart' : 'heart-outline', () => toggleFavorite(p.id), { filled: fav })),
    h('div', { class: 'body pre' }, description(p)),
    panel(
      section(t('specifications')),
      Object.entries(p.specs).map(([k, v]) => spec(t('spec_' + k), formatSpec(specDef(p.category, k), v, language()))),
      spec(t('warranty'), p.warrantyMonths === 1200 ? t('lifetime') : p.warrantyMonths + ' ' + t('months'))),
    h('div', { class: 'spread' }, section(t('reviews')), detail.reviews.length > 0 && strong('★ ' + pct(p.rating) + ' · ' + detail.reviews.length)),
    !detail.reviews.length && muted(t('noReviews')),
    reviewBox,
    detail.reviews.map(r => panel(
      h('div', { class: 'spread' }, h('span', { class: 'strong grow' }, r.author || t('buyer')), stars(r.rating)),
      h('div', { class: 'body pre' }, r.body),
      r.reply && h('div', { class: 'reply stack tight' }, strong(t('officialReply')), h('div', { class: 'body pre' }, r.reply)),
      muted(dateLabel(r.createdAt)))),
    similar.length > 0 && h('div', { class: 'stack' }, section(t('similar')), h('div', { class: 'rail' }, similar.map(productCard))),
  );
}
