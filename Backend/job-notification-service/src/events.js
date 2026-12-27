// Validation des événements reçus de RabbitMQ.

const JOB_MATCH_TYPE = 'JOB_MATCH_FOUND';

export class InvalidEventError extends Error {}

function requireText(event, field) {
  const value = event[field];
  if (typeof value !== 'string' || value.trim() === '') {
    throw new InvalidEventError(`champ obligatoire manquant ou vide : ${field}`);
  }
  return value.trim();
}

/** Forme nom@domaine.ext, sans espace. Le temps de calcul reste proportionnel à la longueur du texte. */
export function isEmail(value) {
  const [local, domain, ...rest] = value.split('@');
  return rest.length === 0 && Boolean(local) && Boolean(domain) && !/\s/.test(value)
    && domain.slice(1, -1).includes('.');
}

/**
 * Vérifie et normalise un JobMatchFoundEvent publié par job-board-service.
 * @throws {InvalidEventError} si l'événement est inexploitable (il sera alors écarté, pas rejoué)
 */
export function parseJobMatchEvent(raw) {
  return parseOfferEvent(raw, JOB_MATCH_TYPE);
}

const TALENT_INVITED_TYPE = 'JOB_TALENT_INVITED';

/**
 * Vérifie et normalise un JobTalentInvitedEvent publié par job-board-service : un recruteur invite un étudiant
 * du vivier de talents à postuler à son offre. Mêmes champs qu'une offre qui correspond (offre, étudiant, score).
 * @throws {InvalidEventError} si l'événement est inexploitable (il sera alors écarté, pas rejoué)
 */
export function parseTalentInvitedEvent(raw) {
  return parseOfferEvent(raw, TALENT_INVITED_TYPE);
}

// Ce que les événements « offre + étudiant » ont en commun : nouvelle offre qui correspond, invitation d'un recruteur.
function parseOfferEvent(raw, expectedType) {
  if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) {
    throw new InvalidEventError('le message n\'est pas un objet JSON');
  }
  if (raw.eventType !== expectedType) {
    throw new InvalidEventError(`type d'événement inattendu : ${raw.eventType}`);
  }
  const email = requireText(raw, 'candidateEmail');
  if (!isEmail(email)) {
    throw new InvalidEventError(`adresse e-mail invalide : ${email}`);
  }
  return {
    eventId: requireText(raw, 'eventId'),
    jobId: requireText(raw, 'jobId'),
    jobTitle: requireText(raw, 'jobTitle'),
    companyName: requireText(raw, 'companyName'),
    location: typeof raw.location === 'string' ? raw.location.trim() : '',
    contractType: typeof raw.contractType === 'string' ? raw.contractType : null,
    requiredSkills: Array.isArray(raw.requiredSkills) ? raw.requiredSkills.filter(s => typeof s === 'string') : [],
    minimumRequiredXP: Number.isFinite(raw.minimumRequiredXP) ? raw.minimumRequiredXP : 0,
    candidateId: requireText(raw, 'candidateId'),
    candidateEmail: email,
    candidateName: typeof raw.candidateName === 'string' && raw.candidateName.trim() !== '' ? raw.candidateName.trim() : email,
    matchingScore: Number.isFinite(raw.matchingScore) ? Math.round(raw.matchingScore) : 0,
    matchedSkills: Number.isFinite(raw.matchedSkills) ? raw.matchedSkills : 0,
    publishedAt: typeof raw.publishedAt === 'string' ? raw.publishedAt : new Date().toISOString(),
    // Dernier jour pour postuler (AAAA-MM-JJ) ; absent quand l'offre n'a pas de date limite
    applicationDeadline: typeof raw.applicationDeadline === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(raw.applicationDeadline)
      ? raw.applicationDeadline
      : null
  };
}

const STATUS_CHANGED_TYPE = 'JOB_APPLICATION_STATUS_CHANGED';

/**
 * Vérifie et normalise un JobApplicationStatusChangedEvent publié par job-board-service.
 * L'adresse e-mail du candidat est facultative : absente (ou invalide), le message ne peut pas être envoyé,
 * mais l'événement reste valide (il est simplement ignoré par le gestionnaire).
 * @throws {InvalidEventError} si l'événement est inexploitable (il sera alors écarté, pas rejoué)
 */
