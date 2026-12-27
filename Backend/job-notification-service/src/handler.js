import { randomUUID } from 'node:crypto';

import { isReservedTestAddress } from './addresses.js';
import {
  InvalidEventError, parseApplicationSubmittedEvent, parseJobMatchEvent, parseOfferReviewedEvent,
  parseStatusChangedEvent, parseTalentInvitedEvent
} from './events.js';
import {
  describeApplicationSubmitted, describeOfferReviewed, renderRecruiterEmail
} from './recruiter-templates.js';
import {
  describeJobMatch, describeStatusChange, describeTalentInvited, isNotifiableStatus, renderJobMatchEmail,
  renderStatusChangedEmail, renderTalentInvitedEmail
} from './templates.js';

/**
 * Partie commune à toutes les notifications (au candidat, sauf si « recipient » est donné) : enregistre (une seule fois par événement), envoie l'e-mail, puis
 * publie NotificationDispatchedEvent pour confirmer la remise.
 *
 * Résultats : SENT, DUPLICATE (événement déjà traité, rien n'est renvoyé), SKIPPED (adresse de test avec un vrai
 * serveur SMTP), EMAIL_FAILED (e-mail non parti, l'échec est enregistré).
 */
function createNotifier({ store, mailer, publishDispatched, skipTestAddresses = false, logger = console }) {
  return async function notify(event, { type, title, message, data, renderEmail, sentLabel, recipient }) {
    const { id: recipientId, email: recipientEmail } =
      recipient ?? { id: event.candidateId, email: event.candidateEmail };
    const saved = await store.insertIfNew({
      eventId: event.eventId,
      recipientUserId: recipientId,
      type,
      title,
      message,
      isRead: false,
      createdAt: new Date(),
      data,
      email: { to: recipientEmail, status: 'PENDING' }
    });
    if (!saved) {
      logger.info(`[notification] événement ${event.eventId} déjà traité : ignoré`);
      return { status: 'DUPLICATE' };
    }

    // Avec un vrai serveur SMTP, on n'écrit pas aux adresses de test (example.com...) : elles n'existent pas.
    // La notification reste dans l'historique de l'étudiant, seul l'e-mail est ignoré.
    if (skipTestAddresses && isReservedTestAddress(recipientEmail)) {
      await store.markEmail(saved._id, 'SKIPPED_TEST_ADDRESS');
      logger.info(`[notification] ${recipientEmail} est une adresse de test : e-mail non envoyé`);
      return { status: 'SKIPPED' };
    }

    try {
      await mailer.send({ to: recipientEmail, ...renderEmail() });
    } catch (err) {
      await store.markEmail(saved._id, 'FAILED', err.message);
      logger.error(`[notification] e-mail non envoyé à ${recipientEmail} : ${err.message}`);
      return { status: 'EMAIL_FAILED' };
    }
    await store.markEmail(saved._id, 'SENT');
    logger.info(`[notification] ${sentLabel} à ${recipientEmail} pour l'offre « ${event.jobTitle} »`);

    try {
      await publishDispatched({
        eventId: randomUUID(),
        eventType: 'NOTIFICATION_DISPATCHED',
        notificationId: String(saved._id),
        recipientUserId: recipientId,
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

const offerData = event => ({ jobId: event.jobId, jobTitle: event.jobTitle, companyName: event.companyName,
  matchingScore: event.matchingScore });

/**
 * Traitement d'un JobMatchFoundEvent : une offre correspond à l'étudiant. Résultats : voir createNotifier.
 * Un événement inexploitable lève InvalidEventError.
 */
export function createJobMatchHandler({ frontendUrl, ...dependencies }) {
  const notify = createNotifier(dependencies);
  return async function handleJobMatch(rawEvent) {
    const event = parseJobMatchEvent(rawEvent);
    return notify(event, {
      type: 'NEW_JOB_MATCH',
      ...describeJobMatch(event),
      data: offerData(event),
      renderEmail: () => renderJobMatchEmail(event, frontendUrl),
      sentLabel: 'e-mail envoyé'
    });
  };
}

/**
 * Traitement d'un JobApplicationStatusChangedEvent : quand le recruteur retient, accepte ou refuse une
 * candidature, l'étudiant reçoit un e-mail et la notification est gardée dans son historique.
 *
 * Résultats : ceux de createNotifier, ou IGNORED (statut sans message, par exemple une candidature retirée par
 * l'étudiant, ou adresse du candidat inconnue : rien n'est enregistré ni envoyé).
 */
export function createStatusChangedHandler({ frontendUrl, ...dependencies }) {
  const { logger = console } = dependencies;
  const notify = createNotifier(dependencies);
  return async function handleStatusChanged(rawEvent) {
    const event = parseStatusChangedEvent(rawEvent);
    if (!isNotifiableStatus(event.newStatus) || event.candidateEmail === null) {
      logger.info(`[notification] changement de statut ${event.previousStatus} -> ${event.newStatus} sans message à envoyer : ignoré`);
      return { status: 'IGNORED' };
    }
    return notify(event, {
      type: 'APPLICATION_STATUS',
      ...describeStatusChange(event),
      data: { applicationId: event.applicationId, jobId: event.jobId, jobTitle: event.jobTitle,
        companyName: event.companyName, status: event.newStatus },
      renderEmail: () => renderStatusChangedEmail(event, frontendUrl),
      sentLabel: `e-mail « ${event.newStatus} » envoyé`
    });
  };
}

/**
 * Traitement d'un JobTalentInvitedEvent : un recruteur invite un étudiant de son vivier de talents à postuler.
 * L'étudiant reçoit un e-mail et la notification est gardée dans son historique. Résultats : voir createNotifier.
 */
export function createTalentInvitedHandler({ frontendUrl, ...dependencies }) {
  const notify = createNotifier(dependencies);
  return async function handleTalentInvited(rawEvent) {
    const event = parseTalentInvitedEvent(rawEvent);
    return notify(event, {
      type: 'TALENT_INVITATION',
      ...describeTalentInvited(event),
      data: offerData(event),
      renderEmail: () => renderTalentInvitedEmail(event, frontendUrl),
      sentLabel: 'invitation envoyée'
    });
  };
}

/** Notification au recruteur d'une offre ; IGNORED si job-board-service n'a pas pu lire son adresse. */
function createRecruiterHandler({ recruiterUrl, ...dependencies }, { parse, describe, type, data, sentLabel }) {
  const { logger = console } = dependencies;
  const notify = createNotifier(dependencies);
  return async function handleRecruiterEvent(rawEvent) {
    const event = parse(rawEvent);
    if (event.recruiter.email === null) {
      logger.info(`[notification] événement ${event.eventId} : adresse du recruteur inconnue, ignoré`);
      return { status: 'IGNORED' };
    }
    const content = describe(event);
    return notify(event, {
      type,
      title: content.title,
      message: content.message,
      data: { jobId: event.jobId, jobTitle: event.jobTitle, companyName: event.companyName, ...data(event) },
      renderEmail: () => renderRecruiterEmail(event, content, recruiterUrl),
      sentLabel,
      recipient: event.recruiter
    });
  };
}

/** Traitement d'un JobApplicationSubmittedEvent : le recruteur apprend qu'un étudiant a postulé à son offre. */
export function createApplicationSubmittedHandler(dependencies) {
  return createRecruiterHandler(dependencies, {
    parse: parseApplicationSubmittedEvent,
    describe: describeApplicationSubmitted,
    type: 'APPLICATION_RECEIVED',
    data: event => ({ applicationId: event.applicationId, matchingScore: event.matchingScore }),
    sentLabel: 'candidature reçue : e-mail envoyé'
  });
}

/** Traitement d'un JobOfferReviewedEvent : le recruteur apprend la décision de l'administrateur sur son offre. */
export function createOfferReviewedHandler(dependencies) {
  return createRecruiterHandler(dependencies, {
    parse: parseOfferReviewedEvent,
    describe: describeOfferReviewed,
    type: 'OFFER_REVIEWED',
    data: event => ({ approved: event.approved }),
    sentLabel: 'décision sur l\'offre : e-mail envoyé'
  });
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
