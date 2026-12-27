/*
 * Code commun aux pages Job Board (jobs-student.html et jobs-recruiter.html) : thème, session, messages
 * et appels au job-board-service. À charger dans <head>, juste après Tailwind.
 *
 *   JobsCommon.requireRole(roles => bool, page)   protège la page ; page = destination si le rôle ne convient pas
 *   JobsCommon.createClient({ toastId })          { toast(message, ok), jobApi(path, { method, body }) }
 */
if (window.tailwind) {
  tailwind.config = {
    theme: { extend: { fontFamily: { sans: ['"Inter"', 'sans-serif'], mono: ['"JetBrains Mono"', 'monospace'] } } }
  };
}

const JobsCommon = (() => {
  const JOB_API = 'http://localhost:8080';
  const AUTH_API = 'http://localhost:8080';
  const CONTRACTS = { CDI: 'CDI', CDD: 'CDD', INTERNSHIP: 'Stage', PFE: 'PFE', APPRENTICESHIP: 'Alternance', FREELANCE: 'Freelance' };
  const WORK_MODES = { ON_SITE: 'Sur place', HYBRID: 'Hybride', REMOTE: 'Télétravail' };
  const $ = id => document.getElementById(id);
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmtDate = iso => iso ? new Date(iso).toLocaleDateString('fr-FR') : '';

  // Capture des paramètres OAuth si redirection directe depuis le backend
  const urlParams = new URLSearchParams(window.location.search);
  if (urlParams.get('token') && urlParams.get('user')) {
    localStorage.setItem('skillquest_token', urlParams.get('token'));
    if (urlParams.get('refresh')) localStorage.setItem('skillquest_refresh', urlParams.get('refresh'));
    localStorage.setItem('skillquest_user', urlParams.get('user'));
    window.history.replaceState({}, document.title, window.location.pathname);
  }

  /** Vérifie la session et le rôle, maintenant et à chaque retour sur la page (retour navigateur / bfcache). */
  function requireRole(isAllowed, otherPage) {
    const check = () => {
      const currentUser = localStorage.getItem('skillquest_user');
      if (!localStorage.getItem('skillquest_token') || !currentUser) {
        window.location.replace('index.html');
        return false;
      }
      try {
        if (!isAllowed(JSON.parse(currentUser).roles || [])) {
          window.location.replace(otherPage);
          return false;
        }
      } catch (e) {
        console.error('Session illisible', e);
      }
      return true;
    };
    window.addEventListener('pageshow', check);
    return check();
  }

  /** Affiche le nom et la photo de l'utilisateur connecté. */
  function showUser({ nameIds, avatarId, fallback }) {
    try {
      const user = JSON.parse(localStorage.getItem('skillquest_user'));
      nameIds.forEach(id => { $(id).textContent = user.fullName || user.email || fallback; });
      if (user.avatarUrl) $(avatarId).src = user.avatarUrl;
    } catch (e) {
      console.error('Session illisible', e);
    }
  }

  async function logout() {
    const accessToken = localStorage.getItem('skillquest_token');
    const refreshToken = localStorage.getItem('skillquest_refresh');
    if (refreshToken || accessToken) {
      try {
        await fetch(AUTH_API + '/api/auth/logout', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            ...(accessToken ? { 'Authorization': `Bearer ${accessToken}` } : {})
          },
          body: JSON.stringify({ refreshToken: refreshToken || '' })
        });
      } catch (e) {
        console.warn('Logout API error:', e);
      }
    }
    ['skillquest_token', 'skillquest_refresh', 'skillquest_user'].forEach(key => localStorage.removeItem(key));
    window.location.replace('index.html');
  }

  // Renouvellement automatique de la session (le token d'accès dure 15 minutes).
  // Le refresh token est à usage unique côté auth-service : un seul renouvellement à la fois, même entre onglets.
  let refreshing = null;
  function refreshSession(usedToken) {
    const run = async () => {
      if (localStorage.getItem('skillquest_token') !== usedToken) return; // déjà renouvelé par un autre appel ou onglet
      const rt = localStorage.getItem('skillquest_refresh');
      if (!rt) throw new Error('pas de refresh token');
      const res = await fetch(AUTH_API + '/api/auth/refresh', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refreshToken: rt }) });
      if (!res.ok) throw new Error('renouvellement refusé');
      const d = await res.json();
      localStorage.setItem('skillquest_token', d.accessToken);
      if (d.refreshToken) localStorage.setItem('skillquest_refresh', d.refreshToken);
    };
    if (!refreshing) {
      refreshing = (navigator.locks ? navigator.locks.request('skillquest-refresh', run) : run()).finally(() => { refreshing = null; });
    }
    return refreshing;
  }

  /** fetch avec le jeton courant, rejoué une fois après renouvellement si le service répond 401. */
  async function authFetch(url, options = {}) {
    const used = localStorage.getItem('skillquest_token');
    const send = token => fetch(url, { ...options, headers: { ...options.headers, 'Authorization': 'Bearer ' + token } });
    const res = await send(used);
    if (res.status !== 401) return res;
    try { await refreshSession(used); } catch (e) { return res; }
    return send(localStorage.getItem('skillquest_token'));
  }

  function createClient({ toastId, forbiddenMessage }) {
    function toast(message, ok) {
      let box = $(toastId);
      if (!box) {
        box = document.createElement('div');
        box.id = toastId;
        box.className = 'fixed bottom-5 right-5 z-50 space-y-2';
        document.body.appendChild(box);
      }
      const el = document.createElement('div');
      el.className = 'px-4 py-2.5 rounded-lg text-xs font-semibold text-white shadow-lg max-w-sm ' + (ok ? 'bg-emerald-600' : 'bg-red-600');
      el.textContent = message;
      box.appendChild(el);
      setTimeout(() => el.remove(), 4500);
    }

    let expiredShown = false;
    function sessionExpired() {
      if (!expiredShown) {
        expiredShown = true;
        toast('Session expirée : vous allez être redirigé vers la connexion.', false);
        setTimeout(logout, 2500);
      }
      return new Error('Session expirée : reconnectez-vous.');
    }

    async function jobApi(path, options = {}, retried = false) {
      const used = localStorage.getItem('skillquest_token');
      const headers = { 'Authorization': 'Bearer ' + used };
      if (options.body !== undefined) headers['Content-Type'] = 'application/json';
      let res;
      try {
        res = await fetch(JOB_API + path, { method: options.method || 'GET', headers, body: options.body === undefined ? undefined : JSON.stringify(options.body) });
      } catch (e) {
        console.warn('Job Board injoignable :', e);
        throw new Error('Le module Job Board ne répond pas. Vérifiez qu\'il est démarré.');
      }
      const text = await res.text();
      let data = null;
      try { data = text ? JSON.parse(text) : null; } catch (e) { console.warn('Réponse non JSON :', e); }
      if (res.ok) return data;
      if (res.status === 401) {
        if (retried) throw sessionExpired();
        try { await refreshSession(used); } catch (e) { console.warn('Session :', e); throw sessionExpired(); }
        return jobApi(path, options, true);
      }
      if (data && data.message) throw new Error(data.message);
      throw new Error((res.status === 403 && forbiddenMessage) || 'Erreur ' + res.status);
    }

    return { toast, jobApi };
  }

  return { authFetch, AUTH_API, CONTRACTS, WORK_MODES, $, esc, fmtDate, requireRole, showUser, logout, createClient };
})();
