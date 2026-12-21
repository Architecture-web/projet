import assert from 'node:assert/strict';
import { test } from 'node:test';

import { isReservedTestAddress } from '../src/addresses.js';
import { createJobMatchHandler } from '../src/handler.js';
import { memoryStore, silentLogger, validEvent } from '../testing/helpers.js';

test('les domaines réservés aux tests sont reconnus', () => {
  for (const email of ['sarra.demo@example.com', 'a@example.org', 'a@EXAMPLE.NET', 'a@mail.example.com', 'a@site.test',
    'a@x.invalid', 'a@machine.local', 'a@truc.localhost', 'a@foo.example']) {
    assert.equal(isReservedTestAddress(email), true, email);
  }
});

test('les vraies adresses ne sont pas considérées comme des adresses de test', () => {
  for (const email of ['moi@gmail.com', 'ami@esprit.tn', 'a@examples.com', 'a@notexample.com', 'a@contest.io', 'a@local.com', 'pas-un-mail', '', null, undefined]) {
    assert.equal(isReservedTestAddress(email), false, String(email));
  }
});

function setup(skipTestAddresses) {
  const store = memoryStore();
  const sent = [];
  const handler = createJobMatchHandler({
    store,
    mailer: { async send(mail) { sent.push(mail); return {}; } },
    frontendUrl: 'http://localhost:8081/dashboard-student.html',
    publishDispatched: async () => {},
    skipTestAddresses,
    logger: silentLogger
  });
  return { store, sent, handler };
}

test('avec un vrai serveur SMTP, l\'adresse de test est ignorée mais la notification est conservée', async () => {
  const { store, sent, handler } = setup(true);

  const result = await handler(validEvent({ candidateEmail: 'sarra.demo@example.com' }));

  assert.deepEqual(result, { status: 'SKIPPED' });
  assert.equal(sent.length, 0);
  assert.equal(store.docs.length, 1);
  assert.equal(store.docs[0].email.status, 'SKIPPED_TEST_ADDRESS');
});

test('avec un vrai serveur SMTP, une vraie adresse reçoit bien son e-mail', async () => {
  const { sent, handler } = setup(true);

  assert.deepEqual(await handler(validEvent({ candidateEmail: 'ami@esprit.tn' })), { status: 'SENT' });
  assert.equal(sent[0].to, 'ami@esprit.tn');
});

test('avec le serveur local de développement, les adresses de test reçoivent leur e-mail', async () => {
  const { sent, handler } = setup(false);

  assert.deepEqual(await handler(validEvent({ candidateEmail: 'sarra.demo@example.com' })), { status: 'SENT' });
  assert.equal(sent.length, 1);
});
