import assert from 'node:assert/strict';
import { test } from 'node:test';

import { InvalidEventError, parseStatusChangedEvent } from '../src/events.js';
import { createStatusChangedHandler } from '../src/handler.js';
import { describeStatusChange, isNotifiableStatus, renderStatusChangedEmail } from '../src/templates.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

function statusEvent(overrides = {}) {
  return {
    eventId: 'evt-s1',
    eventType: 'JOB_APPLICATION_STATUS_CHANGED',
    applicationId: 'app-1',
    jobId: 'job-1',
    jobTitle: 'PFE Java',
    companyName: 'TechScale',
    recruiterId: 'rec-1',
    candidateId: 'student-1',
    previousStatus: 'UNDER_REVIEW',
    newStatus: 'INTERVIEW',
    changedAt: '2026-12-21T12:00:00Z',
    candidateEmail: 'sarra@example.com',
    candidateName: 'Sarra Benali',
    ...overrides
  };
}

function setup({ mailerFails = false, skipTestAddresses = false } = {}) {
  const store = memoryStore();
  const sent = [];
  const dispatched = [];
  const handler = createStatusChangedHandler({
    store,
    mailer: { async send(mail) { if (mailerFails) throw new Error('SMTP indisponible'); sent.push(mail); } },
    frontendUrl: 'http://localhost:8081/dashboard-student.html#offres-emploi',
    publishDispatched: async e => { dispatched.push(e); },
    skipTestAddresses,
    logger: silentLogger
  });
  return { store, sent, dispatched, handler };
}

test('l\'événement de changement de statut est normalisé', () => {
  const e = parseStatusChangedEvent(statusEvent());
  assert.equal(e.newStatus, 'INTERVIEW');
  assert.equal(e.candidateEmail, 'sarra@example.com');
  assert.equal(e.candidateName, 'Sarra Benali');
});

test('sans adresse e-mail l\'événement reste valide, l\'adresse est nulle', () => {
  assert.equal(parseStatusChangedEvent(statusEvent({ candidateEmail: null, candidateName: null })).candidateEmail, null);
  assert.equal(parseStatusChangedEvent(statusEvent({ candidateEmail: 'pas-une-adresse' })).candidateEmail, null);
});

test('un événement d\'un autre type ou sans identifiant est écarté', () => {
  assert.throws(() => parseStatusChangedEvent(statusEvent({ eventType: 'JOB_MATCH_FOUND' })), InvalidEventError);
  assert.throws(() => parseStatusChangedEvent(statusEvent({ applicationId: '' })), InvalidEventError);
  assert.throws(() => parseStatusChangedEvent(null), InvalidEventError);
});

test('seuls entretien, acceptation et refus donnent un message', () => {
  assert.ok(isNotifiableStatus('INTERVIEW') && isNotifiableStatus('ACCEPTED') && isNotifiableStatus('REJECTED'));
  assert.ok(!isNotifiableStatus('WITHDRAWN') && !isNotifiableStatus('UNDER_REVIEW') && !isNotifiableStatus('constructor'));
});

test('chaque statut a son message dans l\'e-mail', () => {
  const url = 'http://localhost:8081/x';
  const interview = renderStatusChangedEmail(parseStatusChangedEvent(statusEvent()), url);
  assert.match(interview.subject, /Entretien : PFE Java chez TechScale/);
  assert.match(interview.text, /retenu pour un entretien/);

  const accepted = renderStatusChangedEmail(parseStatusChangedEvent(statusEvent({ newStatus: 'ACCEPTED' })), url);
  assert.match(accepted.text, /Félicitations, votre candidature est acceptée/);
  assert.ok(accepted.html.includes('Voir mes candidatures'));

  const rejected = renderStatusChangedEmail(parseStatusChangedEvent(statusEvent({ newStatus: 'REJECTED' })), url);
  assert.match(rejected.text, /n'a pas été retenue/);
  assert.equal(describeStatusChange(parseStatusChangedEvent(statusEvent({ newStatus: 'REJECTED' }))).title, 'Votre candidature n\'a pas été retenue');
});

test('les valeurs de l\'événement sont échappées dans le HTML', () => {
  const mail = renderStatusChangedEmail(parseStatusChangedEvent(statusEvent({ jobTitle: '<script>alert(1)</script>', candidateName: 'A "B"' })), 'http://x');
  assert.ok(!mail.html.includes('<script>'));
  assert.ok(mail.html.includes('&lt;script&gt;'));
});

test('un entretien envoie l\'e-mail, enregistre la notification et confirme la remise', async () => {
  const { store, sent, dispatched, handler } = setup();

  assert.deepEqual(await handler(statusEvent()), { status: 'SENT' });

  assert.equal(sent.length, 1);
  assert.equal(sent[0].to, 'sarra@example.com');
  assert.equal(store.docs[0].type, 'APPLICATION_STATUS');
  assert.equal(store.docs[0].recipientUserId, 'student-1');
  assert.equal(store.docs[0].data.status, 'INTERVIEW');
  assert.equal(store.docs[0].email.status, 'SENT');
  assert.equal(dispatched[0].sourceEventId, 'evt-s1');
});

test('une candidature retirée ou sans adresse n\'envoie rien et n\'enregistre rien', async () => {
  const { store, sent, handler } = setup();

  assert.deepEqual(await handler(statusEvent({ newStatus: 'WITHDRAWN', candidateEmail: null })), { status: 'IGNORED' });
  assert.deepEqual(await handler(statusEvent({ eventId: 'evt-s2', candidateEmail: null })), { status: 'IGNORED' });
  assert.equal(sent.length, 0);
  assert.equal(store.docs.length, 0);
});

test('le même événement n\'envoie qu\'un seul e-mail', async () => {
  const { sent, handler } = setup();

  await handler(statusEvent());
  assert.deepEqual(await handler(statusEvent()), { status: 'DUPLICATE' });
  assert.equal(sent.length, 1);
});

test('une panne SMTP est enregistrée sans lever d\'erreur', async () => {
  const { store, handler } = setup({ mailerFails: true });

  assert.deepEqual(await handler(statusEvent({ newStatus: 'REJECTED' })), { status: 'EMAIL_FAILED' });
  assert.equal(store.docs[0].email.status, 'FAILED');
});

test('avec un vrai serveur SMTP, une adresse de test n\'est pas contactée', async () => {
  const { store, sent, handler } = setup({ skipTestAddresses: true });

  assert.deepEqual(await handler(statusEvent()), { status: 'SKIPPED' });
  assert.equal(sent.length, 0);
  assert.equal(store.docs[0].email.status, 'SKIPPED_TEST_ADDRESS');
});
