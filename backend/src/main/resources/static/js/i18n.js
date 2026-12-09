// Translations (ru / kk / en), money and date formatting, carried over from the mobile app.
import { labels } from './labels.js';

const extra = {
  networkError: ['Сервер недоступен. Проверьте подключение.', 'Сервер қолжетімсіз. Байланысты тексеріңіз.', 'Server unreachable. Check the connection.'],
  serverError: ['Ошибка сервера. Попробуйте ещё раз.', 'Сервер қатесі. Қайталап көріңіз.', 'Server error. Please try again.'],
  validation: ['Проверьте заполненные поля.', 'Толтырылған өрістерді тексеріңіз.', 'Check the highlighted fields.'],
  constraint: ['Данные нарушают ограничение базы данных.', 'Деректер дерекқор шектеуін бұзады.', 'The data violates a database constraint.'],
  busy: ['Операция занята другим запросом. Повторите.', 'Операция басқа сұраумен бос емес. Қайталаңыз.', 'Busy with another request. Try again.'],
  notFound: ['Не найдено.', 'Табылмады.', 'Not found.'],
  priceAsc: ['Сначала дешевле', 'Алдымен арзанырақ', 'Price low to high'],
  priceDesc: ['Сначала дороже', 'Алдымен қымбатырақ', 'Price high to low'],
  sortRating: ['По рейтингу', 'Рейтинг бойынша', 'Top rated'],
  newest: ['Сначала новые', 'Алдымен жаңалары', 'Newest first'],
  serverAddress: ['Адрес сервера', 'Сервер мекенжайы', 'Server address'],
  apiDocs: ['REST API', 'REST API', 'REST API'],
  password: ['Пароль', 'Құпиясөз', 'Password'],
  dashboard: ['Аналитика', 'Талдау', 'Analytics'],
  adminTab: ['Админка', 'Басқару', 'Admin'],
  find: ['Поиск', 'Іздеу', 'Search'],
  free: ['Бесплатно', 'Тегін', 'Free'],
  auditSearch: ['Поиск по журналу', 'Журнал бойынша іздеу', 'Search the log'],
  checkoutTitle: ['Оформление заказа', 'Тапсырысты рәсімдеу', 'Checkout'],
  deliveryCity: ['Город доставки', 'Жеткізу қаласы', 'Delivery city'],
  bonusesOnDelivery: ['Бонусы после получения', 'Алғаннан кейінгі бонустар', 'Bonuses after delivery'],
  signInHint: ['Войдите, чтобы оформлять заказы, копить бонусы и следить за доставкой.', 'Тапсырыс беру, бонус жинау және жеткізуді қадағалау үшін кіріңіз.', 'Sign in to place orders, collect bonuses and track deliveries.'],
  signUpHint: ['Создайте аккаунт: корзина и избранное сохранятся.', 'Аккаунт ашыңыз: себет пен таңдаулылар сақталады.', 'Create an account: your cart and favorites are kept.'],
  demoAccountsHint: ['Нажмите, чтобы подставить данные', 'Деректерді қою үшін басыңыз', 'Tap to fill in'],
  account: ['Аккаунт', 'Аккаунт', 'Account'],
  appVersion: ['TechShop · версия 1.0', 'TechShop · 1.0 нұсқасы', 'TechShop · version 1.0'],
  copyCode: ['Скопировать промокод', 'Промокодты көшіру', 'Copy code'],
  entity_order: ['Заказ', 'Тапсырыс', 'Order'],
  entity_product: ['Товар', 'Тауар', 'Product'],
  entity_ticket: ['Обращение', 'Өтініш', 'Ticket'],
  entity_review: ['Отзыв', 'Пікір', 'Review'],
  entity_user: ['Покупатель', 'Сатып алушы', 'Customer'],
  entity_offer: ['Акция', 'Акция', 'Offer'],
  entity_return: ['Возврат', 'Қайтару', 'Return'],
  entity_loyalty: ['Лояльность', 'Адалдық', 'Loyalty'],
  entity_settings: ['Настройки', 'Баптаулар', 'Settings'],
  audit_orderPayment: ['Оплата заказа', 'Тапсырыс төлемі', 'Order payment'],
  audit_orderStatus: ['Статус заказа', 'Тапсырыс мәртебесі', 'Order status'],
  audit_supportReply: ['Ответ в поддержке', 'Қолдау жауабы', 'Support reply'],
  audit_compensation: ['Компенсация', 'Өтемақы', 'Compensation'],
  audit_customerNote: ['Заметка о клиенте', 'Клиент туралы жазба', 'Customer note'],
  audit_productCreate: ['Товар создан', 'Тауар құрылды', 'Product created'],
  audit_productEdit: ['Товар изменён', 'Тауар өзгертілді', 'Product edited'],
  audit_priceChange: ['Цена изменена', 'Баға өзгертілді', 'Price changed'],
  audit_productShow: ['Товар показан', 'Тауар көрсетілді', 'Product shown'],
  audit_productHide: ['Товар скрыт', 'Тауар жасырылды', 'Product hidden'],
  audit_specsChange: ['Характеристики изменены', 'Сипаттамалар өзгертілді', 'Specs changed'],
  audit_reviewReply: ['Ответ на отзыв', 'Пікірге жауап', 'Review reply'],
  audit_reviewReplyEdit: ['Ответ на отзыв изменён', 'Пікірге жауап өзгертілді', 'Review reply edited'],
  audit_reviewReplyDelete: ['Ответ на отзыв удалён', 'Пікірге жауап жойылды', 'Review reply deleted'],
  audit_ticketStatus: ['Статус обращения', 'Өтініш мәртебесі', 'Ticket status'],
  audit_ticketPriority: ['Приоритет обращения', 'Өтініш басымдығы', 'Ticket priority'],
  audit_bonusRules: ['Правила бонусов', 'Бонус ережелері', 'Bonus rules'],
  audit_loyaltyRules: ['Уровни лояльности', 'Адалдық деңгейлері', 'Loyalty levels'],
  audit_offerCreate: ['Акция создана', 'Акция құрылды', 'Offer created'],
  audit_offerEdit: ['Акция изменена', 'Акция өзгертілді', 'Offer edited'],
  audit_personalOffer: ['Персональное предложение', 'Жеке ұсыныс', 'Personal offer'],
  audit_returnApprove: ['Возврат одобрен', 'Қайтару мақұлданды', 'Return approved'],
  audit_return: ['Возврат', 'Қайтару', 'Return'],
  audit_stock: ['Склад', 'Қойма', 'Stock'],
  serverAuth: ['Вход по email и паролю. Сессия хранится на сервере, пароль — только в виде BCrypt-хэша.', 'Email және құпиясөз арқылы кіру. Сессия серверде сақталады, құпиясөз тек BCrypt-хэш түрінде.', 'Sign in with email and password. Sessions live on the server; passwords are stored only as BCrypt hashes.'],
  demoAccounts: ['Демо-аккаунты', 'Демо-аккаунттар', 'Demo accounts'],
    goodsTotal: ['Товары', 'Тауарлар', 'Items'],
  addAllToCart: ['Добавить в корзину', 'Себетке қосу', 'Add to cart'],
  searchShort: ['Поиск товаров', 'Тауарларды іздеу', 'Search products'],
  searchCity: ['Найти город', 'Қаланы табу', 'Find a city'],
  searchProducts: ['Название, бренд или артикул', 'Атауы, бренді немесе артикулы', 'Name, brand or SKU'],
  searchOrders: ['Номер заказа или email', 'Тапсырыс нөмірі немесе email', 'Order number or email'],
  favoritesEmpty: ['В избранном пока пусто', 'Таңдаулыларда әзірге бос', 'No favorites yet'],
  favoritesHint: ['Нажмите на сердечко у товара, чтобы сохранить его здесь.', 'Тауарды осында сақтау үшін жүрекшені басыңыз.', 'Tap the heart on a product to keep it here.'],
  compareEmptyTitle: ['Сравнение пусто', 'Салыстыру бос', 'Nothing to compare'],
  cartHint: ['Добавьте товары из каталога — они появятся здесь.', 'Каталогтан тауар қосыңыз — олар осында шығады.', 'Add products from the catalog and they will show up here.'],
  nothingHint: ['Попробуйте другой запрос или сбросьте фильтры.', 'Басқа сұрауды көріңіз немесе сүзгілерді тастаңыз.', 'Try another search or reset the filters.'],
  resetSearch: ['Сбросить поиск', 'Іздеуді тастау', 'Clear search'],
  personalOffersHint: ['Здесь появятся скидки, которые магазин подготовит лично для вас.', 'Мұнда дүкен сізге арнап дайындаған жеңілдіктер шығады.', 'Discounts the store prepares just for you will appear here.'],
  passwordRule: ['Не короче 8 символов.', 'Кемінде 8 таңба.', 'At least 8 characters.'],
  discountOff: ['Скидка', 'Жеңілдік', 'Discount'],
  fromAmount: ['Заказ от', 'Тапсырыс сомасы', 'Orders from'],
  validUntil: ['до', 'дейін', 'until'],
  noMinimum: ['Без минимальной суммы', 'Ең төмен сомасыз', 'No minimum order'],
  dateFromShort: ['С даты', 'Басталу күні', 'From'],
  dateToShort: ['По дату', 'Аяқталу күні', 'To'],
  descriptionKk: ['Описание (қазақша)', 'Сипаттама (қазақша)', 'Description (Kazakh)'],
  descriptionEn: ['Описание (English)', 'Сипаттама (English)', 'Description (English)'],
  levelsOn: ['Многоуровневая программа', 'Көпдеңгейлі бағдарлама', 'Tiered program'],
    personalOfferShort: ['Персональное предложение', 'Жеке ұсыныс', 'Personal offer'],
    categories: ['Категории', 'Санаттар', 'Categories'],
    seeAll: ['Все', 'Барлығы', 'See All'],
    useBonuses: ['Списать бонусы', 'Бонустарды жұмсау', 'Use bonuses'],
    placeOrder: ['Оформить заказ', 'Тапсырыс беру', 'Place order'],
    orderHelp: ['Помощь с заказом', 'Тапсырыс бойынша көмек', 'Help with this order'],
  initialStock: ['Начальный остаток, шт.', 'Бастапқы қалдық, дана', 'Initial stock, pcs'],
  reasonLabel: ['Причина', 'Себебі', 'Reason'],
  usedTimes: ['Использований', 'Қолданылды', 'Uses'],
  copied: ['Скопировано', 'Көшірілді', 'Copied'],
  status: ['Статус', 'Мәртебе', 'Status'],
  available: ['Доступно', 'Қолжетімді', 'Available'],
  refundQuote: ['Расчёт возврата', 'Қайтару есебі', 'Refund calculation'],
  image: ['Изображение (URL)', 'Сурет (URL)', 'Image (URL)'],
  invalidAmount: ['Неверная сумма или число', 'Сома немесе сан қате', 'Invalid amount or number'],
  offerScope: ['Кому доступна акция', 'Акция кімге қолжетімді', 'Who can use the offer'],
  clearCart: ['Очистить корзину', 'Себетті тазалау', 'Clear cart'],
  orderPlaced: ['Заказ оформлен', 'Тапсырыс рәсімделді', 'Order placed'],
  pickupHint: ['Самовывоз из магазина TechShop в вашем городе', 'Қалаңыздағы TechShop дүкенінен алып кету', 'Pick up at the TechShop store in your city'],
  reviewText: ['Текст отзыва', 'Пікір мәтіні', 'Review text'],
  review: ['Отзыв', 'Пікір', 'Review'],
  reviewSaved: ['Спасибо за отзыв!', 'Пікіріңізге рахмет!', 'Thanks for your review!'],
  thanks: ['Спасибо!', 'Рахмет!', 'Thank you!'],
  addedToCart: ['Добавлено в корзину', 'Себетке қосылды', 'Added to cart'],
  verifiedPurchase: ['Подтверждённая покупка', 'Расталған сатып алу', 'Verified purchase'],
};

