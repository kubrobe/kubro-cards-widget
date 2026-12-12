/**
 * Kubro Cards — Korean flashcards that live on your phone's home screen.
 * Reads cards from the "Korean study tracker" sheet and writes your progress back to it.
 *
 * Tabs it uses:
 *   Vocab           (read; Status and Times wrong are updated the same way the KubroKorean bot does)
 *   Survival deck   (read; add your own rows any time)
 *   Card progress   (spaced-repetition state, one row per card; created if missing)
 *   Card log        (one row per day: cards reviewed, knew it, didn't; created if missing)
 *   Study log       (minutes studied: one row per day, source and activity; shared with the bot)
 *   Roadmap         (speaking roadmap weeks, milestones, landing date and daily goal)
 *   Game, Quiz log  (read only, for the Progress dashboard: XP, level and quiz scores from the bot)
 *
 * This is a separate project from the KubroKorean bot and does not change the bot.
 */

var SHEET_ID = '1hZJH02d-_LdCizt1Na9zCjtl_jw69z_unrrBY6iQAAo';
var TZ = 'Asia/Tashkent';
var PROGRESS_HEAD = ['Deck', 'Korean', 'Box', 'Due', 'Reviews', 'Knew it', "Didn't", 'Last reviewed'];
var LOG_HEAD = ['Date', 'Cards reviewed', 'Knew it', "Didn't"];
var SURVIVAL_HEAD = ['Korean', 'Meaning', 'Example', 'Example (English)', 'Week', 'Topic'];
var STUDY_HEAD = ['Date', 'Source', 'Activity', 'Minutes', 'Count', 'Note'];
var LEVELS = [[0, '신입생 (freshman)'], [500, '새내기 (newbie)'], [1500, '2학년 (2nd year)'], [3000, '3학년 (3rd year)'], [5000, '4학년 (4th year)'], [8000, '졸업생 (graduate)']];
var LEARNED_BOX = 2; // a card counts as learned once you knew it twice in a row (next review 3+ days away)

function doGet() {
  return HtmlService.createHtmlOutputFromFile('Index')
    .setTitle('Kubro Cards')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1, maximum-scale=1')
    .addMetaTag('mobile-web-app-capable', 'yes');
}

function book() { return SpreadsheetApp.openById(SHEET_ID); }
function tab(name, head) {
  var ss = book(), sh = ss.getSheetByName(name);
  if (!sh) {
    sh = ss.insertSheet(name);
    sh.getRange(1, 1, 1, head.length).setValues([head]).setFontWeight('bold');
    sh.setFrozenRows(1);
  }
  return sh;
}
function rows(sh, cols) {
  var n = sh.getLastRow();
  return n < 2 ? [] : sh.getRange(2, 1, n - 1, cols).getValues();
}
function ymd(v) {
  if (v instanceof Date) return Utilities.formatDate(v, TZ, 'yyyy-MM-dd');
  return String(v || '');
}
function today() { return Utilities.formatDate(new Date(), TZ, 'yyyy-MM-dd'); }

/** Everything the app needs, in one call. */
function getData() {
  var cards = [];
  rows(tab('Vocab', ['Korean', 'Meaning', 'Example', 'Topic', 'Date added', 'Status', 'Times wrong']), 7).forEach(function (r) {
    if (r[0]) cards.push({ deck: 'tracker', ko: String(r[0]).trim(), en: String(r[1]), ex: String(r[2] || ''), exEn: '', topic: String(r[3] || ''), status: String(r[5] || 'New') });
  });
  rows(tab('Survival deck', SURVIVAL_HEAD), 6).forEach(function (r) {
    if (r[0]) cards.push({ deck: 'survival', ko: String(r[0]).trim(), en: String(r[1]), ex: String(r[2] || ''), exEn: String(r[3] || ''), week: Number(r[4]) || 0, topic: String(r[5] || '') });
  });
  var progress = {};
  rows(tab('Card progress', PROGRESS_HEAD), 8).forEach(function (r) {
    if (r[1]) progress[r[0] + '|' + String(r[1]).trim()] = { box: Number(r[2]) || 0, due: ymd(r[3]), reviews: Number(r[4]) || 0, knew: Number(r[5]) || 0, missed: Number(r[6]) || 0 };
  });
  var days = rows(tab('Card log', LOG_HEAD), 2).filter(function (r) { return Number(r[1]) > 0; }).map(function (r) { return ymd(r[0]); });
  return { cards: cards, progress: progress, days: days, today: today() };
}

