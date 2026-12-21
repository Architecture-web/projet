/*
 * Ajout d'une date à Google Calendar, sans clé API ni connexion Google : un lien « TEMPLATE » ouvre Google Calendar
 * avec l'événement pré-rempli (l'utilisateur n'a plus qu'à enregistrer), et un fichier .ics fonctionne avec
 * Apple Calendar, Outlook et les autres agendas.
 *
 *   GCal.link({ title, start, minutes, allDay, details, location })   URL Google Calendar
 *   GCal.ics({ title, start, minutes, allDay, details, location })    contenu d'un fichier .ics
 *   GCal.download(filename, event)                                    télécharge le fichier .ics
 *
 * start : Date, ou texte ISO (« 2027-01-15T09:30:00Z » ; « 2027-01-31 » pour une journée entière avec allDay).
 */
(function () {
  const pad = n => String(n).padStart(2, '0');

  // « 20270115T093000Z » (UTC) pour une heure précise
  const stamp = d => d.getUTCFullYear() + pad(d.getUTCMonth() + 1) + pad(d.getUTCDate()) + 'T' +
    pad(d.getUTCHours()) + pad(d.getUTCMinutes()) + pad(d.getUTCSeconds()) + 'Z';

  // « 20270131 » pour une journée entière (date locale, pas de décalage de fuseau)
  const dayStamp = d => d.getFullYear() + pad(d.getMonth() + 1) + pad(d.getDate());

  function parse(event) {
    if (event.allDay) {
      const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(event.start));
      const first = m ? new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3])) : new Date(event.start);
      const next = new Date(first.getFullYear(), first.getMonth(), first.getDate() + 1); // fin exclusive
      return { dates: dayStamp(first) + '/' + dayStamp(next), start: dayStamp(first), end: dayStamp(next) };
    }
    const start = new Date(event.start);
    const end = new Date(start.getTime() + (event.minutes || 60) * 60000);
    return { dates: stamp(start) + '/' + stamp(end), start: stamp(start), end: stamp(end) };
  }

  function link(event) {
    const p = new URLSearchParams({ action: 'TEMPLATE', text: event.title, dates: parse(event).dates,
      details: event.details || '', location: event.location || '' });
    return 'https://calendar.google.com/calendar/render?' + p.toString();
  }

  // Les virgules, points-virgules et retours à la ligne ont un sens dans un fichier .ics
  const escapeIcs = s => String(s || '').replace(/\\/g, '\\\\').replace(/\n/g, '\\n').replace(/,/g, '\\,').replace(/;/g, '\\;');

  function ics(event) {
    const t = parse(event);
    const allDay = !!event.allDay;
    return [
      'BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//SkillQuest//Job Board//FR', 'CALSCALE:GREGORIAN', 'BEGIN:VEVENT',
      'UID:' + Date.now() + '-' + Math.random().toString(36).slice(2) + '@skillquest',
      'DTSTAMP:' + stamp(new Date()),
      allDay ? 'DTSTART;VALUE=DATE:' + t.start : 'DTSTART:' + t.start,
      allDay ? 'DTEND;VALUE=DATE:' + t.end : 'DTEND:' + t.end,
      'SUMMARY:' + escapeIcs(event.title),
      'DESCRIPTION:' + escapeIcs(event.details),
      'LOCATION:' + escapeIcs(event.location),
      'END:VEVENT', 'END:VCALENDAR'
    ].join('\r\n');
  }

  function download(filename, event) {
    const url = URL.createObjectURL(new Blob([ics(event)], { type: 'text/calendar;charset=utf-8' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = filename.replace(/[^\w.-]+/g, '-') + '.ics';
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  window.GCal = { link, ics, download };
})();
