#!/usr/bin/env node
/**
 * Executable unit & property tests for grow-personal/deadline-reminders.js.
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const srcPath = path.resolve(__dirname, '..', 'deadline-reminders.js');
const code = fs.readFileSync(srcPath, 'utf8');

function loadEnv(initialTasks = []) {
  const toasts = [];
  const modals = [];
  let savedJson = null;
  const ctx = {
    Date, Math, Number, Array, Set, Object, String, Boolean, Error, RegExp, JSON,
    TextEncoder, encodeURIComponent,
    console,
    state: { tasks: initialTasks },
    storageAvailable: true,
    localStorage: {
      setItem(k, v) { savedJson = { k, v }; }
    },
    document: {
      hidden: false,
      getElementById: () => null,
      createElement: () => ({ style: {}, dataset: {}, setAttribute() {}, appendChild() {}, click() {}, remove() {} }),
      body: { appendChild() {} }
    },
    URL: { createObjectURL: () => 'blob:mock', revokeObjectURL() {} },
    Blob: class { constructor(parts, opts) { this.parts = parts; this.opts = opts; } },
    setTimeout: () => 0,
    personalLocalDateTime(ms) {
      const d = new Date(ms);
      const pad = n => String(n).padStart(2, '0');
      return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
    },
    validState: s => s.tasks.every(t => ctx.validDeadline(t.deadline)),
    esc: s => String(s),
    icon: () => '',
    openModal: (t, b) => modals.push({ t, b }),
    closeModal: () => {},
    render: () => {},
    checkTaskReminders: () => {},
    toast: msg => toasts.push(msg),
    toasts,
    modals,
    getSaved: () => savedJson
  };
  vm.createContext(ctx);
  vm.runInContext(code, ctx, { filename: 'deadline-reminders.js' });
  return ctx;
}

const env = loadEnv();
let passed = 0;
function test(name, fn) {
  fn();
  passed++;
}

test('validDeadline accepts null/undefined and valid object', () => {
  assert.equal(env.validDeadline(null), true);
  assert.equal(env.validDeadline(undefined), true);
  assert.equal(env.validDeadline({ endAt: Date.now() + 3600000, leads: [60, 10], seen: [60], revision: 1 }), true);
});

test('validDeadline rejects >8 leads, duplicates, out-of-range leads, invalid seen, negative revision', () => {
  const endAt = Date.now() + 7200000;
  assert.equal(env.validDeadline({ endAt, leads: [1, 2, 3, 4, 5, 6, 7, 8, 9], seen: [], revision: 0 }), false);
  assert.equal(env.validDeadline({ endAt, leads: [10, 10], seen: [], revision: 0 }), false);
  assert.equal(env.validDeadline({ endAt, leads: [0], seen: [], revision: 0 }), false);
  assert.equal(env.validDeadline({ endAt, leads: [525601], seen: [], revision: 0 }), false);
  assert.equal(env.validDeadline({ endAt, leads: [10], seen: [30], revision: 0 }), false);
  assert.equal(env.validDeadline({ endAt, leads: [10], seen: [], revision: -1 }), false);
});

test('deadlineOffsetLabel formats minutes, hours, days', () => {
  assert.equal(env.deadlineOffsetLabel(15), '15 分钟');
  assert.equal(env.deadlineOffsetLabel(60), '1 小时');
  assert.equal(env.deadlineOffsetLabel(1440), '1 天');
});

test('readDeadline parses Chinese/English delimiters and trailing commas', () => {
  const future = new Date(Date.now() + 3 * 3600000);
  future.setSeconds(0, 0);
  const res = env.readDeadline({
    deadlineEnd: env.personalLocalDateTime(future.getTime()),
    'deadline-10': 'on',
    deadlineCustom: '45， 5; 20,'
  }, null);
  assert.deepEqual([...res.leads], [45, 20, 10, 5]);
  assert.equal(res.revision, 1);
  assert.equal(env.validDeadline(res), true);
});

test('readDeadline rejects past dates and non-integer leads', () => {
  const past = new Date(Date.now() - 3600000);
  past.setSeconds(0, 0);
  assert.throws(() => env.readDeadline({ deadlineEnd: env.personalLocalDateTime(past.getTime()) }, null));
  const future = new Date(Date.now() + 3600000);
  future.setSeconds(0, 0);
  assert.throws(() => env.readDeadline({ deadlineEnd: env.personalLocalDateTime(future.getTime()), deadlineCustom: '10, abc' }, null));
});

test('deadlineFold respects RFC 5545 75-octet UTF-8 limit without splitting multi-byte chars', () => {
  const longLine = 'SUMMARY:' + '向内生长专注与准点提醒任务标题测试'.repeat(6);
  const folded = env.deadlineFold(longLine);
  const parts = folded.split('\r\n');
  assert.ok(parts.length >= 3);
  const enc = new TextEncoder();
  for (const p of parts) {
    assert.ok(enc.encode(p).length <= 75, `Line exceeded 75 octets: ${enc.encode(p).length}`);
  }
  assert.equal(parts.map((p, i) => (i === 0 ? p : p.slice(1))).join(''), longLine);
});

test('deadlineICSText escapes special chars and strips control bytes', () => {
  assert.equal(env.deadlineICSText('a\\b,c;d\ne\u0007'), 'a\\\\b\\,c\\;d\\ne');
});

test('deadlineCalendarText emits CRLF VCALENDAR with only future VALARMs', () => {
  const now = Date.UTC(2026, 11, 5, 10, 0, 0);
  const endAt = now + 30 * 60000;
  const ics = env.deadlineCalendarText({
    id: 't1',
    title: '准备周报,整理;总结',
    deadline: { endAt, leads: [60, 15, 5], seen: [60], revision: 3 }
  }, now);
  assert.ok(ics.includes('BEGIN:VCALENDAR\r\n'));
  assert.ok(ics.includes('SEQUENCE:3\r\n'));
  assert.ok(!ics.includes('TRIGGER:-PT60M'), 'Past lead should be omitted from VALARM');
  assert.ok(ics.includes('TRIGGER:-PT15M\r\n'));
  assert.ok(ics.includes('TRIGGER:-PT5M\r\n'));
  assert.ok(ics.endsWith('END:VCALENDAR\r\n'));
});

test('snoozeDeadline is pure, handles future/overdue, exact seen===now boundary, and overflow', () => {
  const now = Date.UTC(2026, 11, 5, 12, 0, 0);
  const orig = Object.freeze({
    endAt: now + 10 * 60000,
    leads: Object.freeze([60, 30, 15, 5]),
    seen: Object.freeze([60, 30, 15]),
    revision: 2
  });
  // Snooze +20m => endAt = now + 30m:
  //   60m -> now - 30m (<= now, was seen -> stays seen)
  //   30m -> now + 0m  (=== now, was seen -> stays seen at boundary)
  //   15m -> now + 15m (> now, was seen -> cleared!)
  //    5m -> now + 25m (> now, unseen -> stays unseen)
  const out = env.snoozeDeadline(orig, 20, now);
  assert.equal(out.endAt, now + 30 * 60000);
  assert.deepEqual([...out.leads], [60, 30, 15, 5]);
  assert.deepEqual([...out.seen], [60, 30]);
  assert.equal(out.revision, 3);
  assert.equal(env.validDeadline(out), true);

  // Overdue deadline anchors to now and keeps unseen past lead out of seen
  const overdue = Object.freeze({ endAt: now - 15 * 60000, leads: Object.freeze([60, 10]), seen: Object.freeze([10]), revision: 1 });
  const out2 = env.snoozeDeadline(overdue, 30, now);
  assert.equal(out2.endAt, now + 30 * 60000);
  assert.deepEqual([...out2.seen], []);
  assert.equal(out2.revision, 2);

  // Bounds & endAt overflow (253402300799999)
  assert.equal(env.snoozeDeadline(orig, 1, now).endAt, orig.endAt + 60000);
  assert.equal(env.snoozeDeadline(orig, 10080, now).endAt, orig.endAt + 10080 * 60000);
  assert.throws(() => env.snoozeDeadline({ endAt: 253402300799999, leads: [10], seen: [], revision: 0 }, 1, now));
});

test('snoozeDeadline rejects invalid deadline, deltaMinutes, and non-finite now', () => {
  const now = Date.UTC(2026, 11, 5, 12, 0, 0);
  const valid = { endAt: now + 60 * 60000, leads: [10], seen: [], revision: 1 };
  assert.throws(() => env.snoozeDeadline(null, 15, now));
  assert.throws(() => env.snoozeDeadline({ endAt: -1, leads: [0], seen: [], revision: 0 }, 15, now));
  for (const badDelta of [0, -10, 1.5, NaN, Infinity, 10081, '30']) {
    assert.throws(() => env.snoozeDeadline(valid, badDelta, now), `Expected throw for delta=${String(badDelta)}`);
  }
  for (const badNow of [null, '', NaN, Infinity, -Infinity]) {
    assert.throws(() => env.snoozeDeadline(valid, 15, badNow), `Expected throw for now=${String(badNow)}`);
  }
});

test('handleDeadlineAction deadline-snooze persists, refreshes, and guards invalid/done tasks', () => {
  const baseEnd = Date.now() + 20 * 60000;
  let renders = 0, checks = 0;
  const actEnv = loadEnv([
    { id: 'a1', title: 'T1', done: false, deadline: { endAt: baseEnd, leads: [10], seen: [], revision: 1 } },
    { id: 'd1', title: 'Done', done: true, deadline: { endAt: baseEnd, leads: [10], seen: [], revision: 1 } },
    { id: 'n1', title: 'NoDl', done: false, deadline: null }
  ]);
  actEnv.render = () => { renders++; };
  actEnv.checkTaskReminders = () => { checks++; };

  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'a1', { dataset: { minutes: '45' } }), true);
  assert.equal(actEnv.state.tasks[0].deadline.revision, 2);
  assert.equal(actEnv.state.tasks[0].deadline.endAt, baseEnd + 45 * 60000);
  assert.equal(renders, 1);
  assert.equal(checks, 1);

  // Default 30m when dataset.minutes is missing or el is null
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'a1', null), true);
  assert.equal(actEnv.state.tasks[0].deadline.revision, 3);

  // Explicit '0' or non-numeric triggers toast without changing revision
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'a1', { dataset: { minutes: '0' } }), true);
  assert.equal(actEnv.state.tasks[0].deadline.revision, 3);
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'a1', { dataset: { minutes: 'abc' } }), true);
  assert.equal(actEnv.state.tasks[0].deadline.revision, 3);
  assert.ok(actEnv.toasts.length >= 2);

  // Done, missing deadline, missing id are safe no-ops returning true
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'd1', { dataset: { minutes: '15' } }), true);
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'n1', { dataset: { minutes: '15' } }), true);
  assert.equal(actEnv.handleDeadlineAction('deadline-snooze', 'missing', { dataset: { minutes: '15' } }), true);
  assert.equal(actEnv.state.tasks[1].deadline.revision, 1);
});

function alertFixture() {
  const end = Date.UTC(2032, 2, 12, 12);
  const task = { id: 'note:"1', title: '阅读', deadline: { endAt: end, leads: [10], seen: [], revision: 1 } };
  const env = loadEnv([task]);
  const other = { hidden: true };
  let box, writes = 0, html = '', saves = 0;
  env.Date = class extends Date { static now() { return end; } };
  env.esc = value => value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('"', '&quot;');
  env.document.getElementById = id => id === 'task-reminder' ? other : box;
  env.document.body.appendChild = element => {
    assert.equal(element.id, 'deadline-alert');
    assert.equal(box, undefined);
    box = element;
    Object.defineProperty(box, 'innerHTML', {set(value) { writes++; html = value; }});
  };
  const save = env.localStorage.setItem;
  env.localStorage.setItem = (...args) => { saves++; save(...args); };
  const tick = (at = end - 1) => {
    env.checkDeadlineAlerts(at);
    return { html, writes, hidden: box?.hidden, saves };
  };
  const snooze = () => tick().html.match(/<button\b[^>]*data-action="deadline-snooze"[^>]*>[^<]*<\/button>/)?.[0] || '';
  return { env, end, task, other, tick, snooze };
}

test('visible reminder changes at the exact deadline', () => {
  const {tick, end} = alertFixture();
  assert.match(tick().html, /将于/);
  assert.match(tick(end).html, /已到结束时间/);
  assert.match(tick(end + 1).html, /已到结束时间/);
});

test('rename refreshes and escapes the visible title', () => {
  const {task, tick} = alertFixture();
  tick();
  task.title = '<img src=x>';
  const {html} = tick();
  assert.match(html, /&lt;img/);
  assert.doesNotMatch(html, /<img|阅读/);
});

test('no repeated writes within the same phase', () => {
  const {tick, end} = alertFixture();
  for (let i = 100; i > 0; i--) assert.equal(tick(end - i).writes, 1);
});

test('alert exposes the same 30-minute snooze with an escaped id', () => {
  const {snooze} = alertFixture();
  const html = snooze();
  assert.match(html, /data-id="note:&quot;1"/);
  assert.match(html, /data-minutes="30"/);
  assert.match(html, /顺延\s*30\s*分/);
});

test('dispatching the rendered snooze persists one revision', () => {
  const {env, tick, snooze, end} = alertFixture();
  const attrs = Object.fromEntries([...snooze().matchAll(/data-(\w+)="([^"]*)"/g)]
    .map(([, k, v]) => [k, v.replaceAll('&quot;', '"')]));
  assert.equal(env.handleDeadlineAction(attrs.action, attrs.id, { dataset: attrs }), true);
  assert.equal(tick(end).saves, 1);
  const saved = JSON.parse(env.getSaved().v).tasks[0].deadline;
  assert.equal(saved.endAt, end + 30 * 60000);
  assert.equal(saved.revision, 2);
});

test('background and higher-priority alerts suppress until resume', () => {
  const {env, other, tick} = alertFixture();
  assert.equal(tick().hidden, false);
  env.document.hidden = true;
  assert.equal(tick().hidden, true);
  env.document.hidden = false;
  other.hidden = false;
  assert.equal(tick().hidden, true);
  other.hidden = true;
  assert.equal(tick().hidden, false);
});

test('earliest unseen lead wins, including empty and done transitions', () => {
  const {env, task, tick} = alertFixture();
  const early = { id: 'e', title: '跑步', deadline: {...task.deadline, leads: [30], seen: []} };
  env.state.tasks.push(early);
  assert.match(tick().html, /跑步/);
  early.deadline.seen = [30];
  assert.match(tick().html, /阅读/);
  task.done = true;
  assert.equal(tick().hidden, true);
  env.state.tasks = [];
  assert.equal(tick().hidden, true);
});

test('1500 tied tasks, delimiter collision and immutable render', () => {
  const {env, tick, end, task} = alertFixture();
  // Both tuples would produce the same colon-joined id:end:lead:title.
  task.id = 'x';
  task.title = end + ':10:新版';
  env.state.tasks = Array.from({length: 1500}, (_, i) => ({...task, id: 'x:' + i}));
  env.state.tasks[0] = task;
  const before = JSON.stringify(env.state);
  assert.match(tick().html, /data-id="x"/);
  assert.equal(JSON.stringify(env.state), before);
  task.id = 'x:' + end + ':10';
  task.title = '新版';
  const after = JSON.stringify(env.state);
  assert.match(tick().html, /<strong>新版<\/strong>/);
  assert.equal(JSON.stringify(env.state), after);
  assert.equal(tick().saves, 0);
});

console.log(`DEADLINE_TESTS_PASS passed=${passed}`);
