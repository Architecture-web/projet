// Contenu des e-mails (français). Toutes les valeurs venant d'un événement sont échappées avant d'entrer dans le HTML.

const CONTRACTS = {
  CDI: 'CDI',
  CDD: 'CDD',
  INTERNSHIP: 'Stage',
  PFE: 'PFE',
  APPRENTICESHIP: 'Alternance',
  FREELANCE: 'Freelance'
};

export function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

export function contractLabel(code) {
  return CONTRACTS[code] ?? code ?? '';
}

/** « 2026-12-31 » devient « 31/12/2026 » ; une valeur absente ou invalide donne une chaîne vide. */
export function formatDeadline(isoDate) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate ?? '');
  return match ? `${match[3]}/${match[2]}/${match[1]}` : '';
}

/** E-mail « Une nouvelle offre correspond à votre profil », envoyé à un étudiant éligible. */
export function renderJobMatchEmail(event, frontendUrl) {
  const contract = contractLabel(event.contractType);
  const skills = event.requiredSkills.length ? event.requiredSkills.join(', ') : 'aucune compétence particulière';
  const details = [event.companyName, event.location, contract].filter(Boolean).join(' · ');
  const deadline = formatDeadline(event.applicationDeadline);

  const subject = `Nouvelle offre pour vous : ${event.jobTitle} chez ${event.companyName}`;

  const text = [
    `Bonjour ${event.candidateName},`,
    '',
    'Une nouvelle offre vient d\'être publiée sur SkillQuest et correspond à votre profil.',
    '',
    `${event.jobTitle}`,
    details,
    `Compétences demandées : ${skills}`,
    `XP minimum : ${event.minimumRequiredXP}`,
    ...(deadline ? [`Date limite pour postuler : ${deadline}`] : []),
    `Votre compatibilité : ${event.matchingScore} %`,
    '',
    'Vous la recevez parce que votre XP atteint le minimum exigé et que vous avez validé au moins une des compétences demandées.',
    `Pour la consulter et postuler : ${frontendUrl}`,
    '',
    'L\'équipe SkillQuest'
  ].join('\n');

  const html = `<!doctype html>
<html lang="fr"><body style="margin:0;background:#f5f6fa;font-family:Segoe UI,Arial,sans-serif;color:#0f172a">
  <div style="max-width:560px;margin:24px auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden">
    <div style="background:#0f172a;color:#ffffff;padding:18px 24px;font-size:18px;font-weight:700">SkillQuest</div>
    <div style="padding:24px">
      <p style="margin:0 0 12px">Bonjour ${escapeHtml(event.candidateName)},</p>
      <p style="margin:0 0 16px">Une nouvelle offre vient d'être publiée et <strong>correspond à votre profil</strong>.</p>
      <div style="border:1px solid #e2e8f0;border-radius:10px;padding:16px;margin:0 0 16px">
        <div style="font-size:18px;font-weight:700;margin:0 0 4px">${escapeHtml(event.jobTitle)}</div>
        <div style="color:#64748b;margin:0 0 10px">${escapeHtml(details)}</div>
        <div style="margin:0 0 6px"><strong>Compétences demandées :</strong> ${escapeHtml(skills)}</div>
        <div style="margin:0 0 6px"><strong>XP minimum :</strong> ${escapeHtml(event.minimumRequiredXP)}</div>${deadline
          ? `
        <div style="margin:0 0 6px"><strong>Date limite pour postuler :</strong> ${escapeHtml(deadline)}</div>`
          : ''}
        <div><strong>Votre compatibilité :</strong>
          <span style="background:#dcfce7;color:#15803d;border-radius:999px;padding:2px 10px;font-weight:700">${escapeHtml(event.matchingScore)} %</span></div>
      </div>
      <p style="margin:0 0 20px;color:#475569;font-size:13px">Vous recevez ce message parce que votre XP atteint le minimum exigé et que vous avez validé au moins une des compétences demandées.</p>
      <a href="${escapeHtml(frontendUrl)}" style="display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;border-radius:8px;padding:10px 18px;font-weight:600">Voir l'offre et postuler</a>
    </div>
  </div>
</body></html>`;

  return { subject, text, html };
}

