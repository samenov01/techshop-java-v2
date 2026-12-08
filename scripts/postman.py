"""Builds docs/TechShop.postman_collection.json from the controllers (via docs.py) plus sample bodies."""
import json, subprocess, pathlib, re
here = pathlib.Path(__file__).resolve().parent
rows = subprocess.run(['python3', str(here / 'docs.py'), 'api'], capture_output=True, text=True).stdout.strip().split('\n')
bodies = {
    'POST /api/auth/register': {'name': 'Новый покупатель', 'phone': '+7 700 000 00 00', 'email': '{{$randomEmail}}', 'password': 'Customer123'},
    'POST /api/auth/login': {'email': '{{email}}', 'password': '{{password}}'},
    'PUT /api/auth/me': {'name': 'Айгерим Демо', 'phone': '+7 701 000 00 01'},
    'POST /api/cart': {'productId': 1, 'quantity': 1},
    'PUT /api/cart/{productId}': {'quantity': 2},
    'POST /api/quote': {'code': 'WELCOME10', 'spend': 0, 'city': 'Алматы', 'method': 'pickup', 'addressId': None, 'tender': 'cardDemo'},
    'POST /api/orders': {'checkout': {'code': 'WELCOME10', 'spend': 0, 'city': 'Алматы', 'method': 'pickup', 'addressId': None, 'tender': 'cardDemo'}, 'signature': '{{signature}}'},
    'POST /api/orders/{id}/cancel': {'expected': 'created'},
    'POST /api/orders/{id}/reviews': {'productId': 1, 'rating': 5, 'text': 'Отличный товар'},
    'POST /api/addresses': {'city': 'Алматы', 'street': 'Абая', 'house': '10', 'apartment': '', 'entrance': '', 'floor': '', 'note': ''},
    'PUT /api/addresses/{id}': {'city': 'Алматы', 'street': 'Абая', 'house': '12', 'apartment': '', 'entrance': '', 'floor': '', 'note': ''},
    'POST /api/tickets': {'message': 'Где мой заказ?', 'orderId': None, 'topic': 'delivery'},
    'POST /api/tickets/{id}/messages': {'body': 'Спасибо!'},
    'POST /api/returns': {'orderId': 1, 'productId': 1, 'quantity': 1, 'kind': 'refund', 'reason': 'Не подошёл', 'description': ''},
    'POST /api/admin/products': {'product': {'category': 'mice', 'name': 'Тестовая мышь', 'description': 'Описание', 'descriptionKk': '', 'descriptionEn': '',
        'price': 1500000, 'stock': 5, 'discount': 0, 'sku': 'TS-TEST-1', 'model': 'T1', 'subcategory': '', 'cost': 900000, 'warrantyMonths': 12, 'minStock': 2, 'image': ''}, 'reason': 'Новый товар'},
    'PUT /api/admin/products/{id}/active': {'active': False, 'reason': 'Снят с продажи'},
    'PUT /api/admin/products/{id}/specs': {'specs': {'dpi': '32000'}, 'order': ['dpi']},
    'POST /api/admin/products/{id}/stock': {'operation': 'receipt', 'quantity': 10, 'reason': 'Поставка'},
    'POST /api/admin/orders/{id}/advance': {'expected': 'created'},
    'POST /api/admin/orders/{id}/cancel': {'expected': 'created'},
    'POST /api/admin/returns/{id}/{action}': {'note': 'Проверено', 'condition': 'sellable'},
    'POST /api/admin/compensations': {'userId': 2, 'kind': 'bonus', 'amount': 100000, 'reason': 'Задержка доставки', 'orderId': None, 'ticketId': None,
        'productId': None, 'quantity': 1, 'requestKey': '{{$guid}}'},
    'POST /api/admin/customers/{id}/notes': {'body': 'Предпочитает самовывоз'},
    'POST /api/admin/customers/{id}/offers': {'code': 'VIP15', 'effect': 'percent', 'amount': 15, 'itemScope': 'all', 'itemTarget': '', 'minimum': 0,
        'starts': None, 'ends': None, 'maxUses': 1, 'singleUse': True, 'active': True, 'title': 'Персональная скидка'},
    'PUT /api/admin/reviews/{id}/reply': {'body': 'Спасибо за отзыв!'},
    'POST /api/admin/tickets/{id}/messages': {'body': 'Здравствуйте! Уже проверяем.'},
    'PUT /api/admin/tickets/{id}': {'status': 'inProgress', 'priority': 'high'},
    'POST /api/admin/offers': {'title': 'Скидка 7% на мыши', 'code': None, 'effect': 'percent', 'amount': 7, 'scope': 'category', 'target': 'mice',
        'starts': None, 'ends': None, 'minimum': 0, 'maxUses': 0, 'active': True, 'itemScope': 'all', 'itemTarget': '', 'perUserLimit': 0},
    'PUT /api/admin/offers/{id}/active': {'active': False},
    'PUT /api/admin/bonus-rules': {'bonusRate': 3, 'bonusMinimum': 100000, 'bonusCap': 5000000, 'reviewBonus': 50000},
}
queries = {'GET /api/catalog/products': [('q', 'logitech'), ('category', ''), ('sort', 'priceAsc'), ('min', ''), ('max', '')],
           'GET /api/admin/dashboard': [('period', 'month30')], 'GET /api/admin/finance': [('period', 'month30')]}
