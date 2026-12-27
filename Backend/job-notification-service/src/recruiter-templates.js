// Messages destinés aux recruteurs (français). Les valeurs venant d'un événement sont échappées avant d'entrer dans le HTML.

import { escapeHtml } from './templates.js';

/** Contenu commun à l'e-mail et à l'historique : { subject, title, message, body }. */
export function describeApplicationSubmitted(event) {
  return {
    subject: `Nouvelle candidature : ${event.jobTitle}`,
    title: 'Nouvelle candidature reçue',
    message: `${event.candidateName} a postulé à « ${event.jobTitle} » (compatibilité ${event.matchingScore} %)`,
    body: `${event.candidateName} vient de postuler à votre offre. Compatibilité : ${event.matchingScore} %, XP validés : ${event.candidateXP}.`
  };
}

export function describeOfferReviewed(event) {
  if (event.approved) {
    return {
      subject: `Offre publiée : ${event.jobTitle}`,
      title: 'Votre offre est publiée',
      message: `« ${event.jobTitle} » a été acceptée par l'administrateur`,
      body: 'L\'administrateur a accepté votre offre. Elle est maintenant visible par les étudiants.'
    };
  }
  const reason = event.reason ? ` Motif : ${event.reason}` : '';
  return {
    subject: `Offre refusée : ${event.jobTitle}`,
    title: 'Votre offre n\'a pas été acceptée',
    message: `« ${event.jobTitle} » a été refusée.${reason}`,
    body: `L'administrateur n'a pas accepté votre offre.${reason ? `${reason}.` : ''} Vous pouvez la modifier : elle sera de nouveau examinée.`
  };
}

/** E-mail au recruteur ; content vient de describeApplicationSubmitted ou de describeOfferReviewed. */
export function renderRecruiterEmail(event, content, recruiterUrl) {
  const text = [
    `Bonjour ${event.recruiter.name},`,
    '',
    `${content.title}.`,
    '',
    `Offre : ${event.jobTitle} chez ${event.companyName}`,
    content.body,
    '',
    `Voir mes offres : ${recruiterUrl}`,
    '',
    'L\'équipe SkillQuest'
  ].join('\n');

  const html = `<!doctype html>
<html lang="fr"><body style="margin:0;background:#f5f6fa;font-family:Segoe UI,Arial,sans-serif;color:#0f172a">
  <div style="max-width:560px;margin:24px auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden">
    <div style="background:#0f172a;color:#ffffff;padding:18px 24px;font-size:18px;font-weight:700">SkillQuest</div>
    <div style="padding:24px">
      <p style="margin:0 0 12px">Bonjour ${escapeHtml(event.recruiter.name)},</p>
      <p style="margin:0 0 16px;font-size:17px;font-weight:700">${escapeHtml(content.title)}</p>
      <div style="border:1px solid #e2e8f0;border-radius:10px;padding:16px;margin:0 0 16px">
        <div style="font-size:16px;font-weight:700;margin:0 0 4px">${escapeHtml(event.jobTitle)}</div>
        <div style="color:#64748b">${escapeHtml(event.companyName)}</div>
      </div>
      <p style="margin:0 0 20px;color:#475569;font-size:14px">${escapeHtml(content.body)}</p>
      <a href="${escapeHtml(recruiterUrl)}" style="display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;border-radius:8px;padding:10px 18px;font-weight:600">Voir mes offres</a>
    </div>
  </div>
</body></html>`;

  return { subject: content.subject, text, html };
}
