import assert from 'node:assert/strict';
import { test } from 'node:test';

import { InvalidEventError, isEmail, parseJobMatchEvent } from '../src/events.js';
import { validEvent } from '../testing/helpers.js';

test('un événement valide est normalisé', () => {
  const event = parseJobMatchEvent(validEvent({ candidateName: '  Sarra Benali  ', matchingScore: 84.6 }));
  assert.equal(event.candidateName, 'Sarra Benali');
  assert.equal(event.matchingScore, 85);
  assert.equal(event.candidateEmail, 'sarra@example.com');
  assert.deepEqual(event.requiredSkills, ['Java', 'RabbitMQ']);
});

test('sans nom, l\'adresse e-mail sert de nom', () => {
  assert.equal(parseJobMatchEvent(validEvent({ candidateName: '' })).candidateName, 'sarra@example.com');
  assert.equal(parseJobMatchEvent(validEvent({ candidateName: undefined })).candidateName, 'sarra@example.com');
});

test('les champs facultatifs absents reçoivent des valeurs par défaut', () => {
  const event = parseJobMatchEvent(validEvent({ location: undefined, requiredSkills: undefined, minimumRequiredXP: undefined,
    matchingScore: undefined, contractType: undefined }));
  assert.equal(event.location, '');
  assert.deepEqual(event.requiredSkills, []);
  assert.equal(event.minimumRequiredXP, 0);
  assert.equal(event.matchingScore, 0);
  assert.equal(event.contractType, null);
});

test('un champ obligatoire manquant ou vide est refusé', () => {
  for (const field of ['eventId', 'jobId', 'jobTitle', 'companyName', 'candidateId', 'candidateEmail']) {
    assert.throws(() => parseJobMatchEvent(validEvent({ [field]: undefined })), InvalidEventError, field);
    assert.throws(() => parseJobMatchEvent(validEvent({ [field]: '   ' })), InvalidEventError, field);
  }
});

test('une adresse e-mail invalide est refusée', () => {
  for (const email of ['pas-un-mail', 'a@b', '@example.com', 'a b@example.com']) {
    assert.throws(() => parseJobMatchEvent(validEvent({ candidateEmail: email })), InvalidEventError, email);
  }
});

test('un mauvais type d\'événement ou un message qui n\'est pas un objet est refusé', () => {
  assert.throws(() => parseJobMatchEvent(validEvent({ eventType: 'BADGE_UNLOCKED' })), InvalidEventError);
  for (const raw of [null, undefined, 'texte', 42, [], true]) {
    assert.throws(() => parseJobMatchEvent(raw), InvalidEventError);
  }
});

test('la date limite est conservée si elle est au format AAAA-MM-JJ, sinon ignorée', () => {
  assert.equal(parseJobMatchEvent(validEvent({ applicationDeadline: '2026-12-31' })).applicationDeadline, '2026-12-31');
  assert.equal(parseJobMatchEvent(validEvent({ applicationDeadline: 'bientôt' })).applicationDeadline, null);
  assert.equal(parseJobMatchEvent(validEvent()).applicationDeadline, null);
});

test('isEmail accepte et refuse les mêmes adresses que l\'ancienne expression régulière', () => {
  const former = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  const pieces = ['', 'a', '.', '@', ' ', 'a.b', '\n'];
  for (const a of pieces) for (const b of pieces) for (const c of pieces) for (const d of pieces) for (const e of pieces) {
    const value = a + b + c + d + e;
    assert.equal(isEmail(value), former.test(value), JSON.stringify(value));
  }
});
