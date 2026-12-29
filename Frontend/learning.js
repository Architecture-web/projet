/* ==========================================================================
   SkillQuest : socle commun des pages Cours et Sandbox
   (courses, course, course-studio, sandbox, exercise-tests, submissions)
   Appels aux services (la session est gérée par session.js), en-tête et petits composants d'affichage.
   ========================================================================== */

// URL des services (modifiables en dev : localStorage.setItem('skillquest_course_api', 'http://localhost:8092'))
const AUTH_API = localStorage.getItem('skillquest_auth_api') || 'http://localhost:8080';
const COURSE_API = localStorage.getItem('skillquest_course_api') || 'http://localhost:8080';
const SANDBOX_API = localStorage.getItem('skillquest_sandbox_api') || 'http://localhost:8080';
const GAMIFICATION_API = localStorage.getItem('skillquest_gamification_api') || 'http://localhost:8080';

// ---------------------------------------------------------------- outils
const $ = id => document.getElementById(id);
const params = new URLSearchParams(location.search);
const enc = encodeURIComponent;
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmtDay = iso => iso ? new Date(iso).toLocaleDateString('fr-FR', { timeZone: 'Africa/Tunis' }) : '—';
const fmtDate = iso => iso ? new Date(iso).toLocaleString('fr-FR', { timeZone: 'Africa/Tunis', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }) : '—';
const badge = (kind, text) => '<span class="sq-badge sq-badge-' + kind + '">' + esc(text) + '</span>';
const empty = text => '<div class="sq-empty">' + text + '</div>';

const DIFFICULTIES = { BEGINNER: 'Débutant', INTERMEDIATE: 'Intermédiaire', ADVANCED: 'Avancé' };
const LESSON_TYPES = { TEXT: 'Texte', VIDEO: 'Vidéo', EXERCISE: 'Exercice' };
const LANGUAGES = { PYTHON: 'Python 3.12', JAVA: 'Java 17', JAVASCRIPT: 'JavaScript (Node 20)' };
const STATUSES = {
  PENDING: ['info', 'En attente'], RUNNING: ['info', 'En cours'], PASSED: ['ok', 'Réussie'],
  FAILED: ['danger', 'Échouée'], ERROR: ['warn', 'Erreur sandbox']
};
const isFinal = s => ['PASSED', 'FAILED', 'ERROR'].includes(s.status);

// ---------------------------------------------------------------- session
let me = null;
try { me = JSON.parse(localStorage.getItem('skillquest_user')); } catch (e) { /* session invalide */ }

/** Contenu du JWT : les rôles font foi ici, les droits sont de toute façon revérifiés par les services. */
function claims() {
  try {
    const part = localStorage.getItem('skillquest_token').split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(part), c => c.charCodeAt(0))));
  } catch (e) { return {}; }
}
const userId = claims().sub || (me && (me.userId || me.id));
const roles = claims().roles || (me && me.roles) || [];
const isAdmin = roles.includes('ROLE_ADMIN');
const isStaff = isAdmin || roles.includes('ROLE_INSTRUCTOR');
if (!localStorage.getItem('skillquest_token') || !userId) {
  alert('Connectez-vous pour accéder aux cours.');
  window.location.replace('index.html');
}

async function logout() {
  await Session.logout();
  window.location.href = 'index.html';
}

/** Appel JSON authentifié. L'erreur levée porte le message du service (champ detail) et son statut HTTP. */
async function api(base, path, method = 'GET', body) {
  const headers = body === undefined ? {} : { 'Content-Type': 'application/json' };
  let res;
  try { res = await Session.authFetch(base + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) }); }
  catch (e) { throw Object.assign(new Error('Service indisponible (' + base + ').'), { status: 0 }); }
  if (res.status === 401) throw Object.assign(new Error('Session expirée : reconnectez-vous.'), { status: 401 });
  if (!res.ok) {
    let detail = '';
    try { const b = await res.json(); detail = b.detail || b.message || ''; } catch (e) { /* pas de corps */ }
    throw Object.assign(new Error(detail || 'Erreur ' + res.status), { status: res.status });
  }
  return res.status === 204 ? null : res.json();
}
const courseApi = (path, method, body) => api(COURSE_API, '/api/courses' + path, method, body);
const sandboxApi = (path, method, body) => api(SANDBOX_API, '/api' + path, method, body);

const names = new Map();
/** Nom complet d'un utilisateur (auth-service) ; à défaut, le début de son identifiant. */
function userName(id) {
  if (!names.has(id)) {
    names.set(id, api(AUTH_API, '/api/auth/users/' + enc(id) + '/summary')
      .then(u => u.fullName || id.slice(0, 8)).catch(() => String(id).slice(0, 8)));
  }
  return names.get(id);
}
/** Remplit les éléments [data-user] avec le nom de l'utilisateur. */
function fillNames(root = document) {
  root.querySelectorAll('[data-user]').forEach(async el => { el.textContent = await userName(el.dataset.user); });
}

