import assert from 'node:assert/strict';
import { test } from 'node:test';

import { InvalidEventError, parseJobMatchEvent, parseTalentInvitedEvent } from '../src/events.js';
import { createTalentInvitedHandler } from '../src/handler.js';
import { describeTalentInvited, renderTalentInvitedEmail } from '../src/templates.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

function invitation(overrides = {}) {
  return {
    eventId: 'evt-i1',
    eventType: 'JOB_TALENT_INVITED',
    jobId: 'job-1',
    jobTitle: 'PFE Java',
    companyName: 'TechScale',
    location: 'Tunis',
    contractType: 'PFE',
    requiredSkills: ['Java', 'Spring'],
    minimumRequiredXP: 100,
    candidateId: 'student-1',
    candidateEmail: 'sarra@example.com',
    candidateName: 'Sarra Benali',
    matchingScore: 85,
    invitedAt: '2026-12-21T12:00:00Z',
    applicationDeadline: '2026-12-31',
    ...overrides
  };
}

function setup({ mailerFails = false, skipTestAddresses = false } = {}) {
  const store = memoryStore();
  const sent = [];
  const dispatched = [];
  const handler = createTalentInvitedHandler({
    store,
    mailer: { async send(mail) { if (mailerFails) throw new Error('SMTP indisponible'); sent.push(mail); } },
    frontendUrl: 'http://localhost:8081/dashboard-student.html#offres-emploi',
    publishDispatched: async e => { dispatched.push(e); },
    skipTestAddresses,
    logger: silentLogger
  });
  return { store, sent, dispatched, handler };
}

test('l\'événement d\'invitation est normalisé', () => {
  const e = parseTalentInvitedEvent(invitation());
  assert.equal(e.jobTitle, 'PFE Java');
  assert.equal(e.candidateEmail, 'sarra@example.com');
  assert.equal(e.matchingScore, 85);
  assert.equal(e.applicationDeadline, '2026-12-31');
});

test('un événement d\'un autre type, sans adresse ou invalide est écarté', () => {
  assert.throws(() => parseTalentInvitedEvent(invitation({ eventType: 'JOB_MATCH_FOUND' })), InvalidEventError);
  assert.throws(() => parseTalentInvitedEvent(invitation({ candidateEmail: '' })), InvalidEventError);
  assert.throws(() => parseTalentInvitedEvent(invitation({ candidateEmail: 'pas-une-adresse' })), InvalidEventError);
  assert.throws(() => parseTalentInvitedEvent(null), InvalidEventError);
});

test('les deux types d\'événements ne se confondent pas', () => {
  assert.throws(() => parseJobMatchEvent(invitation()), InvalidEventError);
});

test('l\'e-mail d\'invitation nomme l\'entreprise, l\'offre et rassure l\'étudiant', () => {
  const mail = renderTalentInvitedEmail(parseTalentInvitedEvent(invitation()), 'http://localhost:8081/x');
  assert.match(mail.subject, /TechScale vous invite à postuler : PFE Java/);
  assert.match(mail.text, /Bonjour Sarra Benali/);
  assert.match(mail.text, /ne vous engage à rien/);
  assert.match(mail.text, /Date limite pour postuler : 31\/12\/2026/);
  assert.match(mail.text, /85 %/);
  assert.match(mail.html, /vous invite à postuler/);
  assert.equal(describeTalentInvited(parseTalentInvitedEvent(invitation())).title, 'TechScale vous invite à postuler');
});

test('le contenu venant de l\'événement est échappé dans le HTML', () => {
  const mail = renderTalentInvitedEmail(parseTalentInvitedEvent(invitation({ companyName: '<script>alert(1)</script>' })), 'http://x');
  assert.ok(!mail.html.includes('<script>'));
});

test('l\'invitation est enregistrée, envoyée puis confirmée', async () => {
  const { store, sent, dispatched, handler } = setup();
  assert.deepEqual(await handler(invitation()), { status: 'SENT' });
  assert.equal(sent.length, 1);
  assert.equal(sent[0].to, 'sarra@example.com');
  const saved = [...store.docs.values()][0];
  assert.equal(saved.type, 'TALENT_INVITATION');
  assert.equal(saved.recipientUserId, 'student-1');
  assert.equal(saved.email.status, 'SENT');
  assert.equal(dispatched.length, 1);
});

test('un même événement rejoué n\'envoie pas deux e-mails', async () => {
  const { sent, handler } = setup();
  await handler(invitation());
  assert.deepEqual(await handler(invitation()), { status: 'DUPLICATE' });
  assert.equal(sent.length, 1);
});

test('avec un vrai SMTP, une adresse de test est enregistrée sans e-mail', async () => {
  const { sent, handler } = setup({ skipTestAddresses: true });
  assert.deepEqual(await handler(invitation()), { status: 'SKIPPED' });
  assert.equal(sent.length, 0);
});

test('un échec d\'envoi est enregistré et ne casse pas le traitement', async () => {
  const { store, handler } = setup({ mailerFails: true });
  assert.deepEqual(await handler(invitation()), { status: 'EMAIL_FAILED' });
  assert.equal([...store.docs.values()][0].email.status, 'FAILED');
});
