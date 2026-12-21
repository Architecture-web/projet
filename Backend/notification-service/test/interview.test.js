import assert from 'node:assert/strict';
import { test } from 'node:test';

import { parseStatusChangedEvent } from '../src/events.js';
import { createStatusChangedHandler } from '../src/handler.js';
import {
  describeStatusChange, formatInterviewDate, googleCalendarUrl, renderStatusChangedEmail
} from '../src/templates.js';
import { memoryStore, silentLogger } from '../testing/helpers.js';

function interviewEvent(overrides = {}) {
  return {
    eventId: 'evt-iv1',
    eventType: 'JOB_APPLICATION_STATUS_CHANGED',
    applicationId: 'app-1',
    jobId: 'job-1',
    jobTitle: 'PFE Java',
    companyName: 'TechScale',
    recruiterId: 'rec-1',
    candidateId: 'student-1',
    previousStatus: 'UNDER_REVIEW',
    newStatus: 'INTERVIEW',
    changedAt: '2027-01-10T12:00:00Z',
    candidateEmail: 'sarra@example.com',
    candidateName: 'Sarra Benali',
    interviewAt: '2027-01-15T09:30:00Z',
    interviewLocation: 'https://meet.google.com/abc-defg-hij',
    ...overrides
  };
}

test('la date et le lieu de l\'entretien sont lus, une date invalide est ignorée', () => {
  const e = parseStatusChangedEvent(interviewEvent());
  assert.equal(e.interviewAt, '2027-01-15T09:30:00Z');
  assert.equal(e.interviewLocation, 'https://meet.google.com/abc-defg-hij');
  const bad = parseStatusChangedEvent(interviewEvent({ interviewAt: 'demain', interviewLocation: '  ' }));
  assert.equal(bad.interviewAt, null);
  assert.equal(bad.interviewLocation, null);
  assert.equal(parseStatusChangedEvent(interviewEvent({ interviewAt: undefined })).interviewAt, null);
});

test('la date est affichée en français à l\'heure de Tunis', () => {
  assert.match(formatInterviewDate('2027-01-15T09:30:00Z'), /vendredi 15 janvier 2027 à 10:30/);
  assert.equal(formatInterviewDate(null), '');
  assert.equal(formatInterviewDate('pas une date'), '');
});

test('le lien Google Calendar est pré-rempli : titre, dates UTC sur une heure, lieu', () => {
  const url = new URL(googleCalendarUrl({ title: 'Entretien A & B', startIso: '2027-01-15T09:30:00Z', details: 'd', location: 'Salle 4' }));
  assert.equal(url.origin + url.pathname, 'https://calendar.google.com/calendar/render');
  assert.equal(url.searchParams.get('action'), 'TEMPLATE');
  assert.equal(url.searchParams.get('text'), 'Entretien A & B');
  assert.equal(url.searchParams.get('dates'), '20270115T093000Z/20270115T103000Z');
  assert.equal(url.searchParams.get('location'), 'Salle 4');
});

test('l\'e-mail d\'entretien donne la date, le lieu et le bouton Google Calendar', () => {
  const mail = renderStatusChangedEmail(parseStatusChangedEvent(interviewEvent()), 'http://localhost:8081/x');
  assert.match(mail.subject, /Entretien : PFE Java chez TechScale/);
  assert.match(mail.text, /Date de l'entretien : vendredi 15 janvier 2027 à 10:30 \(heure de Tunis\)/);
  assert.match(mail.text, /Lieu ou lien : https:\/\/meet\.google\.com\/abc-defg-hij/);
  assert.match(mail.text, /Ajouter à Google Calendar : https:\/\/calendar\.google\.com\/calendar\/render\?action=TEMPLATE/);
  assert.match(mail.html, /Ajouter à Google Calendar/);
  assert.match(mail.html, /calendar\.google\.com\/calendar\/render\?action=TEMPLATE&amp;text=/);
  assert.match(describeStatusChange(parseStatusChangedEvent(interviewEvent())).message, /vendredi 15 janvier 2027 à 10:30/);
});

test('sans date, l\'e-mail d\'entretien reste celui d\'avant, sans lien d\'agenda', () => {
  const mail = renderStatusChangedEmail(parseStatusChangedEvent(interviewEvent({ interviewAt: null, interviewLocation: null })), 'http://x');
  assert.match(mail.text, /retenu pour un entretien/);
  assert.ok(!mail.text.includes('Google Calendar'));
  assert.ok(!mail.html.includes('calendar.google.com'));
});

test('un entretien déplacé est annoncé comme tel', () => {
  const event = parseStatusChangedEvent(interviewEvent({ previousStatus: 'INTERVIEW' }));
  const mail = renderStatusChangedEmail(event, 'http://x');
  assert.match(mail.subject, /Entretien déplacé : PFE Java chez TechScale/);
  assert.match(mail.text, /Votre entretien a été déplacé/);
  assert.equal(describeStatusChange(event).title, 'Votre entretien a été déplacé');
});

test('les valeurs de l\'entretien sont échappées dans le HTML', () => {
  const mail = renderStatusChangedEmail(parseStatusChangedEvent(interviewEvent({ interviewLocation: '<img src=x onerror=alert(1)>' })), 'http://x');
  assert.ok(!mail.html.includes('<img'));
});

test('un entretien déplacé envoie bien un nouvel e-mail', async () => {
  const sent = [];
  const handler = createStatusChangedHandler({
    store: memoryStore(),
    mailer: { async send(m) { sent.push(m); } },
    frontendUrl: 'http://x',
    publishDispatched: async () => {},
    logger: silentLogger
  });
  assert.deepEqual(await handler(interviewEvent({ previousStatus: 'INTERVIEW' })), { status: 'SENT' });
  assert.equal(sent.length, 1);
});

test('avec une date, le message ne dit plus que le recruteur va fixer l\'entretien', () => {
  const dated = renderStatusChangedEmail(parseStatusChangedEvent(interviewEvent()), 'http://x');
  assert.ok(!dated.text.includes('pour fixer l\'entretien'));
  assert.match(dated.text, /TechScale vous attend à la date ci-dessus/);
});
