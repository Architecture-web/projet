// Adresses e-mail de test : domaines réservés par les RFC 2606 et 6761, qui n'existent pas sur Internet.
// Avec un vrai serveur SMTP, y envoyer des e-mails ne ferait que générer des erreurs de livraison.

const RESERVED_DOMAINS = ['example.com', 'example.org', 'example.net'];
const RESERVED_SUFFIXES = ['.example', '.test', '.invalid', '.localhost', '.local'];

export function isReservedTestAddress(email) {
  const at = String(email ?? '').lastIndexOf('@');
  if (at < 0) {
    return false;
  }
  const domain = email.slice(at + 1).trim().toLowerCase();
  return RESERVED_DOMAINS.some(d => domain === d || domain.endsWith(`.${d}`))
    || RESERVED_SUFFIXES.some(suffix => domain.endsWith(suffix));
}