/**
 * Saves a batch of reviews. Each item: { deck, ko, knew, box, due, at }.
 * Returns the updated list of study days (for the streak).
 */
function saveReviews(items) {
  if (!items || !items.length) return { days: [] };
  var lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    // 1. Card progress: update the row for each card, or add one.
    var ps = tab('Card progress', PROGRESS_HEAD), pr = rows(ps, 8), idx = {};
    pr.forEach(function (r, i) { idx[r[0] + '|' + String(r[1]).trim()] = i; });
    var added = [];
    items.forEach(function (it) {
      var key = it.deck + '|' + it.ko, i = idx[key], row;
      if (i === undefined) { row = [it.deck, it.ko, 0, '', 0, 0, 0, '']; added.push(row); idx[key] = -added.length; }
      else row = i >= 0 ? pr[i] : added[-i - 1];
      row[2] = it.box; row[3] = it.due;
      row[4] = (Number(row[4]) || 0) + 1;
      if (it.knew) row[5] = (Number(row[5]) || 0) + 1; else row[6] = (Number(row[6]) || 0) + 1;
      row[7] = it.at || today();
    });
    // Dates are stored as text so they never shift between time zones.
    var asText = function (r) { return [r[0], r[1], r[2], "'" + ymd(r[3]), r[4], r[5], r[6], "'" + ymd(r[7])]; };
    if (pr.length) ps.getRange(2, 1, pr.length, 8).setValues(pr.map(asText));
    if (added.length) ps.getRange(ps.getLastRow() + 1, 1, added.length, 8).setValues(added.map(asText));

    // 2. Vocab tab: same Status / Times wrong rules as the bot's flashcards.
    var vocabItems = items.filter(function (it) { return it.deck === 'tracker'; });
    if (vocabItems.length) {
      var vs = book().getSheetByName('Vocab'), vr = rows(vs, 7);
      vocabItems.forEach(function (it) {
        for (var i = 0; i < vr.length; i++) {
          if (String(vr[i][0]).trim() !== it.ko) continue;
          var status = vr[i][5] || 'New', wrong = Number(vr[i][6]) || 0;
          if (it.knew) status = status === 'New' ? 'Learning' : 'Known';
          else { status = 'Learning'; wrong++; }
          vr[i][5] = status; vr[i][6] = wrong;
          vs.getRange(i + 2, 6, 1, 2).setValues([[status, wrong]]); // only this word's two cells
          break;
        }
      });
    }

    // 3. Card log: one row per day.
    var ls = tab('Card log', LOG_HEAD), lr = rows(ls, 4), byDay = {};
    items.forEach(function (it) {
      var d = it.at || today();
      byDay[d] = byDay[d] || [0, 0, 0];
      byDay[d][0]++; byDay[d][it.knew ? 1 : 2]++;
    });
    Object.keys(byDay).forEach(function (d) {
      var found = -1;
      for (var i = 0; i < lr.length; i++) if (ymd(lr[i][0]) === d) { found = i; break; }
      if (found >= 0) {
        var r = lr[found];
        ls.getRange(found + 2, 1, 1, 4).setValues([["'" + d, (Number(r[1]) || 0) + byDay[d][0], (Number(r[2]) || 0) + byDay[d][1], (Number(r[3]) || 0) + byDay[d][2]]]);
      } else {
        ls.appendRow(["'" + d, byDay[d][0], byDay[d][1], byDay[d][2]]);
        lr.push([d, byDay[d][0], byDay[d][1], byDay[d][2]]);
      }
    });
    var days = rows(ls, 2).filter(function (r) { return Number(r[1]) > 0; }).map(function (r) { return ymd(r[0]); });
    return { days: days };
  } finally {
    lock.releaseLock();
  }
}

// ---------- minutes studied ----------
/**
 * Adds study minutes. Each item: { date, activity, minutes, count, note }.
 * One row per day + source + activity, so the tab stays short.
 */
