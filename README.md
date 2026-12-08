# TechShop: интернет-магазин электроники (проект №5)

TechShop — iPhone-приложение магазина компьютерной техники. Это перенос нашего мобильного приложения (React Native / Expo)
на стек проекта №5: Java + Spring Boot + MySQL на сервере, HTML/CSS/JavaScript в интерфейсе, нативная оболочка на Swift для iPhone.
Дизайн, тексты на трёх языках (ru / kk / en) и все функции сохранены.

```
iPhone (Swift, WKWebView) ──HTTP/JSON──▶ Spring Boot (REST API, Spring Security) ──JPA/Hibernate──▶ MySQL
                         ◀── HTML/CSS/JS (static/) ──┘
```

## Как требования проекта закрыты

| Требование | Где реализовано |
|---|---|
| Java 17/21, Maven | Java 21, `backend/pom.xml`, Maven Wrapper `./mvnw` |
| Spring Boot, Web, Data JPA, Hibernate | Spring Boot 4.0 (Spring 7, Hibernate 7.2): `backend/src/main/java/kz/techshop` |
| MySQL, ≥ 5 связанных таблиц | 31 таблица, миграции Flyway `db/migration`, [ER-диаграмма](docs/er-diagram.md) |
| HTML/CSS/JS, fetch/JSON, адаптивный UI | `backend/src/main/resources/static` (ES-модули, `fetch` в `js/api.js`, адаптивная вёрстка `css/app.css`) |
| REST API: GET/POST/PUT/DELETE, коды ответа | 89 эндпоинтов, [список](docs/endpoints.md). Коды 200/201/204/400/401/403/404/409 |
| Spring Security, роли Customer/Admin | `config/SecurityConfig.java`, Bearer-токены, BCrypt, `/api/admin/**` только для ADMIN |
| ≥ 8 тестов JUnit 5 (позитивные и негативные) | 23 теста в `backend/src/test` |
| Каталог: поиск, фильтры, сортировка | `GET /api/catalog/products?q=&category=&brand=&min=&max=&sort=&spec.*=` |
| Корзина, оформление, авто-итог, проверка остатков | `CartService`, `PricingService.quote`, `OrderService.placeOrder` |
| Статусы и история заказов | `Stage` (created → confirmed → packing → courierHanded → inTransit → delivered / cancelled), таблица `order_status_history` |
| Админ-панель, статистика продаж (Chart.js) | экраны `js/screens/admin.js`, `GET /api/admin/dashboard`, `GET /api/admin/finance` |
| Защита от перепродажи (overselling) | пессимистическая блокировка `SELECT … FOR UPDATE` в `StockService.lock`, тест `OversellingTest` |
| Симуляция оплаты | способы оплаты cash / cardDemo / installment / bonusPayment, `POST /api/orders/{id}/pay` |
| Git, Postman, README, ER, Chart.js | этот репозиторий, [Postman-коллекция](docs/TechShop.postman_collection.json), [ER](docs/er-diagram.md) |
| SQL-схема + тестовые данные | `V1__schema.sql`, `V2__seed_catalog.sql` (41 товар), демо-заказы создаёт `DemoDataLoader` |
| Без реальных паролей | в демо-данных только тестовые пароли; админский задаётся через `ADMIN_PASSWORD` |

## Структура

```
techshop-java/
├── backend/                 Spring Boot приложение
│   ├── src/main/java/kz/techshop/
│   │   ├── domain/          JPA-сущности и enum-ы
│   │   ├── repository/      Spring Data репозитории
│   │   ├── service/         бизнес-логика (цены, заказы, склад, бонусы, возвраты…)
│   │   ├── web/             REST-контроллеры (web/admin — админские)
│   │   ├── security/        токены, фильтр, владелец гостевой корзины
│   │   └── config/          Spring Security, CORS, демо-данные
│   ├── src/main/resources/
│   │   ├── db/migration/    Flyway: common/ (MySQL и H2), mysql/, h2/
│   │   └── static/          интерфейс: index.html, css/, js/, img/, vendor/chart.umd.min.js
│   └── src/test/java/       JUnit 5 тесты (H2 в режиме MySQL)
├── ios/                     нативная оболочка для iPhone (Swift, SwiftUI + WKWebView)
├── docs/                    ER-диаграмма, список эндпоинтов, Postman-коллекция
└── scripts/                 генераторы документации и seed-данных
```

## Запуск

### 1. MySQL

Нужен MySQL 8+ на `localhost:3306`. База `techshop` создаётся автоматически, таблицы и каталог создаёт Flyway.

```bash
brew install mysql && brew services start mysql      # macOS
```

Подключение настраивается переменными окружения (значения по умолчанию в скобках):
`DB_URL` (`jdbc:mysql://localhost:3306/techshop…`), `DB_USER` (`root`), `DB_PASSWORD` (пусто),
`PORT` (`8080`), `ADMIN_PASSWORD` (`Admin12345`), `DEMO_DATA` (`true`).

