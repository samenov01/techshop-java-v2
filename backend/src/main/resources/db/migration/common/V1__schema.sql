-- TechShop database schema (MySQL 8+, also runs on H2 in MySQL mode for the automated tests).
-- Money is stored as BIGINT tiyn (1/100 ₸): integer arithmetic never accumulates rounding errors.
-- Every business operation that touches several tables runs in one @Transactional service method.

CREATE TABLE categories (
  code        VARCHAR(30)  NOT NULL PRIMARY KEY,
  sort_order  INT          NOT NULL,
  name_ru     VARCHAR(60)  NOT NULL,
  name_kk     VARCHAR(60)  NOT NULL,
  name_en     VARCHAR(60)  NOT NULL
);

CREATE TABLE users (
  id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  email         VARCHAR(254) NOT NULL,
  name          VARCHAR(60)  NOT NULL,
  phone         VARCHAR(30)  NOT NULL DEFAULT '',
  password_hash VARCHAR(100) NOT NULL,
  role          VARCHAR(16)  NOT NULL DEFAULT 'CUSTOMER',
  created_at    DATETIME(6)  NOT NULL,
  CONSTRAINT uq_users_email UNIQUE (email),
  CONSTRAINT ck_users_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
);

CREATE TABLE auth_tokens (
  token_hash  CHAR(64)    NOT NULL PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  expires_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE addresses (
  id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT       NOT NULL,
  city       VARCHAR(40)  NOT NULL,
  street     VARCHAR(300) NOT NULL,
  house      VARCHAR(300) NOT NULL,
  apartment  VARCHAR(300) NOT NULL DEFAULT '',
  entrance   VARCHAR(300) NOT NULL DEFAULT '',
  floor      VARCHAR(300) NOT NULL DEFAULT '',
  note       VARCHAR(300) NOT NULL DEFAULT '',
  main       BOOLEAN      NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_addresses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE products (
  id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  sort_order       INT          NOT NULL,
  category         VARCHAR(30)  NOT NULL,
  name             VARCHAR(120) NOT NULL,
  description      TEXT         NOT NULL,
  description_kk   TEXT         NOT NULL,
  description_en   TEXT         NOT NULL,
  price            BIGINT       NOT NULL,
  stock            INT          NOT NULL,
  discount         INT          NOT NULL DEFAULT 0,
  image            VARCHAR(120),
  active           BOOLEAN      NOT NULL DEFAULT TRUE,
  sku              VARCHAR(30),
  model            VARCHAR(120) NOT NULL DEFAULT '',
  subcategory      VARCHAR(20)  NOT NULL DEFAULT '',
  cost             BIGINT,
  warranty_months  INT          NOT NULL DEFAULT 12,
  min_stock        INT          NOT NULL DEFAULT 2,
  defective        INT          NOT NULL DEFAULT 0,
  CONSTRAINT fk_products_category FOREIGN KEY (category) REFERENCES categories (code),
  CONSTRAINT uq_products_name UNIQUE (name),
  CONSTRAINT uq_products_sku UNIQUE (sku),
  CONSTRAINT ck_products_price CHECK (price > 0),
  CONSTRAINT ck_products_stock CHECK (stock >= 0),
  CONSTRAINT ck_products_discount CHECK (discount BETWEEN 0 AND 100),
  CONSTRAINT ck_products_cost CHECK (cost IS NULL OR cost >= 0),
  CONSTRAINT ck_products_defective CHECK (defective >= 0),
  CONSTRAINT ck_products_min_stock CHECK (min_stock >= 0)
);

CREATE TABLE product_specs (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id  BIGINT       NOT NULL,
  spec_key    VARCHAR(40)  NOT NULL,
  spec_value  VARCHAR(200) NOT NULL,
  sort_order  INT          NOT NULL DEFAULT 0,
  CONSTRAINT fk_specs_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT uq_specs UNIQUE (product_id, spec_key)
);

-- Cart, favorites and comparison belong to an account ("u:<id>") or to a guest device ("g:<uuid>").
CREATE TABLE cart_items (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  owner_key   VARCHAR(64) NOT NULL,
  product_id  BIGINT      NOT NULL,
  quantity    INT         NOT NULL,
  CONSTRAINT fk_cart_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT uq_cart UNIQUE (owner_key, product_id),
  CONSTRAINT ck_cart_quantity CHECK (quantity > 0)
);

CREATE TABLE favorites (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  owner_key   VARCHAR(64) NOT NULL,
  product_id  BIGINT      NOT NULL,
  CONSTRAINT fk_favorites_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT uq_favorites UNIQUE (owner_key, product_id)
);

CREATE TABLE product_comparisons (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  owner_key   VARCHAR(64) NOT NULL,
  product_id  BIGINT      NOT NULL,
  added_at    DATETIME(6) NOT NULL,
  CONSTRAINT fk_compare_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT uq_compare UNIQUE (owner_key, product_id)
);

CREATE TABLE stock_subscriptions (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  product_id  BIGINT      NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_subscriptions_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT uq_subscriptions UNIQUE (user_id, product_id)
);

CREATE TABLE loyalty_levels (
  id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  code       VARCHAR(20) NOT NULL,
  name_ru    VARCHAR(30) NOT NULL,
  name_kk    VARCHAR(30) NOT NULL,
  name_en    VARCHAR(30) NOT NULL,
  threshold  BIGINT      NOT NULL,
  rate       INT         NOT NULL,
  CONSTRAINT uq_levels_code UNIQUE (code),
  CONSTRAINT uq_levels_threshold UNIQUE (threshold),
  CONSTRAINT ck_levels_threshold CHECK (threshold >= 0),
  CONSTRAINT ck_levels_rate CHECK (rate BETWEEN 0 AND 100)
);

-- An order with its fulfilment data. The amounts, bonus rate and loyalty level are frozen at checkout.
CREATE TABLE orders (
  id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id          BIGINT       NOT NULL,
  created_at       DATETIME(6)  NOT NULL,
  buyer            VARCHAR(60)  NOT NULL,
  status           VARCHAR(16)  NOT NULL,
  payment          VARCHAR(16)  NOT NULL,
  total            BIGINT       NOT NULL,
  city             VARCHAR(40)  NOT NULL,
  address          TEXT,
  method           VARCHAR(16)  NOT NULL,
  eta              DATETIME(6)  NOT NULL,
  tender           VARCHAR(16)  NOT NULL,
  goods            BIGINT       NOT NULL,
  coupon_discount  BIGINT       NOT NULL DEFAULT 0,
  fee              BIGINT       NOT NULL DEFAULT 0,
  spent            BIGINT       NOT NULL DEFAULT 0,
  earn             BIGINT       NOT NULL DEFAULT 0,
  gift             BIGINT       NOT NULL DEFAULT 0,
  coupon_code      VARCHAR(30)  NOT NULL DEFAULT '',
  stage            VARCHAR(20)  NOT NULL,
  bonus_rate       INT          NOT NULL,
  auto_discount    BIGINT       NOT NULL DEFAULT 0,
  loyalty_level    VARCHAR(20),
  CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT ck_orders_status CHECK (status IN ('NEW', 'CONFIRMED', 'SHIPPED', 'COMPLETED', 'CANCELLED')),
  CONSTRAINT ck_orders_payment CHECK (payment IN ('UNPAID', 'PAID', 'REFUNDED')),
  CONSTRAINT ck_orders_method CHECK (method IN ('COURIER', 'PICKUP')),
  CONSTRAINT ck_orders_tender CHECK (tender IN ('CASH', 'CARD_DEMO', 'INSTALLMENT', 'BONUS_PAYMENT')),
  CONSTRAINT ck_orders_stage CHECK (stage IN ('CREATED', 'CONFIRMED', 'PACKING', 'COURIER_HANDED', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED')),
  CONSTRAINT ck_orders_total CHECK (total >= 0)
);
CREATE INDEX ix_orders_user ON orders (user_id, id);

CREATE TABLE order_lines (
  id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_id      BIGINT       NOT NULL,
  sort_order    INT          NOT NULL,
  product_id    BIGINT       NOT NULL,
  name          VARCHAR(120) NOT NULL,
  quantity      INT          NOT NULL,
  unit_price    BIGINT       NOT NULL,
  list_price    BIGINT       NOT NULL,
  unit_cost     BIGINT,
  coupon_share  BIGINT       NOT NULL DEFAULT 0,
  bonus_share   BIGINT       NOT NULL DEFAULT 0,
  CONSTRAINT fk_lines_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
  CONSTRAINT fk_lines_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT uq_lines UNIQUE (order_id, product_id),
  CONSTRAINT ck_lines_quantity CHECK (quantity > 0),
  CONSTRAINT ck_lines_price CHECK (unit_price >= 0)
);

CREATE TABLE order_status_history (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_id    BIGINT      NOT NULL,
  stage       VARCHAR(20) NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_history_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
  CONSTRAINT uq_history UNIQUE (order_id, stage)
);

CREATE TABLE offers (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  title           VARCHAR(80)  NOT NULL,
  code            VARCHAR(30),
  effect          VARCHAR(16)  NOT NULL,
  amount          BIGINT       NOT NULL DEFAULT 0,
  scope           VARCHAR(16)  NOT NULL DEFAULT 'ALL',
  target          VARCHAR(254) NOT NULL DEFAULT '',
  starts          DATE,
  ends            DATE,
  minimum         BIGINT       NOT NULL DEFAULT 0,
  max_uses        INT          NOT NULL DEFAULT 0,
  active          BOOLEAN      NOT NULL DEFAULT TRUE,
  user_id         BIGINT,
  item_scope      VARCHAR(16)  NOT NULL DEFAULT 'ALL',
  item_target     VARCHAR(120) NOT NULL DEFAULT '',
  per_user_limit  INT          NOT NULL DEFAULT 0,
  source          VARCHAR(16)  NOT NULL DEFAULT 'CAMPAIGN',
  created_at      DATETIME(6)  NOT NULL,
  CONSTRAINT fk_offers_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT uq_offers_code UNIQUE (code),
  CONSTRAINT ck_offers_effect CHECK (effect IN ('PERCENT', 'FIXED', 'FREE_DELIVERY', 'GIFT')),
  CONSTRAINT ck_offers_scope CHECK (scope IN ('ALL', 'PRODUCT', 'CATEGORY', 'BRAND', 'FIRST_BUYER', 'PERSONAL')),
  CONSTRAINT ck_offers_item_scope CHECK (item_scope IN ('ALL', 'CATEGORY', 'PRODUCT', 'BRAND')),
  CONSTRAINT ck_offers_source CHECK (source IN ('CAMPAIGN', 'PERSONAL', 'COMPENSATION')),
  CONSTRAINT ck_offers_amount CHECK (amount >= 0)
);

CREATE TABLE offer_uses (
  id        BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  offer_id  BIGINT NOT NULL,
  order_id  BIGINT NOT NULL,
  CONSTRAINT fk_uses_offer FOREIGN KEY (offer_id) REFERENCES offers (id) ON DELETE CASCADE,
  CONSTRAINT fk_uses_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
  CONSTRAINT uq_uses UNIQUE (offer_id, order_id)
);

CREATE TABLE campaign_seen (
  id        BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id   BIGINT NOT NULL,
  offer_id  BIGINT NOT NULL,
  CONSTRAINT fk_seen_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_seen_offer FOREIGN KEY (offer_id) REFERENCES offers (id) ON DELETE CASCADE,
  CONSTRAINT uq_seen UNIQUE (user_id, offer_id)
);

-- A review is "verified" when it is linked to the delivered order it was written for.
CREATE TABLE reviews (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id  BIGINT      NOT NULL,
  user_id     BIGINT,
  order_id    BIGINT,
  author      VARCHAR(60) NOT NULL,
  rating      INT         NOT NULL,
  body        TEXT        NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_reviews_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT fk_reviews_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
  CONSTRAINT fk_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE SET NULL,
  CONSTRAINT uq_reviews_purchase UNIQUE (order_id, product_id),
  CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);
CREATE INDEX ix_reviews_product ON reviews (product_id);

CREATE TABLE review_replies (
  review_id   BIGINT      NOT NULL PRIMARY KEY,
  admin_id    BIGINT      NOT NULL,
  body        TEXT        NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  updated_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_replies_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
  CONSTRAINT fk_replies_admin FOREIGN KEY (admin_id) REFERENCES users (id)
);

-- Bonus ledger: the balance is SUM(amount). source_key is the idempotency key against double credit.
CREATE TABLE bonus_entries (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT       NOT NULL,
  amount      BIGINT       NOT NULL,
  reason      VARCHAR(30)  NOT NULL,
  order_id    BIGINT,
  ref         BIGINT       NOT NULL DEFAULT 0,
  created_at  DATETIME(6)  NOT NULL,
  source_key  VARCHAR(100) NOT NULL,
  CONSTRAINT fk_bonus_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_bonus_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT uq_bonus_source UNIQUE (source_key),
  CONSTRAINT ck_bonus_amount CHECK (amount <> 0)
);
CREATE INDEX ix_bonus_user ON bonus_entries (user_id, id);

CREATE TABLE notifications (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT       NOT NULL,
  event       VARCHAR(40)  NOT NULL,
  detail      VARCHAR(200) NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  read_at     DATETIME(6),
  route       VARCHAR(200) NOT NULL DEFAULT '',
  dedupe      VARCHAR(150),
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT uq_notifications_dedupe UNIQUE (user_id, dedupe)
);
CREATE INDEX ix_notifications_unread ON notifications (user_id, read_at);

CREATE TABLE tickets (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  order_id    BIGINT,
  topic       VARCHAR(16) NOT NULL DEFAULT 'OTHER',
  status      VARCHAR(20) NOT NULL DEFAULT 'NEW',
  priority    VARCHAR(10) NOT NULL DEFAULT 'NORMAL',
  created_at  DATETIME(6) NOT NULL,
  updated_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_tickets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_tickets_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT ck_tickets_topic CHECK (topic IN ('PRODUCT', 'DELIVERY', 'PAYMENT', 'BONUSES', 'COUPONS', 'RETURN', 'WARRANTY', 'OTHER')),
  CONSTRAINT ck_tickets_status CHECK (status IN ('NEW', 'IN_PROGRESS', 'AWAITING_CUSTOMER', 'RESOLVED', 'CLOSED')),
  CONSTRAINT ck_tickets_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT'))
);

CREATE TABLE ticket_messages (
  id           BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  ticket_id    BIGINT      NOT NULL,
  author_id    BIGINT      NOT NULL,
  author_role  VARCHAR(16) NOT NULL,
  body         TEXT        NOT NULL,
  created_at   DATETIME(6) NOT NULL,
  read_at      DATETIME(6),
  CONSTRAINT fk_messages_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id) ON DELETE CASCADE,
  CONSTRAINT fk_messages_author FOREIGN KEY (author_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT ck_messages_role CHECK (author_role IN ('CUSTOMER', 'ADMIN'))
);

CREATE TABLE return_requests (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id         BIGINT       NOT NULL,
  order_id        BIGINT       NOT NULL,
  product_id      BIGINT       NOT NULL,
  quantity        INT          NOT NULL,
  kind            VARCHAR(16)  NOT NULL,
  status          VARCHAR(20)  NOT NULL,
  reason          VARCHAR(200) NOT NULL,
  description     TEXT         NOT NULL,
  decision        VARCHAR(500) NOT NULL DEFAULT '',
  item_condition  VARCHAR(16),
  refund_money    BIGINT,
  refund_bonus    BIGINT,
  reversed_bonus  BIGINT,
  refund_revenue  BIGINT,
  created_by      BIGINT       NOT NULL,
  created_at      DATETIME(6)  NOT NULL,
  updated_at      DATETIME(6)  NOT NULL,
  CONSTRAINT fk_returns_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT fk_returns_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_returns_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT fk_returns_creator FOREIGN KEY (created_by) REFERENCES users (id),
  CONSTRAINT ck_returns_kind CHECK (kind IN ('REFUND', 'REPLACEMENT')),
  CONSTRAINT ck_returns_status CHECK (status IN ('CREATED', 'REVIEWING', 'APPROVED', 'REJECTED', 'AWAITING_ITEM', 'RECEIVED', 'REFUNDED', 'REPLACED')),
  CONSTRAINT ck_returns_condition CHECK (item_condition IS NULL OR item_condition IN ('SELLABLE', 'DEFECTIVE')),
  CONSTRAINT ck_returns_quantity CHECK (quantity > 0)
);

CREATE TABLE return_events (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  return_id   BIGINT       NOT NULL,
  status      VARCHAR(20)  NOT NULL,
  note        VARCHAR(500) NOT NULL DEFAULT '',
  actor_id    BIGINT       NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  CONSTRAINT fk_return_events_return FOREIGN KEY (return_id) REFERENCES return_requests (id) ON DELETE CASCADE,
  CONSTRAINT fk_return_events_actor FOREIGN KEY (actor_id) REFERENCES users (id)
);

CREATE TABLE compensations (
  id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id      BIGINT       NOT NULL,
  admin_id     BIGINT       NOT NULL,
  order_id     BIGINT,
  ticket_id    BIGINT,
  kind         VARCHAR(16)  NOT NULL,
  amount       BIGINT       NOT NULL DEFAULT 0,
  reason       VARCHAR(500) NOT NULL,
  status       VARCHAR(16)  NOT NULL DEFAULT 'GRANTED',
  offer_id     BIGINT,
  return_id    BIGINT,
  request_key  VARCHAR(64)  NOT NULL,
  created_at   DATETIME(6)  NOT NULL,
  CONSTRAINT fk_comp_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT fk_comp_admin FOREIGN KEY (admin_id) REFERENCES users (id),
  CONSTRAINT fk_comp_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_comp_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
  CONSTRAINT fk_comp_offer FOREIGN KEY (offer_id) REFERENCES offers (id),
  CONSTRAINT fk_comp_return FOREIGN KEY (return_id) REFERENCES return_requests (id),
  CONSTRAINT uq_comp_request UNIQUE (request_key),
  CONSTRAINT ck_comp_kind CHECK (kind IN ('BONUS', 'PERCENT_OFFER', 'FIXED_OFFER', 'FREE_DELIVERY', 'REPLACEMENT', 'REFUND')),
  CONSTRAINT ck_comp_status CHECK (status IN ('GRANTED', 'CANCELLED')),
  CONSTRAINT ck_comp_amount CHECK (amount >= 0)
);

-- Warehouse journal: every change of sellable or defective stock, with its reason.
CREATE TABLE stock_movements (
  id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id       BIGINT       NOT NULL,
  delta            INT          NOT NULL,
  defective_delta  INT          NOT NULL DEFAULT 0,
  kind             VARCHAR(20)  NOT NULL,
  reason           VARCHAR(300) NOT NULL DEFAULT '',
  stock_after      INT          NOT NULL,
  defective_after  INT          NOT NULL DEFAULT 0,
  order_id         BIGINT,
  return_id        BIGINT,
  actor_id         BIGINT,
  created_at       DATETIME(6)  NOT NULL,
  CONSTRAINT fk_movements_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT fk_movements_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL,
  CONSTRAINT ck_movements_kind CHECK (kind IN ('OPENING', 'INITIAL', 'RECEIPT', 'WRITE_OFF', 'ADJUSTMENT', 'SALE', 'CANCEL',
    'RETURN_SELLABLE', 'RETURN_DEFECTIVE', 'REPLACEMENT', 'DEFECTIVE_WRITE_OFF')),
  CONSTRAINT ck_movements_after CHECK (stock_after >= 0 AND defective_after >= 0)
);
CREATE INDEX ix_movements_product ON stock_movements (product_id, id);

CREATE TABLE price_history (
  id            BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id    BIGINT      NOT NULL,
  old_price     BIGINT      NOT NULL,
  new_price     BIGINT      NOT NULL,
  old_discount  INT         NOT NULL,
  new_discount  INT         NOT NULL,
  old_cost      BIGINT,
  new_cost      BIGINT,
  actor_id      BIGINT,
  created_at    DATETIME(6) NOT NULL,
  CONSTRAINT fk_price_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT fk_price_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL
);

-- Administrator journal. The application has no API to change it; on MySQL triggers forbid it too.
CREATE TABLE admin_logs (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  admin_id    BIGINT       NOT NULL,
  action      VARCHAR(40)  NOT NULL,
  entity      VARCHAR(20)  NOT NULL,
  entity_id   BIGINT,
  old_value   TEXT,
  new_value   TEXT,
  reason      VARCHAR(500) NOT NULL DEFAULT '',
  created_at  DATETIME(6)  NOT NULL,
  CONSTRAINT fk_logs_admin FOREIGN KEY (admin_id) REFERENCES users (id)
);
CREATE INDEX ix_logs_time ON admin_logs (created_at, id);

CREATE TABLE customer_notes (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  admin_id    BIGINT      NOT NULL,
  body        TEXT        NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT fk_notes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_notes_admin FOREIGN KEY (admin_id) REFERENCES users (id)
);

CREATE TABLE settings (
  setting_key    VARCHAR(60)  NOT NULL PRIMARY KEY,
  setting_value  VARCHAR(500) NOT NULL
);
