# ER-диаграмма TechShop (все 31 таблица)

Сгенерировано из `backend/src/main/resources/db/migration/common/V1__schema.sql` командой `python3 scripts/docs.py er`.

```mermaid
erDiagram
  categories {
    varchar code PK
    int sort_order
    varchar name_ru
    varchar name_kk
    varchar name_en
  }
  users {
    bigint id PK
    varchar email
    varchar name
    varchar phone
    varchar password_hash
    varchar role
    datetime created_at
  }
  auth_tokens {
    char token_hash PK
    bigint user_id FK
    datetime created_at
    datetime expires_at
  }
  addresses {
    bigint id PK
    bigint user_id FK
    varchar city
    varchar street
    varchar house
    varchar apartment
    varchar entrance
    varchar floor
    varchar note
    boolean main
  }
  products {
    bigint id PK
    int sort_order
    varchar category FK
    varchar name
    text description
    text description_kk
    text description_en
    bigint price
    int stock
    int discount
    varchar image
    boolean active
    varchar sku
    varchar model
    varchar subcategory
    bigint cost
    int warranty_months
    int min_stock
    int defective
  }
  product_specs {
    bigint id PK
    bigint product_id FK
    varchar spec_key
    varchar spec_value
    int sort_order
  }
  cart_items {
    bigint id PK
    varchar owner_key
    bigint product_id FK
    int quantity
  }
  favorites {
    bigint id PK
    varchar owner_key
    bigint product_id FK
  }
  product_comparisons {
    bigint id PK
    varchar owner_key
    bigint product_id FK
    datetime added_at
  }
  stock_subscriptions {
    bigint id PK
    bigint user_id FK
    bigint product_id FK
    datetime created_at
  }
  loyalty_levels {
    bigint id PK
    varchar code
    varchar name_ru
    varchar name_kk
    varchar name_en
    bigint threshold
    int rate
  }
  orders {
    bigint id PK
    bigint user_id FK
    datetime created_at
    varchar buyer
    varchar status
    varchar payment
    bigint total
    varchar city
    text address
    varchar method
    datetime eta
    varchar tender
    bigint goods
    bigint coupon_discount
    bigint fee
    bigint spent
    bigint earn
    bigint gift
    varchar coupon_code
    varchar stage
    int bonus_rate
    bigint auto_discount
    varchar loyalty_level
  }
  order_lines {
    bigint id PK
    bigint order_id FK
    int sort_order
    bigint product_id FK
    varchar name
    int quantity
    bigint unit_price
    bigint list_price
    bigint unit_cost
    bigint coupon_share
    bigint bonus_share
  }
  order_status_history {
    bigint id PK
    bigint order_id FK
    varchar stage
    datetime created_at
  }
  offers {
    bigint id PK
    varchar title
    varchar code
    varchar effect
    bigint amount
    varchar scope
    varchar target
    date starts
    date ends
    bigint minimum
    int max_uses
    boolean active
    bigint user_id FK
    varchar item_scope
    varchar item_target
    int per_user_limit
    varchar source
    datetime created_at
  }
  offer_uses {
    bigint id PK
    bigint offer_id FK
    bigint order_id FK
  }
  campaign_seen {
    bigint id PK
    bigint user_id FK
    bigint offer_id FK
  }
  reviews {
    bigint id PK
    bigint product_id FK
    bigint user_id FK
    bigint order_id FK
    varchar author
    int rating
    text body
    datetime created_at
  }
  review_replies {
    bigint review_id PK
    bigint admin_id FK
    text body
    datetime created_at
    datetime updated_at
  }
  bonus_entries {
    bigint id PK
    bigint user_id FK
    bigint amount
    varchar reason
    bigint order_id FK
    bigint ref
    datetime created_at
    varchar source_key
  }
  notifications {
    bigint id PK
    bigint user_id FK
    varchar event
    varchar detail
    datetime created_at
    datetime read_at
    varchar route
    varchar dedupe
  }
  tickets {
    bigint id PK
    bigint user_id FK
    bigint order_id FK
    varchar topic
    varchar status
    varchar priority
    datetime created_at
    datetime updated_at
  }
  ticket_messages {
    bigint id PK
    bigint ticket_id FK
    bigint author_id FK
    varchar author_role
    text body
    datetime created_at
    datetime read_at
  }
  return_requests {
    bigint id PK
    bigint user_id FK
    bigint order_id FK
    bigint product_id FK
    int quantity
    varchar kind
    varchar status
    varchar reason
    text description
    varchar decision
    varchar item_condition
    bigint refund_money
    bigint refund_bonus
    bigint reversed_bonus
    bigint refund_revenue
    bigint created_by FK
    datetime created_at
    datetime updated_at
  }
  return_events {
    bigint id PK
    bigint return_id FK
    varchar status
    varchar note
    bigint actor_id FK
    datetime created_at
  }
  compensations {
    bigint id PK
    bigint user_id FK
    bigint admin_id FK
    bigint order_id FK
    bigint ticket_id FK
    varchar kind
    bigint amount
    varchar reason
    varchar status
    bigint offer_id FK
    bigint return_id FK
    varchar request_key
    datetime created_at
  }
  stock_movements {
    bigint id PK
    bigint product_id FK
    int delta
    int defective_delta
    varchar kind
    varchar reason
    int stock_after
    int defective_after
    bigint order_id
    bigint return_id
    bigint actor_id FK
    datetime created_at
  }
  price_history {
    bigint id PK
    bigint product_id FK
    bigint old_price
    bigint new_price
    int old_discount
    int new_discount
    bigint old_cost
    bigint new_cost
    bigint actor_id FK
    datetime created_at
  }
  admin_logs {
    bigint id PK
    bigint admin_id FK
    varchar action
    varchar entity
    bigint entity_id
    text old_value
    text new_value
    varchar reason
    datetime created_at
  }
  customer_notes {
    bigint id PK
    bigint user_id FK
    bigint admin_id FK
    text body
    datetime created_at
  }
  settings {
    varchar setting_key PK
    varchar setting_value
  }
  users ||--o{ auth_tokens : "user_id"
  users ||--o{ addresses : "user_id"
  categories ||--o{ products : "category"
  products ||--o{ product_specs : "product_id"
  products ||--o{ cart_items : "product_id"
  products ||--o{ favorites : "product_id"
  products ||--o{ product_comparisons : "product_id"
  users ||--o{ stock_subscriptions : "user_id"
  products ||--o{ stock_subscriptions : "product_id"
  users ||--o{ orders : "user_id"
  orders ||--o{ order_lines : "order_id"
  products ||--o{ order_lines : "product_id"
  orders ||--o{ order_status_history : "order_id"
  users ||--o{ offers : "user_id"
  offers ||--o{ offer_uses : "offer_id"
  orders ||--o{ offer_uses : "order_id"
  users ||--o{ campaign_seen : "user_id"
  offers ||--o{ campaign_seen : "offer_id"
  products ||--o{ reviews : "product_id"
  users ||--o{ reviews : "user_id"
  orders ||--o{ reviews : "order_id"
  reviews ||--o{ review_replies : "review_id"
  users ||--o{ review_replies : "admin_id"
  users ||--o{ bonus_entries : "user_id"
  orders ||--o{ bonus_entries : "order_id"
  users ||--o{ notifications : "user_id"
  users ||--o{ tickets : "user_id"
  orders ||--o{ tickets : "order_id"
  tickets ||--o{ ticket_messages : "ticket_id"
  users ||--o{ ticket_messages : "author_id"
  users ||--o{ return_requests : "user_id"
  orders ||--o{ return_requests : "order_id"
  products ||--o{ return_requests : "product_id"
  users ||--o{ return_requests : "created_by"
  return_requests ||--o{ return_events : "return_id"
  users ||--o{ return_events : "actor_id"
  users ||--o{ compensations : "user_id"
  users ||--o{ compensations : "admin_id"
  orders ||--o{ compensations : "order_id"
  tickets ||--o{ compensations : "ticket_id"
  offers ||--o{ compensations : "offer_id"
  return_requests ||--o{ compensations : "return_id"
  products ||--o{ stock_movements : "product_id"
  users ||--o{ stock_movements : "actor_id"
  products ||--o{ price_history : "product_id"
  users ||--o{ price_history : "actor_id"
  users ||--o{ admin_logs : "admin_id"
  users ||--o{ customer_notes : "user_id"
  users ||--o{ customer_notes : "admin_id"
```