### 2. Сервер

```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)     # или путь к JDK 21
./mvnw spring-boot:run
```

Магазин откроется на http://localhost:8080. Для сборки jar: `./mvnw package`, затем `java -jar target/techshop-0.0.1-SNAPSHOT.jar`.

### 3. Тесты

```bash
cd backend && ./mvnw test
```

Тесты используют H2 в режиме совместимости с MySQL, поэтому сервер MySQL для них не нужен.

### 4. Приложение для iPhone

Нужен Xcode 16+. Проект генерируется из `ios/project.yml` (XcodeGen), готовый `TechShop.xcodeproj` уже лежит в папке.

```bash
cd ios
open TechShop.xcodeproj        # выбрать симулятор iPhone → Run
```

Из терминала:

```bash
xcodebuild -project TechShop.xcodeproj -scheme TechShop -destination 'platform=iOS Simulator,name=iPhone 17' -derivedDataPath build/dd build
xcrun simctl install booted build/dd/Build/Products/Debug-iphonesimulator/TechShop.app
xcrun simctl launch booted kz.techshop.web
```

В симуляторе приложение подключается к `http://localhost:8080`. На реальном iPhone откройте настройки подключения
(на экране ошибки кнопка «Адрес сервера» или долгое нажатие тремя пальцами) и укажите IP компьютера, например `http://192.168.1.10:8080`.
Телефон и компьютер должны быть в одной Wi-Fi сети.

## Демо-аккаунты

Тестовые данные, реальных паролей здесь нет.

| Роль | Email | Пароль |
|---|---|---|
| Администратор | admin@techshop.local | Admin12345 (или `ADMIN_PASSWORD`) |
| Покупатель | demo@techshop.local | Demo12345 |
| Покупатель | timur@techshop.local | Demo12345 |

Промокоды в демо-данных: `WELCOME10` (−10 %), `TECH5000` (−5 000 ₸ при заказе от 50 000 ₸) и другие (экран «Промокоды»).

## Основная ER-диаграмма

Ниже ядро схемы: покупатели, каталог, корзина, заказы и склад. Корзина привязана к владельцу через `owner_key` (`u:<id>` для аккаунта или `g:<uuid>` для гостя), поэтому внешнего ключа на `users` у неё нет. Все 31 таблица есть в [docs/er-diagram.md](docs/er-diagram.md).

```mermaid
erDiagram
  users ||--o{ orders : "user_id"
  users ||--o{ addresses : "user_id"
  users ||--o{ reviews : "user_id"
  users ||--o{ bonus_entries : "user_id"
  categories ||--o{ products : "category"
  products ||--o{ product_specs : "product_id"
  products ||--o{ cart_items : "product_id"
  products ||--o{ order_lines : "product_id"
  products ||--o{ stock_movements : "product_id"
  orders ||--o{ order_lines : "order_id"
  orders ||--o{ order_status_history : "order_id"
  offers ||--o{ offer_uses : "offer_id"
  orders ||--o{ offer_uses : "order_id"

  users { bigint id PK
    varchar email
    varchar password_hash
    varchar role }
  categories { varchar code PK
    varchar name_ru }
  products { bigint id PK
    varchar category FK
    varchar name
    bigint price
    int stock
    int discount }
  cart_items { bigint id PK
    varchar owner_key
    bigint product_id FK
    int quantity }
  orders { bigint id PK
    bigint user_id FK
    varchar stage
    varchar payment
    bigint total }
  order_lines { bigint id PK
    bigint order_id FK
    bigint product_id FK
    int quantity
    bigint unit_price }
  order_status_history { bigint id PK
    bigint order_id FK
    varchar stage
    datetime created_at }
  stock_movements { bigint id PK
    bigint product_id FK
    int delta
    varchar kind }
  offers { bigint id PK
    varchar code
    varchar effect
    bigint amount }
  offer_uses { bigint id PK
    bigint offer_id FK
    bigint order_id FK }
  addresses { bigint id PK
    bigint user_id FK }
  reviews { bigint id PK
    bigint user_id FK }
  bonus_entries { bigint id PK
    bigint user_id FK
    bigint amount }
  product_specs { bigint product_id FK
    varchar spec_key }
```

## REST API (основное)

