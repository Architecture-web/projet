import { randomUUID } from 'node:crypto';

import { isReservedTestAddress } from './addresses.js';
import { InvalidEventError, parseJobMatchEvent, parseStatusChangedEvent, parseTalentInvitedEvent } from './events.js';
import {
  describeJobMatch, describeStatusChange, describeTalentInvited, isNotifiableStatus, renderJobMatchEmail,
  renderStatusChangedEmail, renderTalentInvitedEmail
} from './templates.js';

/**
 * Traitement d'un JobMatchFoundEvent : enregistre la notification (une seule fois par événement), envoie l'e-mail
 * à l'étudiant éligible, puis publie NotificationDispatchedEvent pour confirmer la remise.
 *
 * Résultats : SENT, DUPLICATE (événement déjà traité, rien n'est renvoyé), SKIPPED (adresse de test avec un vrai
 * serveur SMTP), EMAIL_FAILED (e-mail non parti, l'échec est enregistré). Un événement inexploitable lève
 * InvalidEventError.
 */
export function createJobMatchHandler({ store, mailer, frontendUrl, publishDispatched, skipTestAddresses = false,
  logger = console }) {
  return async function handleJobMatch(rawEvent) {
    const event = parseJobMatchEvent(rawEvent);
    const { title, message } = describeJobMatch(event);

    const saved = await store.insertIfNew({
      eventId: event.eventId,
      recipientUserId: event.candidateId,
      type: 'NEW_JOB_MATCH',
      title,
      message,
      isRead: false,
      createdAt: new Date(),
      data: { jobId: event.jobId, jobTitle: event.jobTitle, companyName: event.companyName, matchingScore: event.matchingScore },
      email: { to: event.candidateEmail, status: 'PENDING' }
    });
    if (!saved) {
      logger.info(`[notification] événement ${event.eventId} déjà traité : ignoré`);
      return { status: 'DUPLICATE' };
    }

    // Avec un vrai serveur SMTP, on n'écrit pas aux adresses de test (example.com...) : elles n'existent pas.
    // La notification reste dans l'historique de l'étudiant, seul l'e-mail est ignoré.
    if (skipTestAddresses && isReservedTestAddress(event.candidateEmail)) {
      await store.markEmail(saved._id, 'SKIPPED_TEST_ADDRESS');
      logger.info(`[notification] ${event.candidateEmail} est une adresse de test : e-mail non envoyé`);
      return { status: 'SKIPPED' };
    }

    try {
      await mailer.send({ to: event.candidateEmail, ...renderJobMatchEmail(event, frontendUrl) });
    } catch (err) {
      await store.markEmail(saved._id, 'FAILED', err.message);
      logger.error(`[notification] e-mail non envoyé à ${event.candidateEmail} : ${err.message}`);
      return { status: 'EMAIL_FAILED' };
    }
    await store.markEmail(saved._id, 'SENT');
    logger.info(`[notification] e-mail envoyé à ${event.candidateEmail} pour l'offre « ${event.jobTitle} »`);

    try {
      await publishDispatched({
        eventId: randomUUID(),
        eventType: 'NOTIFICATION_DISPATCHED',
        notificationId: String(saved._id),
        recipientUserId: event.candidateId,
        channel: 'EMAIL',
        sourceEventId: event.eventId,
        dispatchedAt: new Date().toISOString()
      });
    } catch (err) {
      // L'e-mail est parti : la confirmation est secondaire, on la journalise sans rien annuler.
      logger.error(`[notification] NotificationDispatchedEvent non publié : ${err.message}`);
    }
    return { status: 'SENT' };
  };
}

/**
 * Traitement d'un JobApplicationStatusChangedEvent : quand le recruteur retient, accepte ou refuse une
 * candidature, l'étudiant reçoit un e-mail et la notification est gardée dans son historique.
 *
 * Résultats : SENT, DUPLICATE (déjà traité), SKIPPED (adresse de test avec un vrai serveur SMTP), EMAIL_FAILED,
 * IGNORED (statut sans message, par exemple une candidature retirée par l'étudiant, ou adresse du candidat inconnue :
 * rien n'est enregistré ni envoyé).
 */
