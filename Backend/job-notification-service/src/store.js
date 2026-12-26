import { MongoClient, ObjectId } from 'mongodb';

// Forme d'une notification renvoyée par l'API (sans détail technique interne).
export function toApi(doc) {
  return {
    id: String(doc._id),
    type: doc.type,
    title: doc.title,
    message: doc.message,
    isRead: Boolean(doc.isRead),
    createdAt: doc.createdAt instanceof Date ? doc.createdAt.toISOString() : doc.createdAt,
    data: doc.data ?? {}
  };
}

/**
 * Historique des notifications dans MongoDB (base skillquest_job_notifications, collection notifications).
 * L'index unique sur eventId garantit qu'un même événement RabbitMQ n'est jamais traité deux fois,
 * même s'il est livré plusieurs fois.
 */
export async function createMongoStore(uri) {
  const client = new MongoClient(uri, { serverSelectionTimeoutMS: 5000 });
  await client.connect();
  const notifications = client.db().collection('notifications');
  await notifications.createIndex({ eventId: 1 }, { unique: true });
  await notifications.createIndex({ recipientUserId: 1, createdAt: -1 });

  return {
    /** Enregistre la notification ; renvoie null si cet événement a déjà été traité. */
    async insertIfNew(doc) {
      try {
        const result = await notifications.insertOne(doc);
        return { ...doc, _id: result.insertedId };
      } catch (err) {
        if (err.code === 11000) {
          return null;
        }
        throw err;
      }
    },

    async markEmail(id, status, error) {
      const set = { 'email.status': status, 'email.updatedAt': new Date() };
      if (error) {
        set['email.error'] = String(error).slice(0, 300);
      }
      await notifications.updateOne({ _id: id }, { $set: set });
    },

    async listForUser(userId, limit) {
      const docs = await notifications.find({ recipientUserId: userId }).sort({ createdAt: -1 }).limit(limit).toArray();
      return docs.map(toApi);
    },

    /** Marque comme lue une notification de CET utilisateur ; renvoie la notification, ou null si introuvable. */
    async markRead(userId, id) {
      if (!ObjectId.isValid(id)) {
        return null;
      }
      const result = await notifications.findOneAndUpdate(
        { _id: new ObjectId(id), recipientUserId: userId },
        { $set: { isRead: true } },
        { returnDocument: 'after' });
      return result ? toApi(result) : null;
    },

    async close() {
      await client.close();
    }
  };
}