export function parseStatusChangedEvent(raw) {
  if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) {
    throw new InvalidEventError('le message n\'est pas un objet JSON');
  }
  if (raw.eventType !== STATUS_CHANGED_TYPE) {
    throw new InvalidEventError(`type d'événement inattendu : ${raw.eventType}`);
  }
  const email = typeof raw.candidateEmail === 'string' ? raw.candidateEmail.trim() : '';
  const validEmail = isEmail(email) ? email : null;
  return {
    eventId: requireText(raw, 'eventId'),
    applicationId: requireText(raw, 'applicationId'),
    jobId: requireText(raw, 'jobId'),
    jobTitle: requireText(raw, 'jobTitle'),
    companyName: requireText(raw, 'companyName'),
    candidateId: requireText(raw, 'candidateId'),
    previousStatus: typeof raw.previousStatus === 'string' ? raw.previousStatus : null,
    newStatus: requireText(raw, 'newStatus'),
    candidateEmail: validEmail,
    candidateName: typeof raw.candidateName === 'string' && raw.candidateName.trim() !== ''
      ? raw.candidateName.trim()
      : validEmail,
    // Entretien fixé par le recruteur : date ISO valide (sinon absente) et lieu ou lien de visio
    interviewAt: typeof raw.interviewAt === 'string' && !Number.isNaN(Date.parse(raw.interviewAt)) ? raw.interviewAt : null,
    interviewLocation: typeof raw.interviewLocation === 'string' && raw.interviewLocation.trim() !== ''
      ? raw.interviewLocation.trim()
      : null
  };
}

function optionalText(value) {
  return typeof value === 'string' && value.trim() !== '' ? value.trim() : null;
}

/** Destinataire recruteur ; l'adresse vaut null si job-board-service n'a pas pu la lire (l'événement est ignoré). */
function parseRecruiter(raw) {
  const email = optionalText(raw.recruiterEmail);
  const validEmail = email !== null && isEmail(email) ? email : null;
  return { id: requireText(raw, 'recruiterId'), email: validEmail, name: optionalText(raw.recruiterName) ?? validEmail };
}

function requireType(raw, expectedType) {
  if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) {
    throw new InvalidEventError('le message n\'est pas un objet JSON');
  }
  if (raw.eventType !== expectedType) {
    throw new InvalidEventError(`type d'événement inattendu : ${raw.eventType}`);
  }
}

/**
 * Vérifie et normalise un JobApplicationSubmittedEvent : un étudiant a postulé à l'offre d'un recruteur.
 * @throws {InvalidEventError} si l'événement est inexploitable (il sera alors écarté, pas rejoué)
 */
export function parseApplicationSubmittedEvent(raw) {
  requireType(raw, 'JOB_APPLICATION_SUBMITTED');
  return {
    eventId: requireText(raw, 'eventId'),
    applicationId: requireText(raw, 'applicationId'),
    jobId: requireText(raw, 'jobId'),
    jobTitle: requireText(raw, 'jobTitle'),
    companyName: requireText(raw, 'companyName'),
    recruiter: parseRecruiter(raw),
    candidateName: optionalText(raw.candidateName) ?? 'Un étudiant',
    matchingScore: Number.isFinite(raw.matchingScore) ? Math.round(raw.matchingScore) : 0,
    candidateXP: Number.isFinite(raw.verifiedCandidateXP) ? raw.verifiedCandidateXP : 0
  };
}

/**
 * Vérifie et normalise un JobOfferReviewedEvent : l'administrateur a accepté ou refusé l'offre d'un recruteur.
 * @throws {InvalidEventError} si l'événement est inexploitable (il sera alors écarté, pas rejoué)
 */
export function parseOfferReviewedEvent(raw) {
  requireType(raw, 'JOB_OFFER_REVIEWED');
  const decision = requireText(raw, 'decision');
  if (decision !== 'APPROVED' && decision !== 'REJECTED') {
    throw new InvalidEventError(`décision inattendue : ${decision}`);
  }
  return {
    eventId: requireText(raw, 'eventId'),
    jobId: requireText(raw, 'jobId'),
    jobTitle: requireText(raw, 'jobTitle'),
    companyName: requireText(raw, 'companyName'),
    recruiter: parseRecruiter(raw),
    approved: decision === 'APPROVED',
    reason: optionalText(raw.reason)
  };
}
