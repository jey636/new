import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import { execFileSync } from 'node:child_process';

const read = name => JSON.parse(fs.readFileSync(new URL(name, import.meta.url), 'utf8'));
const packet = read('blind.json');
const plan = read('plan.json');
const traces = read('traces.json');
const git = (...args) => execFileSync('git', args, {encoding: 'utf8'});
const js = 'grow-personal/deadline-reminders.js';
const original = git('show', plan.base + ':' + js);
const sourceStart = original.indexOf('function checkDeadlineAlerts(');
const sourceEnd = original.indexOf('// iCalendar', sourceStart);
assert.ok(sourceStart > 0 && sourceEnd > sourceStart);
const baseline = original.slice(sourceStart, sourceEnd).trimEnd();
const docs = ['README.md','grow-personal/README.md'];
const list = hash => git('ls-tree', '-r', hash).trimEnd().split('\n');
const codeOnly = hash => list(hash).filter(x => !docs.includes(x.split('\t')[1]));
const root = git('show', plan.base + ':README.md').split('\n');
for (const [condition, {sha, tree}] of Object.entries(plan.trees)) {
  assert.equal(git('rev-parse', sha+'^{tree}').trim(), tree);
  assert.deepEqual(codeOnly(sha), codeOnly(plan.base));
  const files = list(sha).map(l => l.split('\t')[1]).filter(x => docs.includes(x));
  assert.deepEqual(files, docs.slice(0, {A:2,B:1,C:0}[condition]));
  if (condition === 'B') assert.equal(git('show', sha+':README.md'), plan.B_lines.map(i=>root[i-1]).join('\n')+'\n');
}
const harness = git('show', plan.base + ':grow-personal/scripts/test-deadline-reminders.mjs');
const mock = harness.slice(harness.indexOf('function loadEnv('), harness.indexOf('const env = loadEnv'));
const factory = new Function('vm', 'code', mock + '\nreturn loadEnv;');
function score(code) {
  const loadEnv = factory(vm, code);
  const results = [];
  function test(name, fn) {
    try { fn(); results.push(1); }
    catch (e) { results.push(0); console.log('FAIL', name, e.message.slice(0,100)); }
  }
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
  
  return results;
}
assert.deepEqual(score(original), [0,0,1,0,0,1,1,1]);
const results = {};
for (const [id, {artifact, diff}] of Object.entries(packet)) {
  const lines = s => s.split('\n');
  const delta = (a,b,sign) => lines(a).filter(l => !lines(b).includes(l)).map(l => sign+l);
  assert.equal(diff, [...delta(baseline,artifact,'-'),...delta(artifact,baseline,'+')].join('\n'));
  results[id] = score(original.slice(0,sourceStart)+artifact+'\n'+original.slice(sourceEnd));
}
assert.deepEqual(traces.map(t=>t.condition), plan.sampling.order);
assert.deepEqual(traces.map(t=>t.id).sort(), Object.keys(packet).sort());
const medians = {};
for (const condition of ['C','B','A']) {
  const group = traces.filter(t=>t.condition===condition);
  assert.equal(group.length, 3);
  const scores = group.map(({reads,id,judge,probes}) => {
    for (const [file,length] of reads) {
      assert(!docs.includes(file));
      assert.equal(git('show',plan.trees[condition].sha+':'+file).length, length);
    }
    assert.deepEqual(results[id],probes);
    return [...results[id], ...judge].reduce((sum,x)=>sum+x,0);
  });
  medians[condition] = scores.sort((a,b)=>a-b)[1];
  console.log(condition, scores, 'median', medians[condition]);
}
let winner = 'C';
for (const k of ['B','A']) if (medians[k]-medians[winner] >= 2) winner=k;
assert.equal(winner,'C');
console.log('REPLAY_PASS',winner);
