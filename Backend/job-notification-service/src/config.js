// Configuration du service, lue depuis les variables d'environnement (voir .env.example).

function smtpConfig(env) {
  const port = Number(env.SMTP_PORT ?? 2525);
  const host = (env.SMTP_HOST ?? '127.0.0.1').trim();
  return {
    host,
    // Boîte mail de test : sur cette machine, ou conteneur « mailpit » de docker-compose.yml
    local: ['127.0.0.1', 'localhost', 'mailpit'].includes(host),
    port,
    // Port 465 = SSL/TLS dès la connexion ; sinon STARTTLS (587, 2525...)
    secure: env.SMTP_SECURE ? env.SMTP_SECURE.trim() === 'true' : port === 465,
    user: (env.SMTP_USER ?? '').trim(),
    // Les mots de passe d'application Gmail s'affichent avec des espaces : on les retire
    pass: (env.SMTP_PASS ?? '').replace(/\s+/g, ''),
    from: env.MAIL_FROM ?? 'SkillQuest <no-reply@skillquest.local>'
  };
}

export function loadConfig(env = process.env) {
  return {
    port: Number(env.PORT ?? 8088),
    mongoUri: env.MONGODB_URI ?? 'mongodb://localhost:27017/skillquest_job_notifications',
    rabbitUri: env.RABBITMQ_URI ?? 'amqp://guest:guest@localhost:5672',
    // Même secret que auth-service (app.jwt.secret) : les JWT sont signés en HS512.
    jwtSecret: env.JWT_SECRET
      ?? 'skillquest_super_secret_jwt_key_2026_at_least_256_bits_long_and_robust_security',
    eureka: {
      enabled: (env.EUREKA_ENABLED ?? 'true').trim() !== 'false',
      url: env.EUREKA_URL ?? 'http://localhost:8761/eureka'
    },
    smtp: smtpConfig(env),
    // Page où l'étudiant retrouve les offres (lien du bouton de l'e-mail)
    frontendUrl: env.FRONTEND_URL ?? 'http://localhost:8080/jobs-student.html#offres-emploi',
    // Page où le recruteur retrouve ses offres et ses candidats
    recruiterUrl: env.RECRUITER_URL ?? 'http://localhost:8080/jobs-recruiter.html',
    messaging: {
      exchange: 'skillquest.events',
      // Consommé : une notification par étudiant éligible à une nouvelle offre (émis par job-board-service)
      jobMatchQueue: 'notification.job_match.queue',
      jobMatchRoutingKey: 'job.match.found',
      // Consommé : un e-mail à l'étudiant quand le recruteur retient, accepte ou refuse sa candidature
      statusQueue: 'notification.application_status.queue',
      statusRoutingKey: 'job.application.status_changed',
      // Consommé : un e-mail à l'étudiant quand un recruteur l'invite à postuler depuis son vivier de talents
      invitationQueue: 'notification.talent_invited.queue',
      invitationRoutingKey: 'job.talent.invited',
      // Consommé : un e-mail au recruteur quand un étudiant postule à son offre
      submittedQueue: 'notification.application_submitted.queue',
      submittedRoutingKey: 'job.application.submitted',
      // Consommé : un e-mail au recruteur quand l'administrateur accepte ou refuse son offre
      reviewedQueue: 'notification.offer_reviewed.queue',
      reviewedRoutingKey: 'job.offer.reviewed',
      // Publié : confirmation qu'une alerte a bien été remise
      dispatchedRoutingKey: 'notification.alert.dispatched'
    }
  };
}
