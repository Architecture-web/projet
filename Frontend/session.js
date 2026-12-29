/**
 * Session partagée par toutes les pages : capture du retour OAuth, renouvellement du jeton, déconnexion.
 * Le jeton d'accès dure 15 minutes et le refresh token est à usage unique : le présenter deux fois ferme
 * toutes les sessions (détection de vol). Un seul renouvellement à la fois, même entre onglets.
 */
const Session = (() => {
  const AUTH = localStorage.getItem('skillquest_auth_api') || 'http://localhost:8080';
  const KEYS = ['skillquest_token', 'skillquest_refresh', 'skillquest_user'];
  const token = () => localStorage.getItem('skillquest_token');
  const clear = () => KEYS.forEach(k => localStorage.removeItem(k));

  // Retour de Google / GitHub : auth-service redirige vers le tableau de bord avec la session dans l'URL
  const params = new URLSearchParams(window.location.search);
  if (!window.opener && params.get('oauth_success') === 'true' && params.get('token') && params.get('user')) {
    localStorage.setItem('skillquest_token', params.get('token'));
    if (params.get('refresh')) localStorage.setItem('skillquest_refresh', params.get('refresh'));
    localStorage.setItem('skillquest_user', params.get('user'));
    window.history.replaceState({}, document.title, window.location.pathname);
  }

  /** Vrai si le jeton d'accès est présent et non expiré. */
  function isValid() {
    try {
      const payload = JSON.parse(atob(token().split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
      return !!localStorage.getItem('skillquest_user') && !(payload.exp && payload.exp * 1000 < Date.now());
    } catch (e) { return false; }
  }

  let refreshing = null;
  /** Renouvelle la session ; usedToken est le jeton refusé. Renvoie true si un nouveau jeton est disponible. */
  function refresh(usedToken) {
    const run = async () => {
      if (token() && token() !== usedToken) return true; // déjà renouvelé par un autre appel ou onglet
      const refreshToken = localStorage.getItem('skillquest_refresh');
      if (!refreshToken) return false;
      try {
        const res = await fetch(AUTH + '/api/auth/refresh', {
          method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refreshToken })
        });
        if (!res.ok) return false;
        const data = await res.json();
        localStorage.setItem('skillquest_token', data.accessToken);
        if (data.refreshToken) localStorage.setItem('skillquest_refresh', data.refreshToken);
        return true;
      } catch (e) { return false; }
    };
    if (!refreshing) {
      refreshing = Promise.resolve(navigator.locks ? navigator.locks.request('skillquest-refresh', run) : run())
        .finally(() => { refreshing = null; });
    }
    return refreshing;
  }

  /** fetch avec le jeton courant, rejoué une fois après renouvellement si le service répond 401. */
  async function authFetch(url, options = {}) {
    const used = token();
    const send = t => fetch(url, { ...options, headers: { ...(options.headers || {}), 'Authorization': 'Bearer ' + t } });
    const res = await send(used);
    return res.status === 401 && await refresh(used) ? send(token()) : res;
  }

  /** Révoque les jetons côté serveur puis vide la session locale. */
  async function logout() {
    const accessToken = token();
    const refreshToken = localStorage.getItem('skillquest_refresh');
    clear();
    if (!accessToken && !refreshToken) return;
    try {
      await fetch(AUTH + '/api/auth/logout', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', ...(accessToken ? { 'Authorization': 'Bearer ' + accessToken } : {}) },
        body: JSON.stringify({ refreshToken: refreshToken || '' })
      });
    } catch (e) { console.warn('Déconnexion côté serveur impossible', e); }
  }

  return { token, isValid, refresh, authFetch, logout, clear };
})();

/** Flèche « page précédente » en haut à gauche, sur toutes les pages sauf l'accueil. */
(function addBackArrow() {
  const page = window.location.pathname.split('/').pop();
  if (page === '' || page === 'index.html') return;
  const add = () => {
    if (document.getElementById('sqBackArrow')) return;
    const btn = document.createElement('button');
    btn.id = 'sqBackArrow';
    btn.type = 'button';
    btn.title = 'Page précédente';
    btn.setAttribute('aria-label', 'Page précédente');
    btn.textContent = '←';
    btn.style.cssText = 'position:fixed;top:12px;left:12px;z-index:60;width:38px;height:38px;border-radius:10px;border:1px solid #e2e8f0;background:#fff;color:#0f172a;font-size:20px;line-height:1;cursor:pointer;box-shadow:0 1px 2px rgba(0,0,0,.06)';
    btn.onclick = () => { if (window.history.length > 1) window.history.back(); else window.location.href = 'index.html'; };
    document.body.appendChild(btn);
  };
  if (document.body) add(); else document.addEventListener('DOMContentLoaded', add);
})();