samples = {'id': '1', 'productId': '1', 'action': 'review'}
folders = {}
for row in rows:
    verb, path, code, group = [c.strip().strip('`') for c in row.strip('|').split('|')]
    key = f'{verb} {path}'
    url = re.sub(r'\{(\w+)\}', lambda m: samples.get(m.group(1), '1'), path)
    tests = [f'pm.test("status {code}", () => pm.response.to.have.status({code}));']
    if key == 'POST /api/auth/login':
        tests.append('pm.collectionVariables.set("token", pm.response.json().token);')
    if key == 'POST /api/quote':
        tests.append('pm.collectionVariables.set("signature", pm.response.json().signature);')
    request = {'method': verb, 'header': [{'key': 'X-Guest-Id', 'value': '{{guestId}}'}],
               'url': {'raw': '{{baseUrl}}' + url, 'host': ['{{baseUrl}}'], 'path': url.strip('/').split('/')}}
    if key in queries:
        request['url']['query'] = [{'key': k, 'value': v} for k, v in queries[key]]
        request['url']['raw'] += '?' + '&'.join(f'{k}={v}' for k, v in queries[key])
    if key in bodies or verb in ('POST', 'PUT'):
        request['header'].append({'key': 'Content-Type', 'value': 'application/json'})
        request['body'] = {'mode': 'raw', 'raw': json.dumps(bodies.get(key, {}), ensure_ascii=False, indent=2)}
    if path.startswith('/api/auth/register') or path.startswith('/api/auth/login'):
        request['auth'] = {'type': 'noauth'}
    folders.setdefault(group, []).append({'name': key, 'request': request, 'event': [{'listen': 'test', 'script': {'exec': tests}}]})

negative = [
    ('Admin without token → 401', 'GET', '/api/admin/dashboard', None, 401, {'type': 'noauth'}),
    ('Wrong password → 401', 'POST', '/api/auth/login', {'email': 'demo@techshop.local', 'password': 'wrong-password'}, 401, {'type': 'noauth'}),
    ('Invalid registration → 400', 'POST', '/api/auth/register', {'name': '', 'phone': '', 'email': 'not-an-email', 'password': '1'}, 400, {'type': 'noauth'}),
    ('More than stock → 409', 'PUT', '/api/cart/1', {'quantity': 99999}, 409, None),
    ('Unknown product → 404', 'GET', '/api/catalog/products/999999', None, 404, None),
]
neg_items = []
for name, verb, path, body, code, auth in negative:
    req = {'method': verb, 'header': [{'key': 'X-Guest-Id', 'value': '{{guestId}}'}, {'key': 'Content-Type', 'value': 'application/json'}],
           'url': {'raw': '{{baseUrl}}' + path, 'host': ['{{baseUrl}}'], 'path': path.strip('/').split('/')}}
    if body is not None:
        req['body'] = {'mode': 'raw', 'raw': json.dumps(body, ensure_ascii=False, indent=2)}
    if auth:
        req['auth'] = auth
    neg_items.append({'name': name, 'request': req, 'event': [{'listen': 'test', 'script': {'exec': [f'pm.test("status {code}", () => pm.response.to.have.status({code}));']}}]})

LAST = ['DELETE /api/cart/{productId}', 'DELETE /api/cart', 'POST /api/auth/logout']
for items in folders.values():
    items.sort(key=lambda i: LAST.index(re.sub(r'/1$', '/{productId}', i['name'])) + 1 if re.sub(r'/1$', '/{productId}', i['name']) in LAST else 0)

collection = {
    'info': {'name': 'TechShop REST API', 'schema': 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
             'description': 'Spring Boot backend of TechShop. Run "Auth / POST /api/auth/login" first: the token is saved to {{token}}. '
                            'For admin requests set email/password to the admin demo account.'},
    'auth': {'type': 'bearer', 'bearer': [{'key': 'token', 'value': '{{token}}', 'type': 'string'}]},
    'variable': [{'key': 'baseUrl', 'value': 'http://localhost:8080'}, {'key': 'email', 'value': 'demo@techshop.local'},
                 {'key': 'password', 'value': 'Demo12345'}, {'key': 'token', 'value': ''}, {'key': 'signature', 'value': ''},
                 {'key': 'guestId', 'value': 'postman-guest-0001'}],
    'item': [{'name': g, 'item': items} for g, items in folders.items()] + [{'name': 'Negative cases', 'item': neg_items}],
}
out = here.parent / 'docs' / 'TechShop.postman_collection.json'
out.write_text(json.dumps(collection, ensure_ascii=False, indent=2))
print(out, sum(len(i) for i in folders.values()) + len(neg_items), 'requests')
