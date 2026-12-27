import assert from 'node:assert/strict';
import { test } from 'node:test';

import { loadConfig } from '../src/config.js';
import { buildTransportOptions, isRealSmtp } from '../src/mailer.js';

test('par défaut, les e-mails vont vers le serveur SMTP local de développement, sans TLS', () => {
  const config = loadConfig({});
  const options = buildTransportOptions(config.smtp);

  assert.equal(config.smtp.host, '127.0.0.1');
  assert.equal(config.smtp.port, 2525);
  assert.equal(isRealSmtp(config.smtp), false);
  assert.equal(options.ignoreTLS, true);
  assert.equal(options.auth, undefined);
});

test('dans Docker, la boîte mail de test s\'appelle mailpit ; tout autre nom exige TLS', () => {
  const docker = loadConfig({ SMTP_HOST: 'mailpit', SMTP_PORT: '1025' }).smtp;
  assert.equal(isRealSmtp(docker), false);
  assert.equal(buildTransportOptions(docker).ignoreTLS, true);

  const other = loadConfig({ SMTP_HOST: 'mailpit.exemple.com', SMTP_PORT: '1025' }).smtp;
  assert.equal(isRealSmtp(other), true);
  assert.equal(buildTransportOptions(other).requireTLS, true);
});

test('Gmail sur le port 587 : STARTTLS obligatoire, jamais d\'identifiant en clair', () => {
  const config = loadConfig({ SMTP_HOST: 'smtp.gmail.com', SMTP_PORT: '587', SMTP_USER: 'moi@gmail.com', SMTP_PASS: 'abcd' });
  const options = buildTransportOptions(config.smtp);

  assert.equal(isRealSmtp(config.smtp), true);
  assert.equal(options.secure, false);
  assert.equal(options.requireTLS, true);
  assert.equal(options.ignoreTLS, undefined);
  assert.deepEqual(options.auth, { user: 'moi@gmail.com', pass: 'abcd' });
});

test('le port 465 (ou SMTP_SECURE=true) ouvre une connexion SSL/TLS', () => {
  assert.equal(buildTransportOptions(loadConfig({ SMTP_HOST: 'smtp.gmail.com', SMTP_PORT: '465' }).smtp).secure, true);
  assert.equal(buildTransportOptions(loadConfig({ SMTP_HOST: 'smtp.exemple.com', SMTP_PORT: '2465', SMTP_SECURE: 'true' }).smtp).secure, true);
  assert.equal(buildTransportOptions(loadConfig({ SMTP_HOST: 'smtp.exemple.com', SMTP_PORT: '465', SMTP_SECURE: 'false' }).smtp).secure, false);
});

test('les espaces d\'un mot de passe d\'application Gmail sont retirés, et les identifiants nettoyés', () => {
  const { smtp } = loadConfig({ SMTP_HOST: ' smtp.gmail.com ', SMTP_USER: ' moi@gmail.com ', SMTP_PASS: 'abcd efgh ijkl mnop' });

  assert.equal(smtp.host, 'smtp.gmail.com');
  assert.equal(smtp.user, 'moi@gmail.com');
  assert.equal(smtp.pass, 'abcdefghijklmnop');
});

test('sans identifiant, aucune authentification n\'est tentée', () => {
  const options = buildTransportOptions(loadConfig({ SMTP_HOST: 'smtp.exemple.com', SMTP_PORT: '587' }).smtp);
  assert.equal(options.auth, undefined);
});

test('le reste de la configuration a des valeurs par défaut sûres', () => {
  const config = loadConfig({});
  assert.equal(config.port, 8088);
  assert.equal(config.messaging.jobMatchRoutingKey, 'job.match.found');
  assert.equal(config.messaging.dispatchedRoutingKey, 'notification.alert.dispatched');
  assert.equal(loadConfig({ PORT: '9000' }).port, 9000);
});
