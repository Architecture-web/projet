import { loadConfig } from './config.js';
import { startConsumer } from './consumer.js';
import { startEurekaRegistration } from './eureka.js';
import { createJobMatchHandler, createStatusChangedHandler, createTalentInvitedHandler, createTokenRevokedHandler } from './handler.js';
import { createApp } from './http.js';
import { createMailer, isRealSmtp } from './mailer.js';
import { createMongoStore } from './store.js';

const config = loadConfig();

const store = await createMongoStore(config.mongoUri);
const mailer = createMailer(config.smtp);

// Le gestionnaire a besoin du consommateur pour publier la confirmation de remise : on le branche après coup.
let consumer = null;
const handler = createJobMatchHandler({
  store,
  mailer,
  frontendUrl: config.frontendUrl,
  // Vrai serveur SMTP : on ne tente pas d'écrire aux adresses de test (example.com...)
  skipTestAddresses: isRealSmtp(config.smtp),
  publishDispatched: event => consumer.publishDispatched(event)
});
const statusHandler = createStatusChangedHandler({
  store,
  mailer,
  frontendUrl: config.frontendUrl,
  skipTestAddresses: isRealSmtp(config.smtp),
  publishDispatched: event => consumer.publishDispatched(event)
});
const invitationHandler = createTalentInvitedHandler({
  store,
  mailer,
  frontendUrl: config.frontendUrl,
  skipTestAddresses: isRealSmtp(config.smtp),
  publishDispatched: event => consumer.publishDispatched(event)
});
// Jetons révoqués à la déconnexion (auth-service) : identifiant du jeton -> date d'expiration
const revokedTokens = new Map();
const tokenRevokedHandler = createTokenRevokedHandler(revokedTokens);
consumer = startConsumer({ config, handler, statusHandler, invitationHandler, tokenRevokedHandler });

const app = createApp({
  store,
  jwtSecret: config.jwtSecret,
  revokedTokens,
  allowedOrigins: ['http://localhost:8081', 'http://localhost:8085', 'http://localhost:3000', 'http://localhost:5500']
});
let eureka = null;
const server = app.listen(config.port, () => {
  console.log(`[job-notification-service] démarré sur le port ${config.port} (SMTP ${config.smtp.host}:${config.smtp.port})`);
  if (config.eureka.enabled) {
    eureka = startEurekaRegistration({ url: config.eureka.url, port: config.port });
  }
});

async function shutdown() {
  console.log('[job-notification-service] arrêt…');
  await eureka?.stop();
  server.close();
  await consumer.stop();
  mailer.close();
  await store.close();
  process.exit(0);
}
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
