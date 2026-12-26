import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';

import jwt from 'jsonwebtoken';

import { createApp } from '../src/http.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

const SECRET = 'un_secret_de_test_assez_long_pour_hs512_un_secret_de_test_assez_long_pour_hs512';
const store = memoryStore();
let server;
let base;

const token = (sub, secret = SECRET, options = {}) =>
  jwt.sign({ sub, roles: ['ROLE_STUDENT'] }, secret, { algorithm: 'HS512', expiresIn: '1h', ...options });

async function call(path, { method = 'GET', auth } = {}) {
  const res = await fetch(base + path, { method, headers: auth ? { Authorization: `Bearer ${auth}` } : {} });
  const text = await res.text();
  return { status: res.status, body: text ? JSON.parse(text) : null };
}

before(async () => {
  for (let i = 1; i <= 3; i++) {
    await store.insertIfNew({ eventId: `e${i}`, recipientUserId: 'student-1', type: 'NEW_JOB_MATCH', title: `Titre ${i}`,
      message: 'm', isRead: false, createdAt: new Date(2026, 11, 6, 10, i), data: {} });
  }
  await store.insertIfNew({ eventId: 'e9', recipientUserId: 'student-2', type: 'NEW_JOB_MATCH', title: 'Autre étudiant',
    message: 'm', isRead: false, createdAt: new Date(), data: {} });

  const app = createApp({ store, jwtSecret: SECRET, allowedOrigins: ['http://localhost:8081'], logger: silentLogger });
  await new Promise(resolve => { server = app.listen(0, '127.0.0.1', resolve); });
  base = `http://127.0.0.1:${server.address().port}`;
});

after(() => server.close());

test('la route de santé est publique', async () => {
  const { status, body } = await call('/health');
  assert.equal(status, 200);
  assert.equal(body.status, 'UP');
});

test('sans token, avec un faux token ou un token expiré : 401', async () => {
  assert.equal((await call('/api/notifications')).status, 401);
  assert.equal((await call('/api/notifications', { auth: 'abc.def.ghi' })).status, 401);
  assert.equal((await call('/api/notifications', { auth: token('student-1', 'un_autre_secret') })).status, 401);
  assert.equal((await call('/api/notifications', { auth: token('student-1', SECRET, { expiresIn: -10 }) })).status, 401);
  assert.equal((await call('/api/notifications', { auth: jwt.sign({ sub: 'student-1' }, SECRET, { algorithm: 'HS256' }) })).status, 401);
});

test('chaque utilisateur ne voit que ses notifications, les plus récentes d\'abord', async () => {
  const mine = await call('/api/notifications', { auth: token('student-1') });
  assert.equal(mine.status, 200);
  assert.deepEqual(mine.body.map(n => n.title), ['Titre 3', 'Titre 2', 'Titre 1']);

  const other = await call('/api/notifications', { auth: token('student-2') });
  assert.deepEqual(other.body.map(n => n.title), ['Autre étudiant']);
  assert.deepEqual((await call('/api/notifications', { auth: token('personne') })).body, []);
});

test('le paramètre limit est borné', async () => {
  assert.equal((await call('/api/notifications?limit=2', { auth: token('student-1') })).body.length, 2);
  for (const limit of ['0', '101', 'abc', '-1']) {
    assert.equal((await call(`/api/notifications?limit=${limit}`, { auth: token('student-1') })).status, 400, limit);
  }
});

test('marquer une notification comme lue', async () => {
  const [first] = (await call('/api/notifications', { auth: token('student-1') })).body;

  const res = await call(`/api/notifications/${first.id}/read`, { method: 'PUT', auth: token('student-1') });

  assert.equal(res.status, 200);
  assert.equal(res.body.isRead, true);
  assert.equal((await call('/api/notifications', { auth: token('student-1') })).body[0].isRead, true);
});

test('on ne peut pas marquer la notification d\'un autre, ni une notification inconnue', async () => {
  const [theirs] = (await call('/api/notifications', { auth: token('student-2') })).body;

  assert.equal((await call(`/api/notifications/${theirs.id}/read`, { method: 'PUT', auth: token('student-1') })).status, 404);
  assert.equal((await call('/api/notifications/inconnue/read', { method: 'PUT', auth: token('student-1') })).status, 404);
  assert.equal((await call(`/api/notifications/${theirs.id}/read`, { method: 'PUT' })).status, 401);
});

test('le CORS n\'est ouvert qu\'aux origines autorisées', async () => {
  const allowed = await fetch(`${base}/health`, { headers: { Origin: 'http://localhost:8081' } });
  const refused = await fetch(`${base}/health`, { headers: { Origin: 'http://evil.example' } });

  assert.equal(allowed.headers.get('access-control-allow-origin'), 'http://localhost:8081');
  assert.equal(refused.headers.get('access-control-allow-origin'), null);
});