let index = 0;
export const languages = ['ru', 'kk', 'en'];
export function setLanguage(lang) {
  index = Math.max(0, languages.indexOf(lang));
  document.documentElement.lang = languages[index];
}
export const language = () => languages[index];

export function has(key) {
  return Object.prototype.hasOwnProperty.call(labels, key) || Object.prototype.hasOwnProperty.call(extra, key);
}
export function t(key) {
  const entry = extra[key] || labels[key];
  return entry ? entry[index] ?? entry[0] : String(key);
}

const NBSP = ' ';
/** 2549150 tiyn → "25 491,50 ₸" (ru/kk) or "25,491.50 ₸" (en). */
export function money(amount) {
  const value = Number.isFinite(amount) ? Math.round(amount) : 0;
  const abs = Math.abs(value);
  const whole = String(Math.floor(abs / 100));
  const cents = abs % 100;
  const [group, decimal] = index === 2 ? [',', '.'] : [NBSP, ','];
  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, group);
  const fraction = cents ? decimal + String(cents).padStart(2, '0') : '';
  return (value < 0 ? '−' : '') + grouped + fraction + NBSP + '₸';
}

/** Parses "12 990,50" into tiyn; NaN when invalid. */
export function parseMoney(text) {
  const normalized = String(text).trim().replace(/\s/g, '').replace(',', '.');
  if (!/^\d+(\.\d{0,2})?$/.test(normalized)) return NaN;
  return Math.round(Number(normalized) * 100);
}
export const tenge = amount => (amount / 100).toFixed(2).replace(/\.00$/, '');

