import amqp from 'amqplib';

import { InvalidEventError } from './events.js';

/**
 * Connexion à RabbitMQ : consomme les JobMatchFoundEvent (queue notification.job_match.queue liée à la clé
 * job.match.found sur l'exchange skillquest.events) et sait publier NotificationDispatchedEvent.
 * Si RabbitMQ est arrêté ou se coupe, la connexion est retentée toutes les 5 secondes.
 */
export function startConsumer({ config, handler, statusHandler, invitationHandler, tokenRevokedHandler, logger = console, retryDelayMs = 5000 }) {
  const { messaging } = config;
  let connection = null;
  let channel = null;
  let stopped = false;
  let retryTimer = null;

  async function connect() {
    try {
      connection = await amqp.connect(config.rabbitUri);
      connection.on('error', err => logger.error(`[rabbitmq] erreur de connexion : ${err.message}`));
      connection.on('close', () => {
        channel = null;
        if (!stopped) {
          logger.warn(`[rabbitmq] connexion perdue, nouvelle tentative dans ${retryDelayMs / 1000} s`);
          retryTimer = setTimeout(connect, retryDelayMs);
        }
      });

      channel = await connection.createChannel();
      await channel.assertExchange(messaging.exchange, 'topic', { durable: true });
      await channel.assertQueue(messaging.jobMatchQueue, { durable: true });
      await channel.bindQueue(messaging.jobMatchQueue, messaging.exchange, messaging.jobMatchRoutingKey);
      await channel.prefetch(5);
      await channel.consume(messaging.jobMatchQueue, msg => onMessage(channel, msg, handler));
      logger.info(`[rabbitmq] à l'écoute de ${messaging.jobMatchQueue} (${messaging.jobMatchRoutingKey})`);

      if (statusHandler) {
        await channel.assertQueue(messaging.statusQueue, { durable: true });
        await channel.bindQueue(messaging.statusQueue, messaging.exchange, messaging.statusRoutingKey);
        await channel.consume(messaging.statusQueue, msg => onMessage(channel, msg, statusHandler));
        logger.info(`[rabbitmq] à l'écoute de ${messaging.statusQueue} (${messaging.statusRoutingKey})`);
      }

      if (invitationHandler) {
        await channel.assertQueue(messaging.invitationQueue, { durable: true });
        await channel.bindQueue(messaging.invitationQueue, messaging.exchange, messaging.invitationRoutingKey);
        await channel.consume(messaging.invitationQueue, msg => onMessage(channel, msg, invitationHandler));
        logger.info(`[rabbitmq] à l'écoute de ${messaging.invitationQueue} (${messaging.invitationRoutingKey})`);
      }

      if (tokenRevokedHandler) {
        // File temporaire propre à cette instance : chacune doit connaître tous les jetons révoqués
        const { queue } = await channel.assertQueue('', { exclusive: true, autoDelete: true });
        await channel.bindQueue(queue, messaging.exchange, 'auth.token.revoked');
        await channel.consume(queue, msg => onMessage(channel, msg, tokenRevokedHandler));
      }
    } catch (err) {
      logger.warn(`[rabbitmq] connexion impossible (${err.message}), nouvelle tentative dans ${retryDelayMs / 1000} s`);
      if (!stopped) {
        retryTimer = setTimeout(connect, retryDelayMs);
      }
    }
  }

  async function onMessage(ch, msg, handle) {
    if (msg === null) {
      return;
    }
    let payload;
    try {
      payload = JSON.parse(msg.content.toString('utf8'));
    } catch {
      logger.error('[rabbitmq] message ignoré : JSON invalide');
      ch.ack(msg);
      return;
    }
    try {
      await handle(payload);
      ch.ack(msg);
    } catch (err) {
      if (err instanceof InvalidEventError) {
        logger.warn(`[rabbitmq] événement écarté : ${err.message}`);
        ch.ack(msg); // inexploitable : le rejouer ne servirait à rien
      } else if (!msg.fields.redelivered) {
        logger.error(`[rabbitmq] erreur de traitement, nouvel essai : ${err.message}`);
        ch.nack(msg, false, true); // un seul nouvel essai (ex. MongoDB momentanément indisponible)
      } else {
        logger.error(`[rabbitmq] erreur de traitement persistante, message abandonné : ${err.message}`);
        ch.nack(msg, false, false);
      }
    }
  }

  void connect(); // gère elle-même ses erreurs et ses nouvelles tentatives

  return {
    async publishDispatched(event) {
      if (!channel) {
        throw new Error('RabbitMQ indisponible');
      }
      channel.publish(messaging.exchange, messaging.dispatchedRoutingKey, Buffer.from(JSON.stringify(event)),
        { contentType: 'application/json', persistent: true });
    },
    async stop() {
      stopped = true;
      clearTimeout(retryTimer);
      try {
        await connection?.close();
      } catch {
        // déjà fermée
      }
    }
  };
}