Полный список из 89 эндпоинтов: [docs/endpoints.md](docs/endpoints.md). Postman-коллекция: [docs/TechShop.postman_collection.json](docs/TechShop.postman_collection.json)
(сначала выполните `Auth / POST /api/auth/login`, токен сохранится в переменную).

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| POST | `/api/auth/register` | все | регистрация, 201 |
| POST | `/api/auth/login` | все | вход, возвращает Bearer-токен |
| GET | `/api/catalog/products` | все | каталог: `q`, `category`, `brand`, `min`, `max`, `sort`, `spec.*` |
| GET | `/api/catalog/products/{id}` | все | карточка товара, 404 если нет |
| GET/POST/PUT/DELETE | `/api/cart`, `/api/cart/{productId}` | гость и покупатель | корзина, 409 при нехватке остатка |
| POST | `/api/quote` | все | расчёт итога: скидки, промокод, бонусы, доставка, подпись расчёта |
| POST | `/api/orders` | покупатель | оформление `{checkout, signature}`, 201; 409 `stock` / `quoteChanged` |
| GET | `/api/orders`, `/api/orders/{id}` | покупатель | история и детали заказа |
| POST | `/api/orders/{id}/pay`, `/cancel` | покупатель | симуляция оплаты, отмена с возвратом остатков |
| GET | `/api/admin/dashboard?period=` | админ | статистика для Chart.js |
| POST/PUT/DELETE | `/api/admin/products/**` | админ | товары, характеристики, складские операции |
| POST | `/api/admin/orders/{id}/advance` | админ | следующий статус заказа |

Ошибки возвращаются в JSON `{"error": "<код>", "fields": {...}}`. Коды переведены в интерфейсе на три языка.

| Статус | Когда |
|---|---|
| 400 | неверные данные (`validation`, `invalidOffer`, …) |
| 401 | нет токена или неверный пароль (`loginRequired`, `invalidLogin`) |
| 403 | не та роль (`adminOnly`, `customerOnly`) |
| 404 | не найдено (`orderMissing`, `unavailable`, …) |
| 409 | конфликт: не хватает товара, изменилась цена, повторная операция |

## Безопасность

- Пароли хранятся как BCrypt-хэш (cost 10).
- Токены случайные (256 бит). В базе хранится только SHA-256 хэш токена, срок действия 30 дней, при выходе токен удаляется.
- `/api/admin/**` доступен только роли ADMIN. Покупатель видит только свои заказы, обращения и возвраты.
- Корзина гостя хранится на сервере под случайным `X-Guest-Id`. При входе она объединяется с корзиной аккаунта.
- Журнал действий администратора в MySQL нельзя изменить: триггеры в `mysql/V3__audit_immutable.sql`.

## Как работает защита от перепродажи

`OrderService.placeOrder` выполняется в одной транзакции:

1. Берёт id товаров из корзины и блокирует эти строки `products` через `PESSIMISTIC_WRITE` (`SELECT … FOR UPDATE`), всегда в порядке возрастания id, чтобы не было взаимных блокировок.
2. Проверяет остатки уже под блокировкой. Если товара не хватает, возвращает 409 `stock`.
3. Заново считает итог и сравнивает подпись с той, что видел покупатель. Если цена или скидка изменились, возвращает 409 `quoteChanged`.
4. Списывает остатки и пишет движение в `stock_movements`.

`OversellingTest` запускает 6 параллельных покупок товара с остатком 2. Успешны ровно 2 заказа, остаток не уходит в минус.

## Тесты (23)

| Класс | Что проверяет |
|---|---|
| `CheckoutServiceTest` (10) | итог с промокодом, стоимость доставки по городу, неверный промокод, списание остатков и журнал, лимит корзины по остатку, товар закончился после добавления в корзину, изменение цены требует подтверждения, отмена возвращает остатки, начисление бонусов после доставки, покупатель не видит чужой заказ |
| `OversellingTest` (3 повтора) | параллельные покупки не уводят остаток в минус |
| `ApiSecurityTest` (8, MockMvc) | каталог доступен без входа, 401 в админке без токена, 403 для покупателя в админке, администратор получает статистику, 401 при неверном пароле, 400 со списком ошибочных полей при регистрации, 404 для несуществующего товара, гостевая корзина по `X-Guest-Id` |
| `MoneyTest` (2) | процент округляется до целого тиына, распределение скидки по строкам не теряет ни тиына |

## Пример для защиты: условие скидки

Задача: «добавить условие скидки и проверить итог заказа».

1. Под администратором откройте «Управление акциями» → «Создать акцию». Например: 7 % на категорию «Мыши» или промокод с минимальной суммой заказа.
2. Положите товар в корзину и откройте «Оформление»: строка «Скидка» и итог пересчитываются на сервере (`POST /api/quote`).
3. В коде условия скидок проверяет `PricingService.matches` / `itemMatches`, суммы считает `PricingService.quote`.
   Новое условие добавляется туда, а проверяется тестом по образцу `CheckoutServiceTest.couponDiscountIsAppliedToTheOrderTotal`
   (ожидаемая сумма = товары − скидка + доставка).

Деньги везде хранятся в тиынах (`long`, 1 ₸ = 100 тиын), поэтому ошибок округления `double` нет.

## Использованные AI-инструменты

- **Claude Code** (модель Claude Opus): помогал переносить React Native приложение на Spring Boot и HTML/CSS/JS, писать тесты, Swift-оболочку, документацию и Postman-коллекцию. Весь код проверен запуском тестов, ручным прохождением экранов в браузере и в симуляторе iPhone.