/** Titre et message de la notification enregistrée dans l'historique de l'étudiant. */
export function describeJobMatch(event) {
  return {
    title: 'Une nouvelle offre correspond à votre profil',
    message: `${event.jobTitle} chez ${event.companyName} (compatibilité ${event.matchingScore} %)`
  };
}

// Message envoyé à l'étudiant selon la décision prise sur sa candidature (WITHDRAWN et UNDER_REVIEW n'en ont pas).
const STATUS_MESSAGES = {
  INTERVIEW: {
    label: 'Entretien',
    color: '#1d4ed8',
    background: '#dbeafe',
    headline: 'Vous êtes retenu pour un entretien',
    body: company => `${company} a retenu votre candidature. Le recruteur va vous contacter pour fixer l'entretien.`
  },
  ACCEPTED: {
    label: 'Acceptée',
    color: '#15803d',
    background: '#dcfce7',
    headline: 'Félicitations, votre candidature est acceptée',
    body: company => `${company} a accepté votre candidature. Le recruteur vous contactera pour la suite.`
  },
  REJECTED: {
    label: 'Non retenue',
    color: '#b91c1c',
    background: '#fee2e2',
    headline: 'Votre candidature n\'a pas été retenue',
    body: company => `${company} n'a pas retenu votre candidature cette fois. Continuez à gagner de l'XP et des badges : d'autres offres vous attendent.`
  }
};

// Fuseau d'affichage des dates d'entretien (les dates voyagent en UTC dans les événements)
const DISPLAY_TIME_ZONE = 'Africa/Tunis';
const INTERVIEW_MINUTES = 60;

/** « 2027-01-15T09:30:00Z » devient « vendredi 15 janvier 2027 à 10:30 » (heure de Tunis) ; invalide : chaîne vide. */
export function formatInterviewDate(iso) {
  if (!iso || Number.isNaN(Date.parse(iso))) return '';
  const date = new Date(iso);
  const day = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'full', timeZone: DISPLAY_TIME_ZONE }).format(date);
  const time = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', timeZone: DISPLAY_TIME_ZONE }).format(date);
  return `${day} à ${time}`;
}

const calendarStamp = date => date.toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z');

/** Lien « Ajouter à Google Calendar » : un événement pré-rempli (une heure par défaut), sans connexion à l'API. */
export function googleCalendarUrl({ title, startIso, details = '', location = '', minutes = INTERVIEW_MINUTES }) {
  const start = new Date(startIso);
  const end = new Date(start.getTime() + minutes * 60_000);
  const params = new URLSearchParams({
    action: 'TEMPLATE',
    text: title,
    dates: `${calendarStamp(start)}/${calendarStamp(end)}`,
    details,
    location
  });
  return `https://calendar.google.com/calendar/render?${params.toString()}`;
}

/** Le changement de statut mérite-t-il un message à l'étudiant ? */
export function isNotifiableStatus(status) {
  return Object.hasOwn(STATUS_MESSAGES, status);
}

