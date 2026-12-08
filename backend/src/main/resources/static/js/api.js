// REST client. Every screen loads its data from the Spring Boot API with fetch() and JSON.
const TOKEN = 'techshop.token';
const GUEST = 'techshop.guest';

export class ApiError extends Error {
  constructor(code, status, fields) {
    super(code);
    this.code = code;
    this.status = status;
    this.fields = fields || {};
  }
}

/** A random device id: a guest's cart, favorites and comparison list are kept on the server under it. */
export function guestId() {
  let id = localStorage.getItem(GUEST);
  if (!id) {
    id = (crypto.randomUUID ? crypto.randomUUID() : 'g' + Date.now().toString(36) + Math.random().toString(36).slice(2, 12));
    localStorage.setItem(GUEST, id);
  }
  return id;
}

export const token = {
  get: () => localStorage.getItem(TOKEN),
  set: value => (value ? localStorage.setItem(TOKEN, value) : localStorage.removeItem(TOKEN)),
};

export async function api(path, { method = 'GET', body, query } = {}) {
  const url = new URL('/api' + path, location.origin);
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== null && value !== '' && value !== false) url.searchParams.set(key, value);
    }
  }
  const headers = { Accept: 'application/json', 'X-Guest-Id': guestId() };
  const auth = token.get();
  if (auth) headers.Authorization = 'Bearer ' + auth;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError('networkError', 0);
  }
  if (response.status === 204) return null;
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) {
    if (response.status === 401 && auth && path !== '/auth/login') token.set(null);
    throw new ApiError(data?.error || 'serverError', response.status, data?.fields);
  }
  return data;
}

export const get = (path, query) => api(path, { query });
export const post = (path, body, query) => api(path, { method: 'POST', body: body ?? {}, query });
export const put = (path, body) => api(path, { method: 'PUT', body: body ?? {} });
export const del = path => api(path, { method: 'DELETE' });
