/**
 * Cloche des notifications, ajoutée à l'en-tête de toutes les pages d'un utilisateur connecté.
 *
 * Deux services gardent un historique : notification-service (bienvenue, badges, avec alertes en direct par
 * WebSocket) et job-notification-service (offres et candidatures, relu toutes les 30 secondes).
 * La cloche réunit les deux. Si un service est arrêté, les notifications de l'autre restent affichées.
 */
(() => {
  const header = document.querySelector('header');
  const token = () => localStorage.getItem('skillquest_token');
  if (!header || !token()) return;

  const SOURCES = ['http://localhost:8080/api/notifications', 'http://localhost:8080/api/job-notifications'];
  const LIVE = 'ws://localhost:8080/ws/notifications';
  const REFRESH_MS = 30000;
  const histories = SOURCES.map(() => []);
  const failed = SOURCES.map(() => false);

  // ---- Appels : la page fournit déjà le renouvellement du jeton (session.js ou jobs-common.js) ----
  function authFetch(url, options = {}) {
    if (typeof Session !== 'undefined') return Session.authFetch(url, options);
    return JobsCommon.authFetch(url, options);
  }

  // ---- Affichage (textContent partout : un titre d'offre ne peut pas injecter de HTML) ----
  function el(tag, className, text) {
    const node = document.createElement(tag);
    node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }
  const root = el('div', 'relative shrink-0');
  const bell = el('button', 'relative w-9 h-9 rounded-lg text-slate-500 hover:text-slate-900 hover:bg-slate-100 flex items-center justify-center');
  bell.type = 'button';
  bell.id = 'notifBell';
  bell.setAttribute('aria-expanded', 'false');
  bell.setAttribute('aria-controls', 'notifPanel');
  bell.innerHTML = '<svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>';
  const badge = el('span', 'hidden absolute -top-1 -right-1 min-w-[18px] h-[18px] px-1 rounded-full bg-red-600 text-white text-[10px] font-bold flex items-center justify-center');
  badge.id = 'notifCount';
  bell.append(badge);

  const panel = el('div', 'hidden fixed right-3 top-16 z-50 w-[calc(100vw-1.5rem)] max-w-sm bg-white border border-slate-200 rounded-xl shadow-xl overflow-hidden');
  panel.id = 'notifPanel';
  const top = el('div', 'flex items-center justify-between gap-3 px-4 py-3 border-b border-slate-100');
  const readAll = el('button', 'text-xs font-semibold text-indigo-600 hover:underline', 'Tout marquer comme lu');
  readAll.type = 'button';
  top.append(el('h2', 'text-sm font-bold text-slate-900', 'Notifications'), readAll);
  const list = el('div', 'max-h-[60vh] overflow-y-auto');
  const warning = el('p', 'hidden px-4 py-2 text-xs text-amber-800 bg-amber-50 border-t border-amber-200',
    'Une partie des notifications est indisponible pour le moment.');
  panel.append(top, list, warning);
  root.append(bell);
  const group = header.firstElementChild.lastElementChild; // zone de droite de l'en-tête : profil et déconnexion
  group.prepend(root);
  document.body.append(panel);

  // notification-service renvoie « read », job-notification-service « isRead »
  const isRead = n => Boolean(n.read ?? n.isRead);
  const all = () => histories.flatMap((items, source) => items.map(item => ({ item, source })))
    .sort((a, b) => new Date(b.item.createdAt) - new Date(a.item.createdAt));

  function row({ item, source }) {
    const node = el('button', 'block w-full text-left px-4 py-3 border-b border-slate-100 hover:bg-slate-50 ' + (isRead(item) ? '' : 'bg-indigo-50'));
    node.type = 'button';
    node.append(
      el('span', 'block text-sm text-slate-900 ' + (isRead(item) ? 'font-medium' : 'font-bold'), item.title),
      el('span', 'block text-xs text-slate-600 mt-0.5', item.message),
      el('span', 'block text-[11px] text-slate-500 mt-1', new Date(item.createdAt).toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short' }))
    );
    node.addEventListener('click', () => markRead([{ item, source }]));
    return node;
  }

  function render() {
    const items = all();
    const unread = items.filter(({ item }) => !isRead(item)).length;
    badge.textContent = unread > 9 ? '9+' : String(unread);
    badge.classList.toggle('hidden', unread === 0);
    bell.setAttribute('aria-label', unread ? `Notifications : ${unread} non lue(s)` : 'Notifications');
    readAll.classList.toggle('hidden', unread === 0);
    warning.classList.toggle('hidden', !failed.includes(true));
    list.replaceChildren(...(items.length ? items.map(row) : [el('p', 'px-4 py-6 text-sm text-center text-slate-500', 'Aucune notification pour le moment.')]));
  }

  async function load() {
    if (!token()) return;
    await Promise.all(SOURCES.map(async (base, source) => {
      try {
        const res = await authFetch(base);
        failed[source] = !res.ok;
        if (res.ok) histories[source] = await res.json();
      } catch (e) { failed[source] = true; }
    }));
    render();
  }

  async function markRead(entries) {
    await Promise.all(entries.filter(({ item }) => !isRead(item)).map(async ({ item, source }) => {
      try {
        const res = await authFetch(SOURCES[source] + '/' + encodeURIComponent(item.id) + '/read', { method: 'PUT' });
        if (res.ok) { item.read = true; item.isRead = true; }
      } catch (e) { failed[source] = true; }
    }));
    render();
  }

  function toggle(open) {
    panel.classList.toggle('hidden', !open);
    bell.setAttribute('aria-expanded', String(open));
  }
  bell.addEventListener('click', () => toggle(panel.classList.contains('hidden')));
  readAll.addEventListener('click', () => markRead(all()));
  document.addEventListener('click', e => { if (!panel.contains(e.target) && !root.contains(e.target) && e.target.isConnected) toggle(false); });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && !panel.classList.contains('hidden')) { toggle(false); bell.focus(); }
  });

  // ---- Alertes en direct ; après une coupure, nouvel essai de plus en plus espacé (30 s au maximum) ----
  let delay = 2000;
  function connect() {
    if (!token()) return;
    const socket = new WebSocket(LIVE + '?token=' + encodeURIComponent(token()));
    socket.addEventListener('open', () => { delay = 2000; });
    socket.addEventListener('message', e => {
      const alert = JSON.parse(e.data);
      histories[0] = [alert, ...histories[0].filter(n => n.id !== alert.id)];
      render();
    });
    socket.addEventListener('close', () => {
      setTimeout(connect, delay);
      delay = Math.min(delay * 2, REFRESH_MS);
    });
  }

  render();
  // Le premier chargement renouvelle le jeton s'il a expiré : la connexion en direct part ensuite avec le bon
  void load().then(connect);
  setInterval(() => { if (!document.hidden) void load(); }, REFRESH_MS);
})();