/** E-mail « Votre candidature a évolué », envoyé à l'étudiant quand le recruteur change le statut. */
export function renderStatusChangedEmail(event, frontendUrl) {
  const info = STATUS_MESSAGES[event.newStatus];
  const moved = event.newStatus === 'INTERVIEW' && event.previousStatus === 'INTERVIEW';
  const headline = moved ? 'Votre entretien a été déplacé' : info.headline;
  const when = event.newStatus === 'INTERVIEW' ? formatInterviewDate(event.interviewAt) : '';
  const where = when ? event.interviewLocation ?? '' : '';
  const body = when
    ? `${event.companyName} vous attend à la date ci-dessus. Pensez à l'ajouter à votre agenda.`
    : info.body(event.companyName);
  const calendarUrl = when
    ? googleCalendarUrl({
      title: `Entretien ${event.companyName} : ${event.jobTitle}`,
      startIso: event.interviewAt,
      details: `Entretien pour l'offre « ${event.jobTitle} » chez ${event.companyName} (SkillQuest).`,
      location: where
    })
    : '';
  const text = [
    `Bonjour ${event.candidateName},`,
    '',
    `${headline}.`,
    '',
    `Offre : ${event.jobTitle} chez ${event.companyName}`,
    `Statut de votre candidature : ${info.label}`,
    ...(when ? ['', `Date de l'entretien : ${when} (heure de Tunis)`, ...(where ? [`Lieu ou lien : ${where}`] : []),
      `Ajouter à Google Calendar : ${calendarUrl}`] : []),
    '',
    body,
    `Suivre toutes vos candidatures : ${frontendUrl}`,
    '',
    'L\'équipe SkillQuest'
  ].join('\n');

  const html = `<!doctype html>
<html lang="fr"><body style="margin:0;background:#f5f6fa;font-family:Segoe UI,Arial,sans-serif;color:#0f172a">
  <div style="max-width:560px;margin:24px auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden">
    <div style="background:#0f172a;color:#ffffff;padding:18px 24px;font-size:18px;font-weight:700">SkillQuest</div>
    <div style="padding:24px">
      <p style="margin:0 0 12px">Bonjour ${escapeHtml(event.candidateName)},</p>
      <p style="margin:0 0 16px;font-size:17px;font-weight:700">${escapeHtml(headline)}</p>
      <div style="border:1px solid #e2e8f0;border-radius:10px;padding:16px;margin:0 0 16px">
        <div style="font-size:16px;font-weight:700;margin:0 0 4px">${escapeHtml(event.jobTitle)}</div>
        <div style="color:#64748b;margin:0 0 10px">${escapeHtml(event.companyName)}</div>
        <div><strong>Statut :</strong>
          <span style="background:${info.background};color:${info.color};border-radius:999px;padding:2px 10px;font-weight:700">${escapeHtml(info.label)}</span></div>${when
          ? `
        <div style="margin:10px 0 0"><strong>Entretien :</strong> ${escapeHtml(when)} <span style="color:#64748b">(heure de Tunis)</span></div>${where
            ? `
        <div style="margin:6px 0 0"><strong>Lieu ou lien :</strong> ${escapeHtml(where)}</div>`
            : ''}`
          : ''}
      </div>
      <p style="margin:0 0 20px;color:#475569;font-size:14px">${escapeHtml(body)}</p>${when
        ? `
      <p style="margin:0 0 12px"><a href="${escapeHtml(calendarUrl)}" style="display:inline-block;background:#ffffff;color:#1d4ed8;text-decoration:none;border:1px solid #bfdbfe;border-radius:8px;padding:9px 16px;font-weight:600">Ajouter à Google Calendar</a></p>`
        : ''}
      <a href="${escapeHtml(frontendUrl)}" style="display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;border-radius:8px;padding:10px 18px;font-weight:600">Voir mes candidatures</a>
    </div>
  </div>
</body></html>`;

  const subject = moved
    ? `Entretien déplacé : ${event.jobTitle} chez ${event.companyName}`
    : `${info.label} : ${event.jobTitle} chez ${event.companyName}`;
  return { subject, text, html };
}

/** Titre et message de la notification enregistrée dans l'historique de l'étudiant. */
export function describeStatusChange(event) {
  const info = STATUS_MESSAGES[event.newStatus];
  const moved = event.newStatus === 'INTERVIEW' && event.previousStatus === 'INTERVIEW';
  const when = event.newStatus === 'INTERVIEW' ? formatInterviewDate(event.interviewAt) : '';
  return {
    title: moved ? 'Votre entretien a été déplacé' : info.headline,
    message: `${event.jobTitle} chez ${event.companyName} : ${info.label}${when ? ` (${when})` : ''}`
  };
}