// ---------------------------------------------------------------- messages
function showError(err) {
  $('successBox').classList.add('hidden');
  $('errorBox').innerHTML = esc(err.message) + (err.status === 401 ? ' <a class="underline font-semibold" href="index.html">Se connecter</a>' : '');
  $('errorBox').classList.remove('hidden');
  $('errorBox').scrollIntoView({ block: 'center' });
}
function showSuccess(text) {
  $('errorBox').classList.add('hidden');
  $('successBox').textContent = text;
  $('successBox').classList.remove('hidden');
}
function clearMessages() { ['errorBox', 'successBox'].forEach(id => $(id).classList.add('hidden')); }

/** Exécute une action utilisateur ; bouton bloqué pendant l'appel, erreur affichée dans la page. */
async function attempt(button, action) {
  clearMessages();
  if (button) button.disabled = true;
  try { await action(); }
  catch (err) { showError(err); }
  finally { if (button) button.disabled = false; }
}

/** Boutons déclarés dans le HTML par data-action="nom" : actions[nom](élément). */
function bindActions(actions) {
  document.addEventListener('click', e => {
    const el = e.target.closest('[data-action]');
    if (el && !el.disabled && actions[el.dataset.action]) actions[el.dataset.action](el);
  });
}

// ---------------------------------------------------------------- en-tête commun
function renderHeader() {
  const page = location.pathname.split('/').pop();
  // Seul l'élément de la page en cours apparaît dans la barre ; les autres sections sont accessibles par la flèche de retour
  const link = (href, label, pages = [href]) => !pages.includes(page) ? '' : '<a href="' + href + '" class="px-3 py-1.5 rounded-lg text-sm font-semibold whitespace-nowrap bg-indigo-50 text-indigo-700">' + label + '</a>';
  const home = isAdmin ? 'dashboard-admin.html' : roles.includes('ROLE_RECRUITER') ? 'dashboard-recruiter.html' : roles.includes('ROLE_INSTRUCTOR') ? 'dashboard-instructor.html' : 'dashboard-student.html';
  const header = document.createElement('header');
  header.className = 'sticky top-0 z-40 bg-white/95 backdrop-blur border-b border-slate-200';
  header.innerHTML =
    '<div class="max-w-6xl mx-auto px-5 min-h-16 py-2 flex items-center justify-between flex-wrap gap-x-4 gap-y-1">' +
    '<a href="index.html" class="flex items-center gap-3"><span class="w-9 h-9 rounded-xl bg-slate-900 text-white flex items-center justify-center font-extrabold text-sm">SQ</span>' +
    '<span class="font-extrabold text-slate-900 tracking-tight">SkillQuest</span></a>' +
    '<nav class="flex items-center gap-1 flex-wrap">' + link('courses.html', 'Cours', ['courses.html', 'course.html']) + link('sandbox.html', 'Exercices', ['sandbox.html', 'exercise-tests.html']) +
    link('submissions.html', 'Mes soumissions') + link('quiz.html', 'Quiz') + (isStaff ? link('course-studio.html', 'Studio') : '') + link(home, 'Mon espace') + '</nav>' +
    '<div class="flex items-center gap-3"><span class="hidden md:inline text-sm font-semibold text-slate-700">' + esc((me && me.fullName) || '') + '</span>' +
    '<button type="button" onclick="logout()" class="btn">Déconnexion</button></div></div>';
  document.body.prepend(header);
}

function pager(r) {
  if (r.totalPages <= 1) return '';
  return '<div class="flex items-center justify-center gap-3 mt-6">' +
    '<button type="button" class="btn" data-action="page" data-page="' + (r.page - 1) + '"' + (r.page === 0 ? ' disabled' : '') + '>Précédent</button>' +
    '<span class="text-xs text-slate-500">Page ' + (r.page + 1) + ' / ' + r.totalPages + '</span>' +
    '<button type="button" class="btn" data-action="page" data-page="' + (r.page + 1) + '"' + (r.page + 1 >= r.totalPages ? ' disabled' : '') + '>Suivant</button></div>';
}
const progressBar = percent => '<div class="h-2 rounded-full bg-slate-100 overflow-hidden"><div class="h-full ' +
  (percent >= 100 ? 'bg-emerald-500' : 'bg-indigo-500') + '" style="width:' + Math.min(100, Number(percent) || 0) + '%"></div></div>';

