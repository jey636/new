#!/usr/bin/env node

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..', '..');
const androidMain = path.join(repoRoot, 'grow-personal', 'android', 'src', 'main');
const javaDir = path.join(androidMain, 'java', 'cn', 'grow', 'personal');
const growCmdPath = path.join(repoRoot, 'grow-personal', 'windows', 'Grow.cmd');
const buildGradlePath = path.join(repoRoot, 'grow-personal', 'android', 'build.gradle');
const manifestPath = path.join(androidMain, 'AndroidManifest.xml');

const failures = [];
function check(cond, msg) {
  if (!cond) failures.push(msg);
}

function stripJavaCommentsAndStrings(s) {
  let out = '', inStr = false, inChr = false, inLine = false, inBlk = false;
  for (let i = 0; i < s.length; i++) {
    const c = s[i], n = s[i + 1];
    if (inLine) { if (c === '\n') { inLine = false; out += '\n'; } continue; }
    if (inBlk) { if (c === '*' && n === '/') { inBlk = false; i++; } continue; }
    if (inStr) { if (c === '\\') { i++; continue; } if (c === '"') { inStr = false; out += '""'; } continue; }
    if (inChr) { if (c === '\\') { i++; continue; } if (c === "'") { inChr = false; out += "''"; } continue; }
    if (c === '/' && n === '/') { inLine = true; i++; continue; }
    if (c === '/' && n === '*') { inBlk = true; i++; continue; }
    if (c === '"') { inStr = true; continue; }
    if (c === "'") { inChr = true; continue; }
    out += c;
  }
  return out;
}

// 1. No committed signing secrets / keystores
function walkFiles(dir, acc = []) {
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    if (ent.name === '.git' || ent.name === 'node_modules' || ent.name === 'build' || ent.name === '.gradle') continue;
    const full = path.join(dir, ent.name);
    if (ent.isDirectory()) walkFiles(full, acc);
    else acc.push(full);
  }
  return acc;
}
for (const f of walkFiles(repoRoot)) {
  const rel = path.relative(repoRoot, f).replace(/\\/g, '/');
  check(!/\.(jks|keystore|p12|pfx|pem|key)$/i.test(rel), `Secret/keystore file must not be committed: ${rel}`);
}

// 2. Android build.gradle & Manifest invariants (offline-only, icons, configChanges, SDK)
const gradle = fs.readFileSync(buildGradlePath, 'utf8');
check(Number(gradle.match(/\bcompileSdk\s+(\d+)\b/)?.[1]) >= 35, 'build.gradle must target compileSdk >= 35');
check(Number(gradle.match(/\btargetSdk\s+(\d+)\b/)?.[1]) >= 35, 'build.gradle must target targetSdk >= 35');
check(Number(gradle.match(/\bminSdk\s+(\d+)\b/)?.[1]) === 26, 'build.gradle must keep Android 8.0 support (minSdk 26)');

const manifest = fs.readFileSync(manifestPath, 'utf8');
check(!/android\.permission\.ACCESS_NETWORK_STATE/.test(manifest), 'AndroidManifest should not request unnecessary ACCESS_NETWORK_STATE');
check(/android\.permission\.REQUEST_INSTALL_PACKAGES/.test(manifest), 'AndroidManifest must declare REQUEST_INSTALL_PACKAGES for in-app self-update');
check(/<provider[^>]*android:name="\.ApkProvider"[^>]*android:exported="false"[^>]*android:grantUriPermissions="true"/.test(manifest), 'AndroidManifest must declare non-exported .ApkProvider with grantUriPermissions=true');
check(/android:icon="@mipmap\/ic_launcher"/.test(manifest), 'AndroidManifest must declare custom @mipmap/ic_launcher');
check(/android:configChanges="[^"]*orientation[^"]*screenSize[^"]*"/.test(manifest), 'Main activity must handle orientation|screenSize configChanges');
check(/android:launchMode="singleTop"/.test(manifest), 'Main activity must declare launchMode="singleTop"');