function logStudy(items) {
  if (!items || !items.length) return { ok: true };
  var lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    addStudy(items, 'App');
    return { ok: true };
  } finally {
    lock.releaseLock();
  }
}
function addStudy(items, source) {
  var sh = tab('Study log', STUDY_HEAD), r = rows(sh, 6);
  items.forEach(function (it) {
    var d = it.date || today(), m = Math.round((Number(it.minutes) || 0) * 10) / 10;
    if (m <= 0 && !it.count) return;
    for (var i = 0; i < r.length; i++) {
      if (ymd(r[i][0]) === d && r[i][1] === source && r[i][2] === it.activity) {
        r[i][3] = Math.round(((Number(r[i][3]) || 0) + m) * 10) / 10;
        r[i][4] = (Number(r[i][4]) || 0) + (Number(it.count) || 0);
        sh.getRange(i + 2, 4, 1, 2).setValues([[r[i][3], r[i][4]]]);
        return;
      }
    }
    var row = ["'" + d, source, it.activity, m, Number(it.count) || 0, it.note || ''];
    sh.appendRow(row);
    r.push([d, source, it.activity, m, Number(it.count) || 0, it.note || '']);
  });
}

// ---------- progress dashboard ----------
function levelOf(xp) { var i = 0; LEVELS.forEach(function (l, j) { if (xp >= l[0]) i = j; }); return i; }

/** Everything the Progress tab shows, in one call. */
function getDashboard() {
  var ss = book(), out = { today: today() };

  // XP and level from the bot's Game tab
  var game = ss.getSheetByName('Game');
  var g = game ? game.getRange('B2:B8').getValues().map(function (r) { return r[0]; }) : [];
  var xp = Number(g[0]) || 0, li = levelOf(xp);
  out.game = { xp: xp, level: li + 1, levelName: LEVELS[li][1], levelFrom: LEVELS[li][0],
    levelTo: li + 1 < LEVELS.length ? LEVELS[li + 1][0] : null, nextName: li + 1 < LEVELS.length ? LEVELS[li + 1][1] : '',
    streak: Number(g[2]) || 0, best: Number(g[3]) || 0, shields: g[4] === '' || g[4] === undefined ? 1 : Number(g[4]),
    episode: Number(g[5]) || 1, bosses: Number(g[6]) || 0 };

  // minutes per day (all sources) and every day with any study
  var minutes = {}, active = {};
  rows(tab('Study log', STUDY_HEAD), 6).forEach(function (r) {
    var d = ymd(r[0]); if (!d) return;
    minutes[d] = Math.round(((minutes[d] || 0) + (Number(r[3]) || 0)) * 10) / 10;
    if (Number(r[3]) > 0 || Number(r[4]) > 0) active[d] = 1;
  });
  rows(tab('Card log', LOG_HEAD), 2).forEach(function (r) { if (Number(r[1]) > 0) active[ymd(r[0])] = 1; });

  // quiz and role-play scores from the bot's Quiz log
  var quizzes = [];
  var ql = ss.getSheetByName('Quiz log');
  if (ql) rows(ql, 4).forEach(function (r) {
    var d = ymd(r[0]), s = Number(r[2]);
    if (!d) return;
    active[d] = 1;
    if (r[2] === '' || isNaN(s)) return;
    quizzes.push({ date: d, score: s, type: String(r[3] || '') });
  });
  out.minutes = minutes;
  out.active = Object.keys(active).sort();
  out.quizzes = quizzes;

  // cards learned per deck
  var prog = {};
  rows(tab('Card progress', PROGRESS_HEAD), 8).forEach(function (r) { if (r[1]) prog[r[0] + '|' + String(r[1]).trim()] = Number(r[2]) || 0; });
  var decks = { tracker: { total: 0, learned: 0, learning: 0 }, survival: { total: 0, learned: 0, learning: 0 } };
  rows(tab('Vocab', ['Korean']), 7).forEach(function (r) {
    if (!r[0]) return;
    var k = 'tracker|' + String(r[0]).trim(), d = decks.tracker, st = String(r[5] || 'New');
    d.total++;
    if (st === 'Known' || (k in prog && prog[k] >= LEARNED_BOX)) d.learned++;
    else if (st === 'Learning' || k in prog) d.learning++;
  });
  rows(tab('Survival deck', SURVIVAL_HEAD), 1).forEach(function (r) {
    if (!r[0]) return;
    var k = 'survival|' + String(r[0]).trim(), d = decks.survival;
    d.total++;
    if (k in prog && prog[k] >= LEARNED_BOX) d.learned++;
    else if (k in prog) d.learning++;
  });
  out.decks = decks;

  // roadmap
  out.roadmap = readRoadmap();
  return out;
}
function readRoadmap() {
  var sh = book().getSheetByName('Roadmap');
  var r = { start: '2026-12-14', arrival: '2027-02-20', goal: 25, weeks: [] };
  if (!sh) return r;
  var top = sh.getRange('A1:F1').getValues()[0];
  r.start = ymd(top[1]) || r.start; r.arrival = ymd(top[3]) || r.arrival; r.goal = Number(top[5]) || 25;
  var n = sh.getLastRow();
  if (n >= 4) sh.getRange(4, 1, n - 3, 6).getValues().forEach(function (w, i) {
    if (!w[0]) return;
    r.weeks.push({ row: i + 4, week: Number(w[0]), start: ymd(w[1]), end: ymd(w[2]), theme: String(w[3] || ''), milestone: String(w[4] || ''), passed: w[5] === true || String(w[5]).toUpperCase() === 'TRUE' });
  });
  return r;
}
/** Ticks or unticks a milestone on the Roadmap tab. */
function setMilestone(week, passed) {
  var sh = book().getSheetByName('Roadmap');
  var rm = readRoadmap(), w = rm.weeks.filter(function (x) { return x.week === Number(week); })[0];
  if (!sh || !w) throw new Error('No roadmap week ' + week);
  sh.getRange(w.row, 6).setValue(!!passed);
  return readRoadmap();
}

