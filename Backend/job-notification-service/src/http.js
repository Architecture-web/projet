import express from 'express';
import jwt from 'jsonwebtoken';

const MAX_PAGE_SIZE = 100;

/**
 * API HTTP du service : santé, historique des notifications de l'utilisateur connecté, marquage comme lue.
 * Les JWT sont émis par auth-service (HS512, secret partagé) ; l'identifiant de l'utilisateur est le champ sub.
 */
export function createApp({ store, jwtSecret, revokedTokens = new Map(), allowedOrigins = [], logger = console }) {
  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '10kb' }));

  app.use((req, res, next) => {
    const origin = req.headers.origin;
    if (origin && allowedOrigins.includes(origin)) {
      res.set('Access-Control-Allow-Origin', origin);
      res.set('Vary', 'Origin');
      res.set('Access-Control-Allow-Headers', 'Authorization, Content-Type');
      res.set('Access-Control-Allow-Methods', 'GET, PUT, OPTIONS');
    }
    if (req.method === 'OPTIONS') {
      return res.sendStatus(204);
    }
    next();
  });

  app.get('/health', (req, res) => res.json({ status: 'UP' }));

  function authenticate(req, res, next) {
    const header = req.headers.authorization ?? '';
    const token = header.startsWith('Bearer ') ? header.slice(7) : null;
    if (!token) {
      return res.status(401).json(error(401, 'Unauthorized', 'Token manquant'));
    }
    try {
      const payload = jwt.verify(token, jwtSecret, { algorithms: ['HS512'] });
      if (!payload.sub) {
        throw new Error('sub manquant');
      }
      if (payload.jti && revokedTokens.has(payload.jti)) {
        throw new Error('session fermée');
      }
      req.user = { id: String(payload.sub), roles: Array.isArray(payload.roles) ? payload.roles : [] };
      next();
    } catch {
      res.status(401).json(error(401, 'Unauthorized', 'Token invalide ou expiré'));
    }
  }

  app.get('/api/notifications', authenticate, async (req, res, next) => {
    try {
      const requested = Number.parseInt(req.query.limit ?? '50', 10);
      if (!Number.isInteger(requested) || requested < 1 || requested > MAX_PAGE_SIZE) {
        return res.status(400).json(error(400, 'Bad Request', `limit doit être compris entre 1 et ${MAX_PAGE_SIZE}`));
      }
      res.json(await store.listForUser(req.user.id, requested));
    } catch (err) {
      next(err);
    }
  });

  app.put('/api/notifications/:id/read', authenticate, async (req, res, next) => {
    try {
      const updated = await store.markRead(req.user.id, req.params.id);
      if (!updated) {
        return res.status(404).json(error(404, 'Not Found', 'Notification introuvable'));
      }
      res.json(updated);
    } catch (err) {
      next(err);
    }
  });

  // Filet de sécurité : jamais de détail technique dans la réponse
  // eslint-disable-next-line no-unused-vars
  app.use((err, req, res, next) => {
    logger.error(`[http] erreur : ${err.message}`);
    res.status(500).json(error(500, 'Internal Server Error', 'Erreur interne du serveur'));
  });

  return app;
}

function error(status, name, message) {
  return { timestamp: new Date().toISOString(), status, error: name, message };
}