check(/<application\b[^>]*android:allowBackup="false"/.test(manifest), 'Keep system cloud backup disabled');
check(/<application\b[^>]*android:usesCleartextTraffic="false"/.test(manifest), 'Reject cleartext HTTP even on Android 8');
const alarmReceiver = manifest.match(/<receiver\b[^>]*android:name="\.Alarms"[^>]*>[\s\S]*?<\/receiver>/)?.[0] || '';
for (const action of ['BOOT_COMPLETED', 'MY_PACKAGE_REPLACED']) {
  check(alarmReceiver.includes('android.intent.action.' + action + '"'), 'Missing reminder restore action ' + action);
}

const javaFiles = fs.readdirSync(javaDir).filter(f => f.endsWith('.java')).sort();
check(javaFiles.length >= 4, 'Expected Android Java source files in cn/grow/personal');
for (const m of manifest.matchAll(/android:name="\.([A-Za-z0-9_]+)"/g)) {
  check(javaFiles.includes(`${m[1]}.java`), `AndroidManifest references missing class .${m[1]}`);
}

// 3. Android Java static safety & reminder contract checks
const rawSources = {};
const cleanSources = {};
for (const f of javaFiles) {
  const raw = fs.readFileSync(path.join(javaDir, f), 'utf8');
  const clean = stripJavaCommentsAndStrings(raw);
  rawSources[f] = raw;
  cleanSources[f] = clean;
  // These helpers attach their return value. Layout changes must not attach it twice.
  const attached = /\b(?:Button|LinearLayout)\s+(\w+)\s*=\s*m\.(?:styledButton|iconPillButton)\(\s*(\w+)\s*,/g;
  for (const match of clean.matchAll(attached)) {
    const [, child, parent] = match;
    const events = new RegExp('\\b' + parent + '\\s*\\.\\s*(addView|removeView)\\(\\s*' + child + '\\s*[,)]|\\b' + parent + '\\s*\\.\\s*removeAllViews\\(|\\b(?:' + child + '|' + parent + ')\\s*=(?!=)|[{}]', 'g');
    events.lastIndex = match.index + match[0].length;
    let depth = 0, event;
    while ((event = events.exec(clean))) {
      if (event[0] === '{') { depth++; continue; }
      if (event[0] === '}' && depth-- > 0) continue;
      check(event[1] !== 'addView', f + ': ' + child + ' is already attached to ' + parent);
      break;
    }
  }


  let b = 0, p = 0, sq = 0;
  for (const ch of clean) {
    if (ch === '{') b++; else if (ch === '}') b--;
    else if (ch === '(') p++; else if (ch === ')') p--;
    else if (ch === '[') sq++; else if (ch === ']') sq--;
    if (b < 0 || p < 0 || sq < 0) break;
  }
  check(b === 0 && p === 0 && sq === 0, `${f}: unbalanced delimiters (b=${b}, p=${p}, sq=${sq})`);
  check(raw.includes('package cn.grow.personal;'), `${f}: missing package cn.grow.personal;`);
  check(raw.includes(`class ${f.replace('.java', '')}`), `${f}: missing matching class declaration`);
  check(!/(?<!android\.content\.)ClipboardManager\b/.test(clean), `${f}: unqualified ClipboardManager is ambiguous with android.text.*`);
  check(!/getSystemService\([^)]+\)\./.test(clean), `${f}: unchecked getSystemService(...). dereference (must null-check)`);
  for (const call of clean.matchAll(/\bPendingIntent\s*\.\s*get(?:Activity|Activities|Broadcast|Service|ForegroundService)\s*\([^;]+/g)) {
    check(/\bFLAG_IMMUTABLE\b/.test(call[0]) && !/\bFLAG_MUTABLE\b/.test(call[0]), `${f}: PendingIntent must be immutable`);
  }
  if (f !== 'Updater.java') {
    check(!/\b(HttpURLConnection|URLConnection|OkHttpClient|Socket\s*\(|openConnection\s*\(|openStream\s*\(|DatagramSocket|WebView|DownloadManager)/.test(clean), `${f}: network API is only permitted in Updater.java`);
  }
  if (f !== 'CraftViews.java') {
    check(!/new\s+AlertDialog\.Builder\s*\(/.test(clean), `${f}: must use CraftViews.createGlassSheet/createGlassMenu instead of boxy stock AlertDialog.Builder`);
  }

  // API 35+ system bar coloring guard
  if (/setStatusBarColor|setNavigationBarColor/.test(clean)) {
    check(/Build\.VERSION\.SDK_INT\s*<\s*35/.test(clean), `${f}: setStatusBarColor/setNavigationBarColor must be guarded with SDK_INT < 35`);
  }

  // Resource references resolve to existing res/ files
  for (const m of clean.matchAll(/(?<!\bandroid\.)\bR\.(drawable|mipmap|layout|xml)\.([a-z0-9_]+)/g)) {
    const dir = m[1] === 'mipmap' ? 'mipmap-anydpi-v26' : m[1];
    const target = path.join(androidMain, 'res', dir, `${m[2]}.xml`);
    check(fs.existsSync(target), `${f}: missing Android resource for ${m[0]}`);
  }
}

const shell = cleanSources['Main.java'];
const dockPages = shell.match(/\bDOCK_TABS\s*=\s*\{([\d,\s]+)\}/)?.[1].split(',').map(Number) ?? [];
const dockLabels = rawSources['Main.java'].match(/\bDOCK_LABELS\s*=\s*\{([^}]+)\}/)?.[1].match(/"[^"]+"/g) ?? [];
check(dockPages.length === 4 && dockLabels.length === dockPages.length && new Set(dockPages).size === dockPages.length,
      'Each of the four dock entries needs its own destination and label');
const reachable = new Set(dockPages);
for (const group of shell.matchAll(/sectionTabs\(new int\[\]\{([\d,\s]+)\}/g)) {
  for (const id of group[1].split(',')) reachable.add(Number(id));
}
for (let id=0; id<=8; id++) check(reachable.has(id), 'Unreachable page ID ' + id);
const widgetLayout = fs.readFileSync(path.join(androidMain,'res','layout','grow_widget.xml'),'utf8');
for (const [,id] of cleanSources['GrowWidget.java'].matchAll(/\bR\.id\.(wg_\w+)/g)) {
  check(widgetLayout.includes('@+id/' + id + '"'), 'Missing RemoteViews target ' + id);
}

// Check the actual text/surface pairs, including labels on inverted swatches.
const themes = [...rawSources['Themes.java'].matchAll(/static final Themes (\w+) = new Themes\(([\s\S]+?)\);/g)];
check(themes.length >= 4, 'Missing theme definitions');
function luminance(rgb) {
  const components = [16, 8, 0].map(shift => ((rgb >>> shift) & 255) / 255)
    .map(x => x <= 0.04045 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4);
  return components[0] * .2126 + components[1] * .7152 + components[2] * .0722;
}
for (const [, theme, args] of themes) {
  const colors = args.match(/0x[\dA-Fa-f]{8}/g) || [];
  check(colors.length === 21, theme + ': unsupported palette format');
  const [canvas, recessed, elevated, , ink, sub, muted, accent, soft, label,
    urgent, alert, evening, gold, caption, swatch] = colors;
  const tint = theme === 'NIGHT' ? .14 : .10;
  const next = [16,8,0].reduce((rgb, shift) => rgb | (Math.round(
    ((elevated >>> shift) & 255) * (1-tint) + ((evening >>> shift) & 255) * tint
  ) << shift), 0);
  for (const [fg, bg] of [[ink, swatch], [sub, swatch], [ink, canvas], [muted, elevated],
    [muted, canvas], [sub, recessed], [accent, canvas], [accent, soft], [label, accent],
    [urgent, alert], [caption, gold], [evening, next], [evening, elevated], [ink, soft], [sub, soft]]) {
    const a = luminance(fg), b = luminance(bg);
    const ratio = (Math.max(a,b) + .05) / (Math.min(a,b) + .05);
    check(ratio >= 4.5, theme + ': ' + fg + ' on ' + bg + ' contrast ' + ratio.toFixed(2));
  }
}

// Specific contract checks for Alarms.java & Main.java
const alarmsClean = cleanSources['Alarms.java'] || '';
check(/FLAG_NO_CREATE/.test(alarmsClean), 'Alarms.java must check existing alarms via FLAG_NO_CREATE');
check(/FLAG_ACTIVITY_SINGLE_TOP/.test(alarmsClean) && /FLAG_ACTIVITY_CLEAR_TOP/.test(alarmsClean), 'Alarms.java notification launch intent must set SINGLE_TOP | CLEAR_TOP');
check(/LATE_LIMIT/.test(alarmsClean), 'Alarms.java must enforce 24h LATE_LIMIT for deferred alarms');
check(/R\.drawable\.ic_notify_sprout/.test(alarmsClean), 'Alarms.java must use custom R.drawable.ic_notify_sprout icon');

const mainClean = cleanSources['Main.java'] || '';
check(/installUncaughtCrashHandler/.test(mainClean) && /showCrashScreen/.test(mainClean), 'Main.java must preserve uncaught crash handler & crash screen');
check(/trackDialog/.test(mainClean) && /onDestroy/.test(mainClean), 'Main.java must track dialogs and dismiss on destroy');
check(/setIncludeFontPadding\(\s*false\s*\)/.test(mainClean), 'Main.java must disable default CJK font padding to keep text optically aligned with icons');

// Android performance & timer accuracy contracts
const focusClean = cleanSources['FocusActivity.java'] || '';
check(/SystemClock\.elapsedRealtime\(\)/.test(focusClean), 'FocusActivity.java must use SystemClock.elapsedRealtime() to prevent countdown drift across sleep/background');
const craftClean = cleanSources['CraftViews.java'] || '';
check(/lastW\s*!=\s*|!=\s*lastW/.test(craftClean), 'CraftViews.java must cache Canvas shaders by bounds (lastW/lastH) to avoid per-frame allocations');
check(/onDetachedFromWindow/.test(craftClean), 'CraftViews.java must cancel ValueAnimators in onDetachedFromWindow to prevent leaks');
check(!/(?<!\.)\bdp\s*\(\s*[^,)]+\s*\)/.test(craftClean), 'CraftViews.dp(Context, float) requires 2 arguments');
const updaterClean = cleanSources['Updater.java'] || '';
check(/setInstanceFollowRedirects\(\s*false\s*\)/.test(updaterClean), 'Updater.java must disable auto-redirects so Authorization headers never leak to S3/CDN');
check(/isAllowedHost/.test(updaterClean) && /isGithubAuthHost/.test(updaterClean), 'Updater.java must restrict network requests to GitHub HTTPS hosts');
const apkProvClean = cleanSources['ApkProvider.java'] || '';
check(/MODE_READ_ONLY/.test(apkProvClean) && /APK_NAME/.test(apkProvClean), 'ApkProvider.java must restrict file access to read-only APK_NAME');
check(fs.existsSync(path.join(androidMain, 'res', 'xml', 'grow_widget_info.xml')), 'Missing res/xml/grow_widget_info.xml');
check(fs.existsSync(path.join(androidMain, 'res', 'layout', 'grow_widget.xml')), 'Missing res/layout/grow_widget.xml');
const tabTodoClean = cleanSources['TabTodo.java'] || '';
const cardFnStart = tabTodoClean.indexOf('void addScenicTaskCard');
const cardFnEnd = tabTodoClean.indexOf('void showTaskDetailModal');
const cardFnBody = (cardFnStart >= 0 && cardFnEnd > cardFnStart) ? tabTodoClean.slice(cardFnStart, cardFnEnd) : '';
check(cardFnBody.length > 0 && !/Store\.computeTaskStats\(\s*m\s*,/.test(cardFnBody), 'TabTodo.addScenicTaskCard must use preloaded sessions instead of re-reading SharedPreferences per card');

// Cross-class symbol check for Tab*.java -> Main.java and Tab* -> Tab*
for (const tabFile of javaFiles.filter(f => f.startsWith('Tab'))) {
  const cs = cleanSources[tabFile];
  const inherited = new Set(['getResources', 'startActivity', 'isFinishing', 'isDestroyed', 'getSharedPreferences', 'getSystemService', 'getPackageName']);
  for (const m of cs.matchAll(/\bm\.([a-zA-Z_][a-zA-Z0-9_]*)\s*\(/g)) {
    if (!inherited.has(m[1])) {
      check(new RegExp(`\\b${m[1]}\\s*\\(`).test(mainClean), `${tabFile}: calls m.${m[1]}() not defined in Main.java`);
    }
  }
  for (const m of cs.matchAll(/\b(Tab[A-Za-z]+)\.([a-zA-Z_][a-zA-Z0-9_]*)\s*\(/g)) {
    const targetSrc = cleanSources[`${m[1]}.java`] || '';
    check(new RegExp(`\\b${m[2]}\\s*\\(`).test(targetSrc), `${tabFile}: calls ${m[1]}.${m[2]}() not defined in ${m[1]}.java`);
  }
}

// 4. Windows Grow.cmd format, offline, safety & UX invariants
const cmdBuf = fs.readFileSync(growCmdPath);
const cmdText = cmdBuf.toString('utf8');
const androidVersion = gradle.match(/\bversionName\s+'(\d+\.\d+\.\d+)'/)?.[1];
const windowsVersion = cmdText.match(/\$clientVersion\s*=\s*'(\d+\.\d+\.\d+)'/)?.[1];
check(androidVersion && windowsVersion === androidVersion, 'Windows and Android release versions must agree');
const marker = '#--GROW-PS--';
const idx = cmdText.lastIndexOf(marker);
check(idx > 0, 'Grow.cmd missing #--GROW-PS-- polyglot marker');
if (idx > 0) {
  const header = cmdText.slice(0, idx + marker.length);
  let body = cmdText.slice(idx + marker.length);
  if (body.startsWith('\r\n')) body = body.slice(2);
  else if (body.startsWith('\n')) body = body.slice(1);
  const headerLines = header.split('\n');
  const badCrlf = headerLines.slice(0, -1).some(l => !l.endsWith('\r'));
  check(!badCrlf, 'Grow.cmd batch header (lines up to #--GROW-PS--) must use CRLF line endings');
  check(!body.includes('\r'), 'Grow.cmd PowerShell body after #--GROW-PS-- must use LF line endings');
  check(!/\b(Invoke-WebRequest|Invoke-RestMethod|Net\.WebClient|DownloadString|DownloadFile)\b/i.test(body), 'Disallowed network helper in Grow.cmd');
  const router=body.slice(body.indexOf('function StartAssistRequest('),body.indexOf('function EndAssistRequest('));
  check(router.includes('$handler.AllowAutoRedirect=$false') && router.includes('$handler.UseProxy=$false'), 'Disallow model redirect and proxy forwarding');
  check((body.match(/\.PostAsync\(/gi)||[]).length===1 && router.includes('$client.PostAsync($uri,$content)'), 'Model requests must stay inside the assistant router');
  const urls=[...router.matchAll(/\$uri='([^']+)'/g)].map(m=>m[1]);
  check(urls.join('|')==='https://api.openai.com/v1/chat/completions|http://127.0.0.1:11434/api/generate', 'Unexpected model provider URL');
  check(body.includes('enabled=$false;quietStart=1410;quietEnd=420;morning=420;monitor=$false;hotkey=$false'), 'Assistant must default to disabled');
  const deep=body.slice(body.indexOf('$deep.Add_Click('),body.indexOf('$pendingPoll.Add_Tick('));
  const request=deep.indexOf("StartAssistRequest 'gpt-4.1-mini'");
  check(deep.indexOf("$preview.ShowDialog($panel) -ne 'OK'")>=0 && request>deep.indexOf('$preview.ShowDialog(') &&
        (body.match(/StartAssistRequest [^\n]*\$true/g)||[]).length===1, 'Require an explicit per-request cloud preview');
  check(deep.includes('PublicDigestMetrics @(') && deep.includes('Select-Object day,completed,pending,focusSeconds,minutes,productive,leisure') &&
        !/GetCleanReview|ReadReviewRows|valuableNotes|triggers/.test(deep), 'Deep review accepts aggregates only');
  const tick=body.slice(body.indexOf('function CheckAssistTick{'),body.indexOf('function ShowAssist('));
  check(tick.includes('if(!$cfg.enabled') && tick.indexOf('if(!$candidate){return}')>=0 &&
        tick.indexOf('StartAssistRequest')>tick.indexOf('if(!$candidate){return}') &&
        tick.includes('message.actions) $false'), 'Only gated local suggestions may use the timer');
  const parse=body.slice(body.indexOf('function ParseReviewCommand('),body.indexOf('function ProposePlanChange('));
  const propose=body.slice(body.indexOf('function ProposePlanChange('),body.indexOf('function DecidePlanChange('));
  const surface=rawSources['ReviewSurface.java']||'';
  const proposeAndroid=surface.slice(surface.indexOf('static void propose('),surface.indexOf('static void pending('));
  check(parse.includes("command='reschedule'") && !/WriteRecords|SaveDayDraft|SaveAssist|StartAssistRequest/.test(parse),
        'Previewing local commands must not write data or request a model');
  check(propose.includes("SaveAssist 'ai_action_queue'") && !/WriteRecords|SaveDayDraft/.test(propose) &&
        proposeAndroid.includes('ReviewBackup.queue(') && !/applyPlan|Alarms\.db/.test(proposeAndroid),
        'Plan proposals must stay in the approval queue');
  const moveAndroid=(rawSources['Toolbox.java']||'').match(/Matcher move=java\.util\.regex\.Pattern\.compile\("([^"]+)"/)?.[1];
  const moveWindows=parse.match(/\$term -match '([^']+)'/)?.[1];
  check(moveAndroid && moveWindows===moveAndroid, 'Schedule command syntax must match across clients');
  if(moveAndroid){
    const move=new RegExp(moveAndroid);
    for(const [input,title,date] of [['把阅读改到明天','阅读','明天'],['将读书笔记顺延到今天','读书笔记','今天'],['周报改期到明天','周报','明天']]){
      const result=move.exec(input);
      check(result?.[1]===title && result?.[2]===date, 'Unexpected schedule command capture');
    }
    check(!move.test('阅读改到明天并完成') && !move.test('改到今天'), 'Reject partial commands');
  }
  check(/<receiver android:name="\.AssistReceiver" android:exported="false"/.test(manifest), 'Never export assistant receiver');
  check(!/Alarms\.db|saveExperience|saveSession|phoneRecord|\.editTask/.test(cleanSources['DigestMemory.java']||''), 'Digest generation must not write to original journals or tasks');
  check(/\$f\.TopMost=\$true/.test(body), 'Grow.cmd ShowReminder must keep TopMost=$true');
  check(/\$ok\.Enabled=\$false/.test(body), 'Grow.cmd ShowReminder must keep 2-second button disable guard');
  check(/\.corrupt-/.test(body) && /\.bak/.test(body), 'Grow.cmd must preserve .bak recovery and .corrupt-* preservation');
  check(/grow-personal-backup-v1/.test(body), 'Grow.cmd must preserve grow-personal-backup-v1 schema');
  check(!/\$PID\s*=/i.test(body), 'Grow.cmd must never assign to read-only PowerShell automatic variable $PID');
  check(!/hasDeadline\s*-eq\s*\$false/i.test(body), 'Grow.cmd must check ($it.hasDeadline -is [bool]) instead of -eq $false');
  check(!/!\[bool\]\$it\.hasDeadline/i.test(body), 'Grow.cmd must check ($it.hasDeadline -is [bool]) instead of ![bool] coercion');
}

if (failures.length > 0) {
  console.error(`VERIFY_REPO_FAIL (${failures.length} issue(s)):`);
  for (const f of failures) console.error('  - ' + f);
  process.exit(1);
}
console.log(`VERIFY_REPO_PASS java=${javaFiles.length} checks=all_ok`);
