// Generates the TechShop seed migration and the web labels from the original mobile sources.
// Usage: node --experimental-strip-types generate.mjs <mobile-src-dir> <backend-dir>
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';

const [src, backend] = process.argv.slice(2);
const load = (file) => import(pathToFileURL(join(src, file)).href);

const { catalog } = await load('catalog-data.ts');
const { catalogExtra } = await load('catalog-extra.ts');
const { categories } = await load('store.ts');
const { allLabels } = await load('strings.ts');
const { subcategory } = await load('collections.ts');

const images = {};
for (const m of readFileSync(join(src, 'product-images.ts'), 'utf8').matchAll(/(\d+): require\('\.\.\/assets\/products\/([^']+)'\)/g)) {
  images[Number(m[1])] = m[2];
}

const q = (v) => (v === null || v === undefined ? 'NULL' : typeof v === 'number' ? String(v) : typeof v === 'boolean' ? (v ? 'TRUE' : 'FALSE') : `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`);
const now = "TIMESTAMP '2026-12-01 00:00:00'";
const out = [];
out.push('-- Seed data generated from the TechShop 1.2.0 mobile catalog (see scripts/README in the repository).');
out.push('-- Prices are demo retail prices in tiyn; cost is the demo purchase price.');
out.push('');
out.push('INSERT INTO categories (code, sort_order, name_ru, name_kk, name_en) VALUES');
out.push(categories.map((c, i) => `  (${q(c)}, ${i}, ${q(allLabels[c][0])}, ${q(allLabels[c][1])}, ${q(allLabels[c][2])})`).join(',\n') + ';');
out.push('');

const rows = [];
const specs = [];
catalog.forEach((p) => rows.push({
  ...p,
  sku: `TS-PER-${String(p.id).padStart(4, '0')}`,
  model: '',
  subcategory: subcategory(p),
  cost: Math.round(p.price * 0.7 / 10000) * 10000,
  warrantyMonths: 12,
  minStock: 2,
}));
catalogExtra.forEach(({ seed, ...p }) => {
  rows.push({ ...p, sku: seed.sku, model: seed.model, subcategory: seed.subcategory, cost: seed.cost, warrantyMonths: seed.warrantyMonths, minStock: seed.minStock });
  seed.specs.forEach(([key, value], position) => specs.push([p.id, key, value, position]));
});

out.push('INSERT INTO products (id, sort_order, category, name, description, description_kk, description_en, price, stock, discount, image, active, sku, model, subcategory, cost, warranty_months, min_stock, defective) VALUES');
out.push(rows.map((p, i) => `  (${[p.id, i, p.category, p.name, p.description, p.descriptionKk, p.descriptionEn, p.price, p.stock, p.discount,
  p.image ? images[p.image] : null, p.active, p.sku, p.model, p.subcategory, p.cost, p.warrantyMonths, p.minStock, 0].map(q).join(', ')})`).join(',\n') + ';');
out.push('');
out.push('INSERT INTO product_specs (product_id, spec_key, spec_value, sort_order) VALUES');
out.push(specs.map((s) => `  (${s.map(q).join(', ')})`).join(',\n') + ';');
out.push('');
out.push('INSERT INTO stock_movements (product_id, delta, defective_delta, kind, reason, stock_after, defective_after, created_at) VALUES');
out.push(rows.map((p) => `  (${p.id}, ${p.stock}, 0, 'INITIAL', 'catalog', ${p.stock}, 0, ${now})`).join(',\n') + ';');
out.push('');
out.push(`INSERT INTO offers (title, code, effect, amount, scope, target, minimum, max_uses, active, item_scope, item_target, per_user_limit, source, created_at) VALUES
  ('WELCOME10', 'WELCOME10', 'PERCENT', 10, 'ALL', '', 0, 1000, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now}),
  ('TECH5000', 'TECH5000', 'FIXED', 500000, 'ALL', '', 5000000, 500, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now}),
  ('FREESHIP', 'FREESHIP', 'FREE_DELIVERY', 0, 'ALL', '', 0, 1000, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now}),
  ('HyperX Studio', NULL, 'PERCENT', 18, 'CATEGORY', 'microphones', 0, 0, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now}),
  ('Logitech Select', NULL, 'FIXED', 350000, 'BRAND', 'Logitech', 0, 0, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now}),
  ('TechShop Plus', NULL, 'FREE_DELIVERY', 0, 'ALL', '', 15000000, 0, TRUE, 'ALL', '', 0, 'CAMPAIGN', ${now});`);
out.push('');
out.push(`INSERT INTO loyalty_levels (code, name_ru, name_kk, name_en, threshold, rate) VALUES
  ('bronze', 'Bronze', 'Bronze', 'Bronze', 0, 3),
  ('silver', 'Silver', 'Silver', 'Silver', 20000000, 5),
  ('gold', 'Gold', 'Gold', 'Gold', 50000000, 7),
  ('platinum', 'Platinum', 'Platinum', 'Platinum', 100000000, 10);`);
out.push('');
out.push(`INSERT INTO settings (setting_key, setting_value) VALUES
  ('bonusMinimum', '10000000'),
  ('bonusCap', '3000000'),
  ('reviewBonus', '50000'),
  ('loyaltyEnabled', '1');`);
out.push('');

const migrations = join(backend, 'src/main/resources/db/migration/common');
mkdirSync(migrations, { recursive: true });
writeFileSync(join(migrations, 'V2__seed_catalog.sql'), out.join('\n'));

const js = join(backend, 'src/main/resources/static/js');
mkdirSync(js, { recursive: true });
writeFileSync(join(js, 'labels.js'), '// Interface texts in Russian, Kazakh and English, carried over from the TechShop mobile app.\nexport const labels = ' + JSON.stringify(allLabels, null, 1) + ';\n');
console.log('products', rows.length, 'specs', specs.length, 'labels', Object.keys(allLabels).length);