const months = {
  ru: ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'],
  kk: ['қаңтар', 'ақпан', 'наурыз', 'сәуір', 'мамыр', 'маусым', 'шілде', 'тамыз', 'қыркүйек', 'қазан', 'қараша', 'желтоқсан'],
  en: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'],
};
export function dateLabel(date, withTime = false) {
  const value = new Date(date);
  if (Number.isNaN(value.getTime())) return date || '';
  const lang = language();
  const day = value.getDate(), month = months[lang][value.getMonth()], year = value.getFullYear();
  const text = lang === 'en' ? `${month} ${day}, ${year}` : lang === 'kk' ? `${day} ${month} ${year} ж.` : `${day} ${month} ${year}`;
  if (!withTime) return text;
  return `${text}, ${String(value.getHours()).padStart(2, '0')}:${String(value.getMinutes()).padStart(2, '0')}`;
}

/** Name in the interface language from an object with nameRu/nameKk/nameEn. */
export const localName = item => (item ? [item.nameRu, item.nameKk, item.nameEn][index] || item.nameRu : '');
export const description = p => [p.description, p.descriptionKk, p.descriptionEn][index] || p.description;

// Discount percent with one decimal, in the current locale's separator.
export const pct = d => (Math.round(d * 10) / 10).toString().replace('.', language() === 'en' ? '.' : ',');
