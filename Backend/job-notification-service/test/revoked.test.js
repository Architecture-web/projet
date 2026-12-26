import assert from 'node:assert/strict';
import { test } from 'node:test';

import jwt from 'jsonwebtoken';

import { InvalidEventError } from '../src/events.js';
import { createTokenRevokedHandler } from '../src/handler.js';
import { createApp } from '../src/http.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

const SECRET = 'un_secret_de_test_assez_long_pour_hs512_un_secret_de_test_assez_long_pour_hs512';

test('un jeton révoqué à la déconnexion est refusé, les autres restent valables', async t => {
  const revokedTokens = new Map();
  const app = createApp({ store: memoryStore(), jwtSecret: SECRET, revokedTokens, logger: silentLogger });
  const server = app.listen(0, '127.0.0.1');
  await new Promise(resolve => server.once('listening', resolve));
  t.after(() => server.close());
  const call = async jwtid => {
    const token = jwt.sign({ sub: 'u1', roles: [] }, SECRET, { algorithm: 'HS512', expiresIn: '1h', jwtid });
    const res = await fetch(`http://127.0.0.1:${server.address().port}/api/notifications`, { headers: { Authorization: `Bearer ${token}` } });
    return res.status;
  };
  assert.equal(await call('a'), 200);
  await createTokenRevokedHandler(revokedTokens)({ jti: 'a', expiresAt: new Date(Date.now() + 60000).toISOString() });
  assert.equal(await call('a'), 401);
  assert.equal(await call('b'), 200);
});

test('les jetons expirés sont oubliés et un événement incomplet est écarté', async () => {
  const revokedTokens = new Map([['vieux', Date.now() - 1000]]);
  const handle = createTokenRevokedHandler(revokedTokens);
  await handle({ jti: 'neuf', expiresAt: new Date(Date.now() + 60000).toISOString() });
  assert.deepEqual([...revokedTokens.keys()], ['neuf']);
  await assert.rejects(handle({ jti: 'x' }), InvalidEventError);
});
