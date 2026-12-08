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
  serverAuth: ['Вход по email и паролю. Сессия хранится на сервере, пароль — только в виде BCrypt-хэша.', 'Email және құпиясөз арқылы кіру. Сессия серверде сақталады, құпиясөз тек BCrypt-хэш түрінде.', 'Sign in with email and password. Sessions live on the server; passwords are stored only as BCrypt hashes.'],
  demoAccounts: ['Демо-аккаунты (тестовые данные)', 'Демо-аккаунттар (сынақ деректері)', 'Demo accounts (test data)'],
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
  const entry = labels[key] || extra[key];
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