export function createStatusChangedHandler({ store, mailer, frontendUrl, publishDispatched, skipTestAddresses = false,
  logger = console }) {
  return async function handleStatusChanged(rawEvent) {
    const event = parseStatusChangedEvent(rawEvent);
    if (!isNotifiableStatus(event.newStatus) || event.candidateEmail === null) {
      logger.info(`[notification] changement de statut ${event.previousStatus} -> ${event.newStatus} sans message à envoyer : ignoré`);
      return { status: 'IGNORED' };
    }
    const { title, message } = describeStatusChange(event);

    const saved = await store.insertIfNew({
      eventId: event.eventId,
      recipientUserId: event.candidateId,
      type: 'APPLICATION_STATUS',
      title,
      message,
      isRead: false,
      createdAt: new Date(),
      data: { applicationId: event.applicationId, jobId: event.jobId, jobTitle: event.jobTitle,
        companyName: event.companyName, status: event.newStatus },
      email: { to: event.candidateEmail, status: 'PENDING' }
    });
    if (!saved) {
      logger.info(`[notification] événement ${event.eventId} déjà traité : ignoré`);
      return { status: 'DUPLICATE' };
    }

    if (skipTestAddresses && isReservedTestAddress(event.candidateEmail)) {
      await store.markEmail(saved._id, 'SKIPPED_TEST_ADDRESS');
      logger.info(`[notification] ${event.candidateEmail} est une adresse de test : e-mail non envoyé`);
      return { status: 'SKIPPED' };
    }

    try {
      await mailer.send({ to: event.candidateEmail, ...renderStatusChangedEmail(event, frontendUrl) });
    } catch (err) {
      await store.markEmail(saved._id, 'FAILED', err.message);
      logger.error(`[notification] e-mail non envoyé à ${event.candidateEmail} : ${err.message}`);
      return { status: 'EMAIL_FAILED' };
    }
    await store.markEmail(saved._id, 'SENT');
    logger.info(`[notification] e-mail « ${event.newStatus} » envoyé à ${event.candidateEmail} pour l'offre « ${event.jobTitle} »`);

    try {
      await publishDispatched({
        eventId: randomUUID(),
        eventType: 'NOTIFICATION_DISPATCHED',
        notificationId: String(saved._id),
        recipientUserId: event.candidateId,
        channel: 'EMAIL',
        sourceEventId: event.eventId,
        dispatchedAt: new Date().toISOString()
      });
    } catch (err) {
      logger.error(`[notification] NotificationDispatchedEvent non publié : ${err.message}`);
    }
    return { status: 'SENT' };
  };
}

/**
 * Traitement d'un JobTalentInvitedEvent : un recruteur invite un étudiant de son vivier de talents à postuler.
 * L'étudiant reçoit un e-mail et la notification est gardée dans son historique.
 *
 * Résultats : SENT, DUPLICATE (déjà traité), SKIPPED (adresse de test avec un vrai serveur SMTP), EMAIL_FAILED.
 */
export function createTalentInvitedHandler({ store, mailer, frontendUrl, publishDispatched, skipTestAddresses = false,
  logger = console }) {
  return async function handleTalentInvited(rawEvent) {
    const event = parseTalentInvitedEvent(rawEvent);
    const { title, message } = describeTalentInvited(event);

    const saved = await store.insertIfNew({
      eventId: event.eventId,
      recipientUserId: event.candidateId,
      type: 'TALENT_INVITATION',
      title,
      message,
      isRead: false,
      createdAt: new Date(),
      data: { jobId: event.jobId, jobTitle: event.jobTitle, companyName: event.companyName, matchingScore: event.matchingScore },
      email: { to: event.candidateEmail, status: 'PENDING' }
    });
    if (!saved) {
      logger.info(`[notification] événement ${event.eventId} déjà traité : ignoré`);
      return { status: 'DUPLICATE' };
    }

    if (skipTestAddresses && isReservedTestAddress(event.candidateEmail)) {
      await store.markEmail(saved._id, 'SKIPPED_TEST_ADDRESS');
      logger.info(`[notification] ${event.candidateEmail} est une adresse de test : e-mail non envoyé`);
      return { status: 'SKIPPED' };
    }

    try {
      await mailer.send({ to: event.candidateEmail, ...renderTalentInvitedEmail(event, frontendUrl) });
    } catch (err) {
      await store.markEmail(saved._id, 'FAILED', err.message);
      logger.error(`[notification] e-mail non envoyé à ${event.candidateEmail} : ${err.message}`);
      return { status: 'EMAIL_FAILED' };
    }
    await store.markEmail(saved._id, 'SENT');
    logger.info(`[notification] invitation envoyée à ${event.candidateEmail} pour l'offre « ${event.jobTitle} »`);

    try {
      await publishDispatched({
        eventId: randomUUID(),
        eventType: 'NOTIFICATION_DISPATCHED',
        notificationId: String(saved._id),
        recipientUserId: event.candidateId,
        channel: 'EMAIL',
        sourceEventId: event.eventId,
        dispatchedAt: new Date().toISOString()
      });
    } catch (err) {
      logger.error(`[notification] NotificationDispatchedEvent non publié : ${err.message}`);
    }
    return { status: 'SENT' };
  };
}

/** Mémorise les jetons révoqués jusqu'à leur expiration (liste en mémoire, perdue au redémarrage). */
export function createTokenRevokedHandler(revokedTokens, now = Date.now) {
  return async event => {
    const expiresAt = Date.parse(event?.expiresAt);
    if (!event?.jti || Number.isNaN(expiresAt)) {
      throw new InvalidEventError('TokenRevokedEvent sans jti ou expiresAt');
    }
    for (const [jti, expiry] of revokedTokens) {
      if (expiry < now()) {
        revokedTokens.delete(jti);
      }
    }
    revokedTokens.set(event.jti, expiresAt);
  };
}