// ---------------------------------------------------------------- contenu des leçons
/** Markdown minimal (titres, listes, **gras**, `code`, blocs ```). Le HTML de l'auteur est échappé. */
function markdown(source) {
  const inline = s => s.replace(/`([^`]+)`/g, '<code>$1</code>').replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
  const html = [];
  let paragraph = [], inList = false, inCode = false;
  const flush = () => {
    if (paragraph.length) html.push('<p>' + inline(paragraph.join(' ')) + '</p>');
    paragraph = [];
  };
  const closeList = () => { if (inList) html.push('</ul>'); inList = false; };
  for (const line of esc(source).replace(/\r\n/g, '\n').split('\n')) {
    if (line.trim().startsWith('```')) {
      flush(); closeList();
      html.push(inCode ? '</code></pre>' : '<pre><code>');
      inCode = !inCode;
      continue;
    }
    if (inCode) { html.push(line + '\n'); continue; }
    const heading = /^(#{1,3})\s+(.*)$/.exec(line);
    if (heading) {
      flush(); closeList();
      const level = heading[1].length + 2;
      html.push('<h' + level + '>' + inline(heading[2]) + '</h' + level + '>');
    } else if (/^\s*[-*]\s+/.test(line)) {
      flush();
      if (!inList) html.push('<ul>');
      inList = true;
      html.push('<li>' + inline(line.replace(/^\s*[-*]\s+/, '')) + '</li>');
    } else if (line.trim() === '') { flush(); closeList(); }
    else { closeList(); paragraph.push(line.trim()); }
  }
  flush(); closeList();
  if (inCode) html.push('</code></pre>');
  return html.join('');
}
/** N'accepte que http(s) : une URL « javascript: » saisie par un auteur ne doit pas devenir un lien. */
const safeUrl = url => /^https?:\/\//i.test(url || '') ? url : null;

// ---------------------------------------------------------------- résultats de la sandbox
const io = (label, value, extra = '') => '<div class="min-w-0"><div class="text-[11px] text-slate-500 mb-1">' + label + '</div>' +
  '<pre class="output ' + extra + '">' + esc(value) + '</pre></div>';
function resultsList(results) {
  return '<div class="space-y-2 mt-4">' + (results || []).map((r, i) => {
    const reason = !r.passed && r.errorLog ? (r.errorLog.split('\n').find(l => l.trim()) || '').slice(0, 70) : '';
    return '<details class="rounded-xl border ' + (r.passed ? 'border-emerald-200 bg-emerald-50/40' : 'border-red-200 bg-red-50/40') + ' px-4 py-2.5"' + (!r.passed && !r.hidden ? ' open' : '') + '>' +
      '<summary class="flex items-center gap-3 cursor-pointer text-sm">' + badge(r.passed ? 'ok' : 'danger', r.passed ? 'Réussi' : 'Échoué') +
      '<strong>Test ' + (i + 1) + '</strong>' + (r.hidden ? badge('neutral', 'caché') : '') +
      '<span class="ml-auto text-xs text-red-700 truncate">' + esc(reason) + '</span><span class="text-xs font-mono text-slate-500">' + r.durationMs + ' ms</span></summary>' +
      (r.hidden ? '<p class="text-xs text-slate-500 mt-2">Le contenu des tests cachés n\'est pas montré : seul le résultat compte.</p>'
        : '<div class="grid md:grid-cols-3 gap-3 mt-3">' + io('Entrée', r.inputData || '(vide)') + io('Sortie attendue', r.expectedOutput) + io('Votre sortie', r.actualOutput || '(rien)') + '</div>' +
          (r.errorLog && r.errorLog !== 'Sortie incorrecte' ? '<div class="mt-3">' + io('Erreur', r.errorLog, 'text-red-700') + '</div>' : '')) + '</details>';
  }).join('') + '</div>';
}
function metrics(s) {
  const cell = (label, value) => '<div><div class="kpi-label">' + label + '</div><div class="font-bold text-slate-900 mt-1">' + esc(value) + '</div></div>';
  return '<div class="grid grid-cols-2 md:grid-cols-4 gap-4 mt-4">' +
    cell('Tests réussis', (s.passedTests ?? '—') + ' / ' + (s.totalTests ?? '—')) + cell('Score', (s.score ?? '—') + ' / ' + (s.maxScore ?? '—')) +
    cell('Temps', (s.executionTimeMs ?? '—') + ' ms') + cell('Mémoire max', (s.memoryUsedMb ?? '—') + ' Mo') + '</div>';
}
/** Encadré « Indice » d'une soumission terminée ; le bouton appelle l'action askHint. */
function hintBox(s) {
  return '<div id="hintBox" class="mt-4 p-4 rounded-xl border border-dashed border-indigo-200 bg-indigo-50/50 flex items-center justify-between gap-3 flex-wrap">' +
    '<span class="text-xs text-slate-600">' + (s.status === 'PASSED' ? 'Demandez une piste d\'amélioration à l\'assistant.' : 'Bloqué ? L\'assistant explique l\'erreur sans donner la solution.') + '</span>' +
    '<button type="button" class="btn" data-action="askHint" data-id="' + esc(s.id) + '">Demander un indice</button></div>';
}
function askHint(button) {
  button.textContent = 'Réflexion…';
  return attempt(button, async () => {
    try {
      const h = await sandboxApi('/submissions/' + enc(button.dataset.id) + '/hint', 'POST');
      $('hintBox').innerHTML = '<div class="w-full">' + badge(h.source === 'AI' ? 'info' : 'neutral', h.source === 'AI' ? 'Indice IA · ' + h.model : 'Indice automatique') +
        '<p class="text-sm text-slate-700 whitespace-pre-wrap mt-2">' + esc(h.hint) + '</p></div>';
    } catch (err) { button.textContent = 'Demander un indice'; throw err; }
  });
}
