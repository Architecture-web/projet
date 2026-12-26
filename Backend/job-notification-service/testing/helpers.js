// Doubles de test : un stockage en mémoire et un événement d'exemple.

export function validEvent(overrides = {}) {
  return {
    eventId: 'evt-1',
    eventType: 'JOB_MATCH_FOUND',
    jobId: 'job-1',
    jobTitle: 'Développeur Backend Java',
    companyName: 'TechScale Solutions',
    location: 'Paris',
    contractType: 'INTERNSHIP',
    requiredSkills: ['Java', 'RabbitMQ'],
    minimumRequiredXP: 100,
    candidateId: 'student-1',
    candidateEmail: 'sarra@example.com',
    candidateName: 'Sarra Benali',
    matchingScore: 85,
    matchedSkills: 1,
    publishedAt: '2026-12-06T15:00:00Z',
    ...overrides
  };
}

/** Stockage en mémoire qui respecte le même contrat que le vrai stockage MongoDB. */
export function memoryStore() {
  const docs = [];
  let seq = 0;
  return {
    docs,
    async insertIfNew(doc) {
      if (docs.some(d => d.eventId === doc.eventId)) {
        return null;
      }
      const saved = { ...doc, _id: `id-${++seq}` };
      docs.push(saved);
      return saved;
    },
    async markEmail(id, status, error) {
      const doc = docs.find(d => d._id === id);
      doc.email = { ...doc.email, status, error };
    },
    async listForUser(userId, limit) {
      return docs.filter(d => d.recipientUserId === userId).slice().reverse().slice(0, limit)
        .map(d => ({ id: d._id, type: d.type, title: d.title, message: d.message, isRead: d.isRead,
          createdAt: d.createdAt.toISOString(), data: d.data }));
    },
    async markRead(userId, id) {
      const doc = docs.find(d => d._id === id && d.recipientUserId === userId);
      if (!doc) {
        return null;
      }
      doc.isRead = true;
      return { id: doc._id, isRead: true, title: doc.title };
    }
  };
}

export const silentLogger = { info() {}, warn() {}, error() {} };
