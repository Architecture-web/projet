import assert from 'node:assert/strict';
import { test } from 'node:test';

import { InvalidEventError } from '../src/events.js';
import { createJobMatchHandler } from '../src/handler.js';
import { memoryStore, silentLogger, validEvent } from '../testing/helpers.js';

function setup({ mailerFails = false, dispatchFails = false } = {}) {
  const store = memoryStore();
  const sent = [];
  const dispatched = [];
  const mailer = {
    async send(mail) {
      if (mailerFails) {
        throw new Error('SMTP indisponible');
      }
      sent.push(mail);
      return { messageId: 'm-1' };
    }
  };
  const handler = createJobMatchHandler({
    store,
    mailer,
    frontendUrl: 'http://localhost:8081/dashboard-student.html#offres-emploi',
    publishDispatched: async event => {
      if (dispatchFails) {
        throw new Error('RabbitMQ indisponible');
      }
      dispatched.push(event);
    },
    logger: silentLogger
  });
  return { store, sent, dispatched, handler };
}

test('un événement valide envoie l\'e-mail, enregistre la notification et confirme la remise', async () => {
  const { store, sent, dispatched, handler } = setup();

  const result = await handler(validEvent());

  assert.deepEqual(result, { status: 'SENT' });
  assert.equal(sent.length, 1);
  assert.equal(sent[0].to, 'sarra@example.com');
  assert.match(sent[0].subject, /Développeur Backend Java chez TechScale Solutions/);
  assert.ok(sent[0].html.includes('85 %'));

  assert.equal(store.docs.length, 1);
  assert.equal(store.docs[0].recipientUserId, 'student-1');
  assert.equal(store.docs[0].type, 'NEW_JOB_MATCH');
  assert.equal(store.docs[0].isRead, false);
  assert.equal(store.docs[0].email.status, 'SENT');
  assert.equal(store.docs[0].data.jobId, 'job-1');

  assert.equal(dispatched.length, 1);
  assert.equal(dispatched[0].eventType, 'NOTIFICATION_DISPATCHED');
  assert.equal(dispatched[0].recipientUserId, 'student-1');
  assert.equal(dispatched[0].channel, 'EMAIL');
  assert.equal(dispatched[0].sourceEventId, 'evt-1');
  assert.equal(dispatched[0].notificationId, store.docs[0]._id);
});

test('un même événement livré deux fois n\'envoie qu\'un seul e-mail', async () => {
  const { store, sent, dispatched, handler } = setup();

  assert.deepEqual(await handler(validEvent()), { status: 'SENT' });
  assert.deepEqual(await handler(validEvent()), { status: 'DUPLICATE' });

  assert.equal(sent.length, 1);
  assert.equal(dispatched.length, 1);
  assert.equal(store.docs.length, 1);
});

test('deux étudiants différents reçoivent chacun leur e-mail', async () => {
  const { sent, handler } = setup();

  await handler(validEvent({ eventId: 'evt-1', candidateId: 'student-1', candidateEmail: 'a@example.com' }));
  await handler(validEvent({ eventId: 'evt-2', candidateId: 'student-2', candidateEmail: 'b@example.com' }));

  assert.deepEqual(sent.map(m => m.to), ['a@example.com', 'b@example.com']);
});

test('si l\'e-mail ne part pas, l\'échec est enregistré et rien n\'est confirmé', async () => {
  const { store, dispatched, handler } = setup({ mailerFails: true });

  const result = await handler(validEvent());

  assert.deepEqual(result, { status: 'EMAIL_FAILED' });
  assert.equal(store.docs[0].email.status, 'FAILED');
  assert.equal(store.docs[0].email.error, 'SMTP indisponible');
  assert.equal(dispatched.length, 0);
});

test('un événement inexploitable est refusé sans rien enregistrer ni envoyer', async () => {
  const { store, sent, handler } = setup();

  await assert.rejects(handler(validEvent({ candidateEmail: 'pas-un-mail' })), InvalidEventError);
  await assert.rejects(handler({ eventType: 'AUTRE' }), InvalidEventError);

  assert.equal(store.docs.length, 0);
  assert.equal(sent.length, 0);
});

test('si la confirmation RabbitMQ échoue, l\'e-mail reste considéré comme envoyé', async () => {
  const { store, sent, handler } = setup({ dispatchFails: true });

  const result = await handler(validEvent());

  assert.deepEqual(result, { status: 'SENT' });
  assert.equal(sent.length, 1);
  assert.equal(store.docs[0].email.status, 'SENT');
});
