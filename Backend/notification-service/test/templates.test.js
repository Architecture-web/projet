import assert from 'node:assert/strict';
import { test } from 'node:test';

import { parseJobMatchEvent } from '../src/events.js';
import { contractLabel, describeJobMatch, escapeHtml, formatDeadline, renderJobMatchEmail } from '../src/templates.js';
import { validEvent } from '../testing/helpers.js';

const URL = 'http://localhost:8081/dashboard-student.html#offres-emploi';

test('l\'e-mail contient l\'offre, l\'entreprise, la compatibilité et le lien', () => {
  const mail = renderJobMatchEmail(parseJobMatchEvent(validEvent()), URL);

  assert.equal(mail.subject, 'Nouvelle offre pour vous : Développeur Backend Java chez TechScale Solutions');
  for (const part of ['Sarra Benali', 'Développeur Backend Java', 'TechScale Solutions', 'Paris', 'Stage',
    'Java, RabbitMQ', '100', '85 %', URL]) {
    assert.ok(mail.text.includes(part), `texte : ${part}`);
    assert.ok(mail.html.includes(part.replace(/&/g, '&amp;')), `html : ${part}`);
  }
  assert.ok(mail.text.includes('votre XP atteint le minimum exigé'), 'explique pourquoi l\'étudiant reçoit ce message');
});

test('le HTML échappe les valeurs venant des événements', () => {
  const evil = parseJobMatchEvent(validEvent({
    candidateName: '<script>alert(1)</script>',
    jobTitle: 'Dev "quote" & <b>gras</b>',
    requiredSkills: ['<img src=x onerror=alert(1)>']
  }));

  const { html } = renderJobMatchEmail(evil, URL);

  assert.ok(!html.includes('<script>'));
  assert.ok(!html.includes('<img'));
  assert.ok(!html.includes('<b>gras</b>'));
  assert.ok(html.includes('&lt;script&gt;'));
  assert.ok(html.includes('&amp;'));
  assert.ok(html.includes('&quot;quote&quot;'));
});

test('une offre sans compétence particulière est formulée clairement', () => {
  const mail = renderJobMatchEmail(parseJobMatchEvent(validEvent({ requiredSkills: [] })), URL);
  assert.ok(mail.text.includes('aucune compétence particulière'));
});

test('les types de contrat sont traduits', () => {
  assert.equal(contractLabel('INTERNSHIP'), 'Stage');
  assert.equal(contractLabel('APPRENTICESHIP'), 'Alternance');
  assert.equal(contractLabel('CDI'), 'CDI');
  assert.equal(contractLabel('INCONNU'), 'INCONNU');
  assert.equal(contractLabel(null), '');
});

test('escapeHtml gère les valeurs vides et numériques', () => {
  assert.equal(escapeHtml(null), '');
  assert.equal(escapeHtml(undefined), '');
  assert.equal(escapeHtml(85), '85');
  assert.equal(escapeHtml(`<>&"'`), '&lt;&gt;&amp;&quot;&#39;');
});

test('la notification de l\'historique est lisible', () => {
  const { title, message } = describeJobMatch(parseJobMatchEvent(validEvent()));
  assert.equal(title, 'Une nouvelle offre correspond à votre profil');
  assert.equal(message, 'Développeur Backend Java chez TechScale Solutions (compatibilité 85 %)');
});

test('la date limite est affichée dans l\'e-mail quand l\'offre en a une', () => {
  const event = parseJobMatchEvent(validEvent({ applicationDeadline: '2026-12-31' }));
  const mail = renderJobMatchEmail(event, URL);
  assert.match(mail.text, /Date limite pour postuler : 31\/12\/2026/);
  assert.match(mail.html, /Date limite pour postuler :<\/strong> 31\/12\/2026/);
});

test('sans date limite, l\'e-mail n\'en parle pas', () => {
  const mail = renderJobMatchEmail(parseJobMatchEvent(validEvent()), URL);
  assert.doesNotMatch(mail.text, /Date limite/);
  assert.doesNotMatch(mail.html, /Date limite/);
});

test('formatDeadline convertit une date ISO et ignore les valeurs invalides', () => {
  assert.equal(formatDeadline('2026-03-05'), '05/03/2026');
  assert.equal(formatDeadline(null), '');
  assert.equal(formatDeadline('demain'), '');
});
