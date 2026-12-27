import nodemailer from 'nodemailer';

/**
 * Options du transport SMTP :
 *  - serveur local de développement (127.0.0.1 / localhost) : sans TLS, sans authentification obligatoire ;
 *  - port 465 (ou SMTP_SECURE=true) : connexion chiffrée dès l'ouverture (SSL/TLS) ;
 *  - autres serveurs (Gmail sur le port 587, Mailtrap...) : STARTTLS obligatoire, pour ne jamais envoyer
 *    l'identifiant et le mot de passe en clair.
 */
export function buildTransportOptions(smtp) {
  const isLocal = smtp.host === '127.0.0.1' || smtp.host === 'localhost';
  const options = {
    host: smtp.host,
    port: smtp.port,
    secure: Boolean(smtp.secure),
    auth: smtp.user ? { user: smtp.user, pass: smtp.pass } : undefined,
    connectionTimeout: 10000,
    greetingTimeout: 10000,
    socketTimeout: 20000
  };
  if (isLocal) {
    options.ignoreTLS = true;
  } else if (!options.secure) {
    options.requireTLS = true;
  }
  return options;
}

/** Vrai si l'envoi se fait vers un vrai serveur (et non vers le serveur local de développement). */
export function isRealSmtp(smtp) {
  return smtp.host !== '127.0.0.1' && smtp.host !== 'localhost';
}

/**
 * Envoi d'e-mails via SMTP. Renvoie un objet { send({ to, subject, text, html }), verify(), close() }
 * facile à remplacer dans les tests.
 */
export function createMailer(smtp) {
  // Sans TLS uniquement vers le serveur local de développement ; ailleurs, buildTransportOptions impose TLS
  const transport = nodemailer.createTransport(buildTransportOptions(smtp)); // NOSONAR

  return {
    async send({ to, subject, text, html }) {
      const info = await transport.sendMail({ from: smtp.from, to, subject, text, html });
      return { messageId: info.messageId, accepted: info.accepted, rejected: info.rejected };
    },
    /** Vérifie la connexion et l'authentification SMTP sans envoyer d'e-mail. */
    async verify() {
      await transport.verify();
    },
    close() {
      transport.close();
    }
  };
}
