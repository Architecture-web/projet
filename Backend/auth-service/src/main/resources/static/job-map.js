/*
 * Carte des offres (Leaflet + tuiles OpenStreetMap, sans clé API).
 * Leaflet n'est chargé qu'au premier affichage d'une carte. Les coordonnées viennent du job-board-service
 * (champs latitude / longitude de chaque offre, calculés à partir du lieu).
 *
 *   JobMap.show(element, [{ lat, lon, title, subtitle }], { zoom })   affiche un ou plusieurs repères
 *   JobMap.link(lat, lon)                                              lien « Ouvrir dans OpenStreetMap »
 */
(function () {
  const LEAFLET_VERSION = '1.9.4';
  const BASE = 'https://unpkg.com/leaflet@' + LEAFLET_VERSION + '/dist/';
  let loading = null;

  function loadLeaflet() {
    if (window.L) return Promise.resolve();
    if (loading) return loading;
    loading = new Promise((resolve, reject) => {
      const css = document.createElement('link');
      css.rel = 'stylesheet';
      css.href = BASE + 'leaflet.css';
      css.integrity = 'sha256-p4NxAoJBhIIN+hmNHrzRCf9tD/miZyoHS5obTRR9BMY=';
      css.crossOrigin = 'anonymous';
      document.head.appendChild(css);
      const js = document.createElement('script');
      js.src = BASE + 'leaflet.js';
      js.integrity = 'sha256-20nQCchB9co0qIjJZRGuk2/Z9VM+kNiyxNV1lvTlZBo=';
      js.crossOrigin = 'anonymous';
      js.onload = () => resolve();
      js.onerror = () => { loading = null; reject(new Error('La carte ne peut pas être chargée (OpenStreetMap injoignable).')); };
      document.head.appendChild(js);
    });
    return loading;
  }

  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g,
    c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  function link(lat, lon) {
    return 'https://www.openstreetmap.org/?mlat=' + encodeURIComponent(lat) + '&mlon=' + encodeURIComponent(lon) +
      '#map=14/' + encodeURIComponent(lat) + '/' + encodeURIComponent(lon);
  }

  async function show(el, points, options) {
    await loadLeaflet();
    const valid = (points || []).filter(p => typeof p.lat === 'number' && typeof p.lon === 'number');
    let state = el._jobMap;
    if (!state) {
      const map = L.map(el, { scrollWheelZoom: false });
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 18,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'
      }).addTo(map);
      state = el._jobMap = { map, layer: L.layerGroup().addTo(map), points: [] };
      // Le conteneur peut être caché (onglet d'un autre module) ou redimensionné : on recadre alors la carte
      if (window.ResizeObserver) {
        new ResizeObserver(() => {
          if (el.offsetWidth > 0) { map.invalidateSize(); fit(state, options); }
        }).observe(el);
      }
    }
    // L'élément vient d'être rendu visible : Leaflet doit recalculer sa taille
    state.map.invalidateSize();
    state.layer.clearLayers();
    if (!valid.length) { state.map.setView([34, 9], 5); return state.map; }
    valid.forEach(p => {
      const html = '<strong>' + esc(p.title) + '</strong>' + (p.subtitle ? '<br>' + esc(p.subtitle) : '') +
        '<br><a href="' + link(p.lat, p.lon) + '" target="_blank" rel="noopener">Ouvrir dans OpenStreetMap</a>';
      L.marker([p.lat, p.lon]).bindPopup(html).addTo(state.layer);
    });
    state.points = valid;
    fit(state, options);
    return state.map;
  }

  // Cadre la carte sur les repères affichés (un seul : zoom de ville ; plusieurs : tous visibles)
  function fit(state, options) {
    const pts = state.points || [];
    if (!pts.length) return;
    if (pts.length === 1) state.map.setView([pts[0].lat, pts[0].lon], (options && options.zoom) || 13);
    else state.map.fitBounds(L.latLngBounds(pts.map(p => [p.lat, p.lon])), { padding: [30, 30], maxZoom: 12 });
  }

  window.JobMap = { show, link };
})();
