// Entry point: registers every screen and starts the app.
import { shop, boot, isAdmin } from './shop.js';
import * as store from './screens/store.js';
import * as orders from './screens/orders.js';
import * as account from './screens/account.js';
import * as admin from './screens/admin.js';

Object.assign(shop.screens, {
  home: store.home,
  catalog: store.catalog,
  favorites: store.catalog,
  product: store.product,
  chooseCity: store.chooseCity,
  compare: store.compareScreen,
  compatibility: store.compatibility,

  cart: orders.cart,
  checkout: orders.checkout,
  orders: orders.orders,
  order: orders.order,

  profile: account.profile,
  signIn: account.signIn,
  addresses: account.addresses,
  loyalty: account.loyalty,
  notifications: account.notifications,
  coupons: account.coupons,
  personalOffers: account.personalOffers,
  support: route => (isAdmin() ? admin.adminSupport(route) : account.support(route)),
  ticket: account.ticket,
  myReturns: account.myReturns,
  return: account.returnDetail,
  returnAdmin: account.returnDetail,
  requestReturn: account.requestReturn,

  adminPanel: admin.adminPanel,
  dashboard: admin.dashboard,
  financeTitle: admin.financeTitle,
  manageProducts: admin.manageProducts,
  editProduct: admin.editProduct,
  warehouse: admin.warehouse,
  manageOrders: admin.manageOrders,
  deliveryBoard: admin.deliveryBoard,
  customers: admin.customers,
  adminReviews: admin.adminReviews,
  offers: admin.offers,
  bonusSystem: admin.bonusSystem,
  loyaltyLevels: admin.loyaltyLevels,
  returnsTitle: admin.returnsTitle,
  compensations: admin.compensations,
  auditLog: admin.auditLog,
  settings: admin.settings,
});

boot();