/** E-mail « Une entreprise vous invite à postuler », envoyé à l'étudiant invité depuis le vivier de talents. */
export function renderTalentInvitedEmail(event, frontendUrl) {
  const contract = contractLabel(event.contractType);
  const skills = event.requiredSkills.length ? event.requiredSkills.join(', ') : 'aucune compétence particulière';
  const details = [event.companyName, event.location, contract].filter(Boolean).join(' · ');
  const deadline = formatDeadline(event.applicationDeadline);

  const subject = `${event.companyName} vous invite à postuler : ${event.jobTitle}`;

  const text = [
    `Bonjour ${event.candidateName},`,
    '',
    `${event.companyName} a repéré votre profil sur SkillQuest et vous invite à postuler à son offre.`,
    '',
    `${event.jobTitle}`,
    details,
    `Compétences demandées : ${skills}`,
    `XP minimum : ${event.minimumRequiredXP}`,
    ...(deadline ? [`Date limite pour postuler : ${deadline}`] : []),
    `Votre compatibilité : ${event.matchingScore} %`,
    '',
    'Cette invitation ne vous engage à rien : c\'est à vous de décider si vous postulez.',
    `Pour consulter l'offre et postuler : ${frontendUrl}`,
    '',
    'L\'équipe SkillQuest'
  ].join('\n');

  const html = `<!doctype html>
<html lang="fr"><body style="margin:0;background:#f5f6fa;font-family:Segoe UI,Arial,sans-serif;color:#0f172a">
  <div style="max-width:560px;margin:24px auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden">
    <div style="background:#0f172a;color:#ffffff;padding:18px 24px;font-size:18px;font-weight:700">SkillQuest</div>
    <div style="padding:24px">
      <p style="margin:0 0 12px">Bonjour ${escapeHtml(event.candidateName)},</p>
      <p style="margin:0 0 16px"><strong>${escapeHtml(event.companyName)}</strong> a repéré votre profil et <strong>vous invite à postuler</strong> à son offre.</p>
      <div style="border:1px solid #e2e8f0;border-radius:10px;padding:16px;margin:0 0 16px">
        <div style="font-size:18px;font-weight:700;margin:0 0 4px">${escapeHtml(event.jobTitle)}</div>
        <div style="color:#64748b;margin:0 0 10px">${escapeHtml(details)}</div>
        <div style="margin:0 0 6px"><strong>Compétences demandées :</strong> ${escapeHtml(skills)}</div>
        <div style="margin:0 0 6px"><strong>XP minimum :</strong> ${escapeHtml(event.minimumRequiredXP)}</div>${deadline
          ? `
        <div style="margin:0 0 6px"><strong>Date limite pour postuler :</strong> ${escapeHtml(deadline)}</div>`
          : ''}
        <div><strong>Votre compatibilité :</strong>
          <span style="background:#dcfce7;color:#15803d;border-radius:999px;padding:2px 10px;font-weight:700">${escapeHtml(event.matchingScore)} %</span></div>
      </div>
      <p style="margin:0 0 20px;color:#475569;font-size:13px">Cette invitation ne vous engage à rien : c'est à vous de décider si vous postulez.</p>
      <a href="${escapeHtml(frontendUrl)}" style="display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;border-radius:8px;padding:10px 18px;font-weight:600">Voir l'offre et postuler</a>
    </div>
  </div>
</body></html>`;

  return { subject, text, html };
}

/** Titre et message de la notification enregistrée dans l'historique de l'étudiant. */
export function describeTalentInvited(event) {
  return {
    title: `${event.companyName} vous invite à postuler`,
    message: `${event.jobTitle} chez ${event.companyName} (compatibilité ${event.matchingScore} %)`
  };
}
