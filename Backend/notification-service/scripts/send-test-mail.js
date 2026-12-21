// Vérifie l'envoi d'e-mails : node scripts/send-test-mail.js destinataire@exemple.com
// (ou : npm run test-mail -- destinataire@exemple.com). Utilise exactement la configuration du service.
import { loadConfig } from '../src/config.js';
import { createMailer, isRealSmtp } from '../src/mailer.js';

const recipient = process.argv[2];
if (!recipient || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(recipient)) {
  console.error('Usage : node scripts/send-test-mail.js destinataire@exemple.com');
  process.exit(2);
}

const config = loadConfig();
const real = isRealSmtp(config.smtp);
console.log(`Serveur SMTP : ${config.smtp.host}:${config.smtp.port} (${real ? 'VRAI serveur' : 'serveur local de développement : aucun e-mail réel'})`);
if (real && !config.smtp.user) {
  console.error('SMTP_USER est vide : renseignez le fichier .env (voir .env.example).');
  process.exit(1);
}

const mailer = createMailer(config.smtp);
try {
  console.log('Vérification de la connexion et de l\'authentification…');
  await mailer.verify();
  console.log('Connexion OK. Envoi de l\'e-mail de test…');
  const result = await mailer.send({
    to: recipient,
    subject: 'SkillQuest : test d\'envoi des notifications',
    text: 'Bonjour,\n\nCet e-mail confirme que le service de notifications de SkillQuest peut envoyer des e-mails.\n\nL\'équipe SkillQuest',
    html: '<p>Bonjour,</p><p>Cet e-mail confirme que le service de notifications de <strong>SkillQuest</strong> peut envoyer des e-mails.</p><p>L\'équipe SkillQuest</p>'
  });
  const accepted = (result.accepted ?? []).length > 0;
  console.log(accepted ? `E-mail accepté par le serveur pour ${recipient}.` : `Le serveur a REFUSÉ ${recipient} : ${(result.rejected ?? []).join(', ')}`);
  process.exitCode = accepted ? 0 : 1;
} catch (err) {
  console.error(`ÉCHEC : ${err.message}`);
  if (/Invalid login|535|Username and Password not accepted/i.test(err.message)) {
    console.error('→ Identifiant ou mot de passe SMTP refusé. Avec Gmail, il faut un « mot de passe d\'application » (pas le mot de passe du compte).');
  }
  process.exitCode = 1;
} finally {
  mailer.close();
}
