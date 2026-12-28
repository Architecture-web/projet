/**
 * Barre des modules du backend SkillQuest, partagée par les tableaux de bord (recruteur et étudiant).
 *
 * - « Mon espace » affiche le contenu habituel de la page ;
 * - « Job Board » affiche le module Job Board & Recruitment (sections marquées data-view="jobs") ;
 * - les autres modules affichent leur fiche (responsable, port, base de données, statut en ligne).
 *
 * Les éléments directs de <main> sans attribut data-view sont considérés comme le contenu habituel.
 */
(function () {
  'use strict';

  var MODULES = [
    { id: 'auth', name: 'Auth & Identity', short: 'Auth', owner: 'Sabri Boualegui', port: 8081, db: 'PostgreSQL',
      desc: 'Authentification centralisée, hachage BCrypt, émission des JWT et rôles (RBAC).',
      links: [['Page web de la plateforme', 'http://localhost:8080/index.html']] },
    { id: 'course', name: 'Course Content', short: 'Cours', owner: 'Yassine', port: 8082, db: 'MongoDB',
      desc: 'Catalogue de formation, chapitres, suivi d’avancement, avec recherche et avis.', links: [['Catalogue des cours', 'http://localhost:8080/courses.html'], ['Studio', 'http://localhost:8080/course-studio.html']] },
    { id: 'sandbox', name: 'Code Execution & Sandbox', short: 'Sandbox', owner: 'Yassine', port: 8083, db: 'PostgreSQL',
      desc: 'Exécution du code des étudiants dans des conteneurs Docker isolés, tests automatiques et indices.', links: [['Exercices', 'http://localhost:8080/sandbox.html']] },
    { id: 'events', name: 'Événements et webinaires', short: 'Événements', owner: 'Rayen', port: null, db: null,
      desc: 'Nouveau module d’événements et de webinaires.', links: [] },
    { id: 'gamif', name: 'Gamification & Certification', short: 'Gamification', owner: 'Aziz Toumi', port: 8084, db: 'PostgreSQL',
      desc: 'Classement, XP, badges et certificats PDF.', links: [['Swagger du module', 'http://localhost:8084/swagger-ui.html']] },
    { id: 'jobs', name: 'Job Board & Recruitment', short: 'Job Board', owner: 'Aziz Bettaieb', port: 8085, db: 'MongoDB', mine: true,
      desc: 'Publication d’offres, matching par compétences validées et candidatures.', links: [] },
    { id: 'community', name: 'Community & Study Groups', short: 'Community', owner: 'Anas', port: 8086, db: 'MongoDB',
      desc: 'Forum Q&A, groupes d’étude, ressources partagées et modération.',
      links: [['Ouvrir Communauté', 'http://localhost:8080/community.html'], ['Backoffice Admin', 'http://localhost:8080/admin-community.html'], ['Swagger Community', 'http://localhost:8086/swagger-ui.html']] },
    { id: 'mentorship', name: 'Mentorship & Coaching', short: 'Mentorat', owner: 'Anas', port: 8089, db: 'PostgreSQL',
      desc: 'Profils mentors certifiés, créneaux ACID anti-double-booking et sessions notées.',
      links: [['Ouvrir Mentorat', 'http://localhost:8080/mentorship.html'], ['Swagger Mentorship', 'http://localhost:8089/swagger-ui.html']] },
    { id: 'surveys', name: 'Sondages et satisfaction', short: 'Sondages', owner: 'Maimoune', port: null, db: null,
      desc: 'Nouveau module de sondages et de mesure de satisfaction.', links: [] },
    { id: 'notif', name: 'Notifications', short: 'Notifications', owner: 'Équipe (commun)', port: 8087, db: 'MongoDB + Redis',
      desc: 'Module commun de l’équipe, technologie différente de Spring Boot.', links: [] }
  ];

  var header = document.querySelector('header');
  var main = document.querySelector('main');
  if (!header || !main) return;

  // Le recruteur ne fait qu'ajouter des offres : ni barre des modules ni autres rubriques, seulement ses offres.
  var roles = [];
  try { roles = JSON.parse(localStorage.getItem('skillquest_user')).roles || []; } catch (e) { roles = []; }
  if (roles.indexOf('ROLE_RECRUITER') !== -1 && roles.indexOf('ROLE_ADMIN') === -1) {
    Array.prototype.forEach.call(main.children, function (el) {
      el.classList.toggle('hidden', !(el.dataset && el.dataset.view === 'jobs'));
    });
    var menu = header.querySelector('nav');
    if (menu) menu.remove();
    return;
  }

  var current = 'home';
  var status = {};

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  // ---- Barre ----
  var bar = document.createElement('div');
  bar.id = 'modulesBar';
  bar.className = 'sticky top-16 z-30 bg-slate-900 border-b border-slate-800';
  bar.innerHTML = '<div id="modulesTabs" role="tablist" aria-label="Modules du backend" ' +
    'class="max-w-7xl mx-auto px-4 sm:px-6 flex items-center gap-1 overflow-x-auto"></div>';
  header.insertAdjacentElement('afterend', bar);

  // ---- Fiche d'un module (hors Job Board) ----
  var panel = document.createElement('div');
  panel.id = 'moduleInfoPanel';
  panel.className = 'hidden';
  main.appendChild(panel);

  function statusInfo(id) {
    var s = status[id];
    if (s === 'up') return { label: 'En ligne', dot: 'bg-emerald-500', pill: 'bg-emerald-50 text-emerald-700 border-emerald-200' };
    if (s === 'down') return { label: 'Hors ligne', dot: 'bg-red-500', pill: 'bg-red-50 text-red-700 border-red-200' };
    return { label: 'Non vérifié', dot: 'bg-slate-500', pill: 'bg-slate-100 text-slate-600 border-slate-200' };
  }

  function renderTabs() {
    var html = '<button type="button" role="tab" data-mod="home" aria-selected="' + (current === 'home') + '" class="' + tabClass(current === 'home') + '">Mon espace</button>';
    MODULES.forEach(function (m) {
      var st = statusInfo(m.id);
      html += '<button type="button" role="tab" data-mod="' + m.id + '" aria-selected="' + (current === m.id) + '" class="' + tabClass(current === m.id) + '" title="' + esc(m.name + ' — ' + st.label) + '">' +
        '<span class="w-2 h-2 rounded-full ' + st.dot + '"></span>' + esc(m.short) +
        (m.mine ? ' <span class="px-1.5 py-0.5 rounded-full bg-indigo-400 text-slate-900 text-[10px] font-bold">Mon module</span>' : '') +
        '</button>';
    });
    document.getElementById('modulesTabs').innerHTML = html;
  }

  function tabClass(selected) {
    return 'flex items-center gap-2 px-3.5 py-3 text-xs font-semibold whitespace-nowrap border-b-2 transition-colors ' +
      (selected ? 'text-white border-indigo-400 bg-white/10' : 'text-slate-400 border-transparent hover:text-white hover:bg-white/5');
  }

  // Liens du menu du haut dont la section n'existe pas encore dans la page : on explique pourquoi.
  var MISSING = {
    tests: ['Épreuves Techniques', 'Cette section n’a pas encore été développée. Les exercices de code se trouvent dans le module « Sandbox ».'],
    sandbox: ['Sandbox de Test', 'Cette section n’a pas encore été développée. Les exercices de code se trouvent dans le module « Sandbox ».'],
    analytics: ['Statistiques', 'Cette page n’existe pas encore. Les statistiques de vos offres (offres ouvertes, candidatures, compatibilité moyenne) se trouvent dans l’onglet « Job Board ».']
  };
  var missingKey = null;

  function renderMissing() {
    var info = MISSING[missingKey] || ['Section indisponible', 'Cette section n’existe pas encore dans cette page.'];
    panel.innerHTML =
      '<div class="space-y-4"><div><h2 class="text-lg font-bold text-slate-900">' + esc(info[0]) + '</h2></div>' +
      '<div class="card-clean p-5 space-y-3"><p class="text-xs bg-amber-50 text-amber-800 border border-amber-200 rounded-lg px-3 py-2">' + esc(info[1]) + '</p>' +
      '<button type="button" id="missingJobs" class="px-3.5 py-1.5 bg-indigo-600 hover:bg-indigo-500 text-white rounded-lg text-xs font-semibold transition-colors">Ouvrir le Job Board</button> ' +
      '<button type="button" id="missingHome" class="px-3.5 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-semibold transition-colors">Retour à Mon espace</button></div></div>';
    document.getElementById('missingJobs').onclick = function () { select('jobs'); };
    document.getElementById('missingHome').onclick = function () { select('home'); };
  }

  function renderPanel() {
    if (current === 'missing') return renderMissing();
    var m = MODULES.filter(function (x) { return x.id === current; })[0];
    if (!m) return;
    var st = statusInfo(m.id);
    var links = m.links.map(function (l) {
      return '<a href="' + esc(l[1]) + '" target="_blank" rel="noopener" class="text-xs font-semibold text-indigo-600 hover:underline">' + esc(l[0]) + ' ↗</a>';
    }).join(' &nbsp;&middot;&nbsp; ');
    var note = '';
    if (m.id !== 'jobs' && status[m.id] === 'down') note = 'Ce module ne répond pas sur cette machine pour le moment (non démarré, ou pas encore développé).';
    if (status[m.id] === undefined && !m.port) note = 'Le port de ce module n’est pas encore défini dans la documentation du projet.';
    panel.innerHTML =
      '<div class="space-y-4">' +
        '<div><h2 class="text-lg font-bold text-slate-900">' + esc(m.name) + '</h2>' +
        '<p class="text-xs text-slate-500 mt-0.5">' + esc(m.desc) + '</p></div>' +
        '<div class="card-clean p-5 space-y-4">' +
          '<span class="inline-flex items-center gap-2 px-2.5 py-0.5 rounded-full border text-[11px] font-semibold ' + st.pill + '"><span class="w-2 h-2 rounded-full ' + st.dot + '"></span>' + st.label + '</span>' +
          '<div class="grid grid-cols-1 sm:grid-cols-3 gap-3">' +
            infoBox('Responsable', m.owner) + infoBox('Port', m.port ? m.port : 'à définir') + infoBox('Base de données', m.db || 'à définir') +
          '</div>' +
          (links ? '<div>' + links + '</div>' : '') +
          (note ? '<p class="text-xs bg-amber-50 text-amber-800 border border-amber-200 rounded-lg px-3 py-2">' + esc(note) + '</p>' : '') +
          '<button type="button" id="modRecheck" class="px-3.5 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-semibold transition-colors">Revérifier le statut</button>' +
        '</div>' +
      '</div>';
    var btn = document.getElementById('modRecheck');
    if (btn) btn.onclick = function () { refreshStatuses(); };
  }

  function infoBox(label, value) {
    return '<div class="bg-slate-50 border border-slate-100 rounded-lg px-3 py-2"><div class="text-[10px] uppercase tracking-wide text-slate-400 font-semibold">' +
      esc(label) + '</div><div class="text-sm font-bold text-slate-900 mt-0.5">' + esc(value) + '</div></div>';
  }

  // ---- Affichage ----
  function viewOf(el) { return el.dataset && el.dataset.view ? el.dataset.view : 'home'; }

  function apply() {
    Array.prototype.forEach.call(main.children, function (el) {
      if (el === panel) return;
      var show = (current === 'home' && viewOf(el) === 'home') || (current === 'jobs' && viewOf(el) === 'jobs');
      el.classList.toggle('hidden', !show);
    });
    var isModule = current !== 'home' && current !== 'jobs';
    panel.classList.toggle('hidden', !isModule);
    if (isModule) renderPanel();
    renderTabs();
    updateHeaderMenu();
  }

  // Vue à laquelle appartient un lien du menu du haut : « Statistiques » (sans section propre) fait partie du Job Board.
  function linkView(a) {
    var id = a.getAttribute('href').slice(1);
    var target = document.getElementById(id);
    if (!target) return id === 'analytics' ? 'jobs' : 'home';
    var top = target;
    while (top.parentElement && top.parentElement !== main) top = top.parentElement;
    return viewOf(top);
  }

  // Le menu du haut ne montre que les liens de la vue courante : « Offres Publiées » et « Statistiques » dans le
  // Job Board, les liens habituels dans « Mon espace », et rien dans la fiche des autres modules.
  function updateHeaderMenu() {
    Array.prototype.forEach.call(header.querySelectorAll('nav a[href^="#"]'), function (a) {
      if (a.getAttribute('href').length < 2) return;
      a.hidden = linkView(a) !== current;
    });
  }

  function select(id, keepScroll) {
    // « Mon espace » est le vrai tableau de bord : l'ancien contenu de cette page n'affichait que des données fictives
    if (id === 'home') { window.location.href = roles.indexOf('ROLE_ADMIN') !== -1 ? 'dashboard-admin.html' : 'dashboard-student.html'; return; }
    current = id;
    apply();
    if (!keepScroll) window.scrollTo({ top: 0, behavior: 'auto' });
  }

  document.getElementById('modulesTabs').addEventListener('click', function (e) {
    var b = e.target.closest('[data-mod]');
    if (b) select(b.dataset.mod);
  });

  // Les liens du menu du haut (ex. « Offres Publiées ») ouvrent la bonne vue puis descendent sur la section.
  header.addEventListener('click', function (e) {
    var a = e.target.closest('a[href^="#"]');
    if (!a || a.getAttribute('href').length < 2) return;
    var target = document.getElementById(a.getAttribute('href').slice(1));
    if (!target) {
      e.preventDefault();
      missingKey = a.getAttribute('href').slice(1);
      // « Statistiques » ouvre les statistiques du Job Board (GET /api/jobs/stats) quand la page les affiche
      var statsGrid = missingKey === 'analytics' ? document.getElementById('jbStatsGrid') : null;
      if (statsGrid) {
        select('jobs', true);
        if (window.jobBoardShowTab) window.jobBoardShowTab('stats');
        window.scrollTo({ top: 0, behavior: 'smooth' });
        return;
      }
      select('missing');
      return;
    }
    var top = target;
    while (top.parentElement && top.parentElement !== main) top = top.parentElement;
    e.preventDefault();
    select(viewOf(top) === 'jobs' ? 'jobs' : 'home', true);
    // « Offres Publiées » ramène sur l'onglet des offres (et non sur les statistiques)
    if (target.id === 'offres' && window.jobBoardShowTab) window.jobBoardShowTab('offers');
    target.scrollIntoView({ behavior: 'smooth', block: 'start' });
  });

  // ---- Statuts en ligne / hors ligne ----
  // La gateway donne les services inscrits dans Eureka
  var SERVICES = { auth: 'auth-service', course: 'course-service', sandbox: 'code-execution-service', gamif: 'gamification-service', jobs: 'job-board-service',
    community: 'community-service', mentorship: 'mentorship-service', notif: 'notification-service' };

  function refreshStatuses() {
    return fetch('http://localhost:8080/api/services', { cache: 'no-store' })
      .then(function (r) { return r.ok ? r.json() : []; }, function () { return []; })
      .then(function (running) {
        Object.keys(SERVICES).forEach(function (id) { status[id] = running.indexOf(SERVICES[id]) === -1 ? 'down' : 'up'; });
        apply();
      });
  }

  // ---- Démarrage : ces pages servent uniquement le Job Board ----
  select('jobs', true);
  refreshStatuses();
})();