/** Run this once from the editor to check the sheet connection (optional). */
function test() {
  var d = getData();
  Logger.log(d.cards.length + ' cards, ' + Object.keys(d.progress).length + ' with progress, study days: ' + d.days.join(', '));
  Logger.log(JSON.stringify(getDashboard()));
}

// ---------- Android widget app (repo kubro-cards-widget) ----------
/**
 * The phone widget can't sign in to Google, so it talks to a second deployment of this script whose
 * access is "Anyone". Every request must carry the app key saved in Project Settings > Script properties
 * as APP_KEY; without it nothing is read or written. The page you open in the browser (doGet) is unchanged.
 *
 * Request (POST, JSON): { key, action: "sync", reviews: [{deck, ko, knew, box, due, at}], study: [{date, activity, minutes, count, note}] }
 * Answer: { ok, data: getData(), summary: { minutes, active, arrival, goal } }
 */
function doPost(e) {
  var out;
  try {
    var body = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    var appKey = PropertiesService.getScriptProperties().getProperty('APP_KEY');
    if (!appKey || appKey.length < 12) throw new Error('No APP_KEY yet. Add it in Project Settings > Script properties.');
    if (body.key !== appKey) {
      out = { ok: false, error: 'Wrong app key.' };
    } else if (body.action === 'sync') {
      var reviews = cleanReviews(body.reviews), study = cleanStudy(body.study);
      if (reviews.length) saveReviews(reviews);
      if (study.length) {
        var lock = LockService.getScriptLock();
        lock.waitLock(30000);
        try { addStudy(study, 'Widget'); } finally { lock.releaseLock(); }
      }
      var d = getDashboard();
      out = { ok: true, data: getData(), summary: { minutes: d.minutes, active: d.active, arrival: d.roadmap.arrival, goal: d.roadmap.goal } };
    } else {
      out = { ok: false, error: 'Unknown action.' };
    }
  } catch (err) {
    out = { ok: false, error: String((err && err.message) || err) };
  }
  return ContentService.createTextOutput(JSON.stringify(out)).setMimeType(ContentService.MimeType.JSON);
}
var DAY_RE = /^\d{4}-\d{2}-\d{2}$/;
function cleanReviews(list) {
  return (Array.isArray(list) ? list : []).filter(function (r) {
    return r && (r.deck === 'tracker' || r.deck === 'survival') && typeof r.ko === 'string' && r.ko.length && r.ko.length < 200 &&
      typeof r.knew === 'boolean' && r.box === Math.floor(r.box) && r.box >= 0 && r.box <= 6 && DAY_RE.test(r.due) && DAY_RE.test(r.at);
  }).slice(0, 500).map(function (r) { return { deck: r.deck, ko: r.ko.trim(), knew: r.knew, box: r.box, due: r.due, at: r.at }; });
}
function cleanStudy(list) {
  return (Array.isArray(list) ? list : []).filter(function (s) {
    return s && DAY_RE.test(s.date) && Number(s.minutes) > 0 && Number(s.minutes) <= 240;
  }).slice(0, 50).map(function (s) {
    return { date: s.date, activity: 'Flashcards', minutes: Number(s.minutes), count: 0, note: 'Timed on the Kubro Cards widget' };
  });
}
