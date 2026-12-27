import assert from 'node:assert/strict';
import { test } from 'node:test';

import { InvalidEventError, parseApplicationSubmittedEvent, parseOfferReviewedEvent } from '../src/events.js';
import { createApplicationSubmittedHandler, createOfferReviewedHandler } from '../src/handler.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

const base = { jobId: 'job-1', jobTitle: 'PFE Java', companyName: 'TechScale', recruiterId: 'rec-1',
  recruiterEmail: 'rh@techscale.tn', recruiterName: 'Rania RH' };
const submitted = (overrides = {}) => ({ ...base, eventId: 'evt-s1', eventType: 'JOB_APPLICATION_SUBMITTED',
  applicationId: 'app-1', candidateId: 'student-1', candidateName: 'Sarra Benali', matchingScore: 85,
  verifiedCandidateXP: 300, ...overrides });
const reviewed = (overrides = {}) => ({ ...base, eventId: 'evt-r1', eventType: 'JOB_OFFER_REVIEWED',
  decision: 'APPROVED', reason: null, ...overrides });

function setup(create) {
  const store = memoryStore();
  const sent = [];
  const handler = create({ store, mailer: { async send(mail) { sent.push(mail); } },
    recruiterUrl: 'http://localhost:8081/jobs-recruiter.html', publishDispatched: async () => {}, logger: silentLogger });
  return { store, sent, handler };
}

test('une candidature prévient le recruteur, et non le candidat', async () => {
  const { store, sent, handler } = setup(createApplicationSubmittedHandler);
  assert.deepEqual(await handler(submitted()), { status: 'SENT' });
  assert.equal(sent[0].to, 'rh@techscale.tn');
  assert.match(sent[0].subject, /Nouvelle candidature : PFE Java/);
  assert.match(sent[0].text, /Sarra Benali vient de postuler/);
  assert.match(sent[0].text, /85 %/);
  assert.equal(store.docs[0].recipientUserId, 'rec-1');
  assert.equal(store.docs[0].type, 'APPLICATION_RECEIVED');
});

test('le même événement n\'envoie qu\'un e-mail', async () => {
  const { sent, handler } = setup(createApplicationSubmittedHandler);
  await handler(submitted());
  assert.deepEqual(await handler(submitted()), { status: 'DUPLICATE' });
  assert.equal(sent.length, 1);
});

test('sans adresse valide du recruteur, l\'événement est ignoré', async () => {
  for (const recruiterEmail of [null, 'pas-une-adresse']) {
    const { store, handler } = setup(createApplicationSubmittedHandler);
    assert.deepEqual(await handler(submitted({ recruiterEmail })), { status: 'IGNORED' });
    assert.equal(store.docs.length, 0);
  }
});

test('offre acceptée : le recruteur apprend sa publication', async () => {
  const { store, sent, handler } = setup(createOfferReviewedHandler);
  assert.deepEqual(await handler(reviewed()), { status: 'SENT' });
  assert.match(sent[0].subject, /Offre publiée/);
  assert.equal(store.docs[0].type, 'OFFER_REVIEWED');
});

test('offre refusée : le motif est donné et échappé dans le HTML', async () => {
  const { sent, handler } = setup(createOfferReviewedHandler);
  await handler(reviewed({ decision: 'REJECTED', reason: '<b>Trop vague</b>' }));
  assert.match(sent[0].subject, /Offre refusée/);
  assert.match(sent[0].text, /Motif : <b>Trop vague<\/b>/);
  assert.ok(!sent[0].html.includes('<b>Trop vague'));
});

test('les événements inexploitables sont écartés', () => {
  assert.throws(() => parseApplicationSubmittedEvent(null), InvalidEventError);
  assert.throws(() => parseApplicationSubmittedEvent(reviewed()), InvalidEventError);
  assert.throws(() => parseOfferReviewedEvent(reviewed({ decision: 'PENDING' })), InvalidEventError);
  assert.throws(() => parseOfferReviewedEvent(reviewed({ recruiterId: '' })), InvalidEventError);
});
