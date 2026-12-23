# Executable PowerShell 5.1 unit & contract tests for Grow.cmd (sandbox-safe, zero Task Scheduler side effects).
$ErrorActionPreference = 'Stop'
$cmdPath = Join-Path $PSScriptRoot '..\windows\Grow.cmd'
$cmdPath = (Resolve-Path -LiteralPath $cmdPath).Path
$raw = [IO.File]::ReadAllText($cmdPath, [Text.Encoding]::UTF8)

# 1. Verify CRLF batch header and LF PS1 body + PowerShell 5.1 AST parse
$marker = '#--GROW-PS--'
$idx = $raw.LastIndexOf($marker)
if ($idx -lt 1) { throw 'Missing #--GROW-PS-- marker' }
$hdr = $raw.Substring(0, $idx + $marker.Length)
$psBody = $raw.Substring($idx + $marker.Length)
if ($psBody.StartsWith("`r`n")) { $psBody = $psBody.Substring(2) }
elseif ($psBody.StartsWith("`n")) { $psBody = $psBody.Substring(1) }
$hdrLines = $hdr -split "`n"
for ($i = 0; $i -lt $hdrLines.Count - 1; $i++) {
  if (!$hdrLines[$i].EndsWith("`r")) { throw "Header line $($i+1) missing CRLF" }
}
if ($psBody.Contains("`r")) { throw 'PowerShell body contains CR characters' }

$parseErrs = $null
$tokens = $null
[void][System.Management.Automation.Language.Parser]::ParseInput($psBody, [ref]$tokens, [ref]$parseErrs)
if ($parseErrs -and $parseErrs.Count -gt 0) {
  throw "PS5.1 parse error: $($parseErrs[0].Message) at line $($parseErrs[0].Extent.StartLineNumber)"
}

# 2. Verify Chinese + Space path bootstrap & UTF-8 BOM extraction (without launching WinForms GUI)
$tmpRoot = Join-Path $env:TEMP ('grow_unit_' + [guid]::NewGuid().ToString('N').Substring(0,8))
$cnDir = Join-Path $tmpRoot '向内生长 空格测试'
$localDir = Join-Path $tmpRoot '用户 空间 Local'
New-Item -ItemType Directory -Path $cnDir -Force | Out-Null
New-Item -ItemType Directory -Path $localDir -Force | Out-Null
try {
  $copiedCmd = Join-Path $cnDir 'Grow.cmd'
  Copy-Item -LiteralPath $cmdPath -Destination $copiedCmd -Force
  $extractDir = Join-Path $localDir 'GrowPersonal'
  New-Item -ItemType Directory -Path $extractDir -Force | Out-Null
  $extractedPs = Join-Path $extractDir 'Grow.ps1'

  # Mirror Grow.cmd lines 4-5 extraction logic directly
  $text = [IO.File]::ReadAllText($copiedCmd, [Text.Encoding]::UTF8)
  [IO.File]::WriteAllText($extractedPs, $text.Substring($text.LastIndexOf($marker) + $marker.Length), [Text.UTF8Encoding]::new($true))
  $bytes = [IO.File]::ReadAllBytes($extractedPs)
  if (!($bytes.Length -gt 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)) {
    throw 'Extracted Grow.ps1 missing UTF-8 BOM'
  }

  # 3. Extract pure store/theme/backup functions from Grow.ps1 up to "# Topmost reminder window."
  $shellIdx = $psBody.IndexOf('# Topmost reminder window.')
  if ($shellIdx -lt 1) { throw 'Could not locate pure-library boundary in Grow.cmd' }
  $libCode = $psBody.Substring(0, $shellIdx)
  $fnStart = $libCode.IndexOf('function Hex')
  if ($fnStart -lt 1) { throw 'Could not locate function Hex definition' }
  $pureLib = $libCode.Substring($fnStart)

  $testHarness = @"
Add-Type -AssemblyName System.Drawing
`$dir = '$($extractDir.Replace("'","''"))'
`$db = Join-Path `$dir 'tasks.json'
`$expDb = Join-Path `$dir 'experiences.json'
`$poolDb = Join-Path `$dir 'pool.json'
`$setDb = Join-Path `$dir 'settings.json'
`$attDir = Join-Path `$dir 'attachments'
`$logFile = Join-Path `$dir 'notify.log'
New-Item -ItemType Directory -Path `$attDir -Force | Out-Null
$pureLib
`$draftA=JournalDraftPath '../正文'
`$draftB=JournalDraftPath ''
if([IO.Path]::GetDirectoryName(`$draftA) -ne `$dir -or `$draftA -eq `$draftB){throw 'Unsafe draft key'}
`$preserved='  第一段'+[Environment]::NewLine+[Environment]::NewLine+'第二段  '+[Environment]::NewLine
`$sections=@(JournalSections `$preserved)
if(`$sections.Count -ne 2 -or `$sections[1].offset -ne `$preserved.IndexOf('第二') -or `$sections[1].number -ne 2){throw 'Paragraph navigation drift'}
`$draftObj=[pscustomobject]@{version=1;title='A';body=`$preserved;photos=@('held.png');cursor=2}
WriteJournalDraft `$draftA `$draftObj
`$draftObj.title='B';`$draftObj.photos=@()
WriteJournalDraft `$draftB `$draftObj
`$draftObj.cursor=11;WriteJournalDraft `$draftB `$draftObj
if((ReadJournalDraft `$draftA).title -ne 'A' -or (ReadJournalDraft `$draftB).cursor -ne 11 -or [IO.File]::Exists("`$draftB.bak")){throw 'Draft state leak'}
`$held=Join-Path `$attDir 'held.png'
[IO.File]::WriteAllText(`$held,'demo')
CleanupUnusedPhotos @()
if(![IO.File]::Exists(`$held)){throw 'Lost draft photo'}
[IO.File]::WriteAllText(`$draftA,'bad')
CleanupUnusedPhotos @()
if(![IO.File]::Exists(`$held)){throw 'Pruned with broken draft'}
[IO.File]::Delete(`$draftA);[IO.File]::Delete(`$draftB)
CleanupUnusedPhotos @()
if([IO.File]::Exists(`$held)){throw 'Unreferenced photo retained'}
Write-Host 'JOURNAL_DRAFT_OK'
`$demo = @(
 [pscustomobject]@{id='a';title='work';focused=`$true;end='90';done=`$false;leads=@(15)},
 [pscustomobject]@{id='b';title='later';focused=`$false;end='40';done=`$false;leads=@(5)},
 [pscustomobject]@{id='c';title='done';focused=`$false;end='20';done=`$true;leads=@()}
)
`$queue = @(QuickTaskRows `$demo ' call ' `$true)
`$queue = @(QuickTaskRows `$queue 'email' `$false)
`$ordered = @(OrderedTasks `$queue)
if ((`$ordered.title -join ',') -cne 'work,call,later,email,done' -or `$demo[0].PSObject.Properties['sortOrder']) { throw 'Unexpected task order or input mutation' }
if ((HasTaskDeadline `$ordered[1]) -or `$ordered[1].leads.Count -or `$ordered[0].leads[0] -ne 15) { throw 'Quick capture changed reminders' }
`$ordered[2]|Add-Member -NotePropertyName plannedDate -NotePropertyValue '2026-12-13'
`$planned = @(QuickTaskRows `$ordered 'new' `$true '2026-12-13')
if ((`$planned.title -join ',') -cne 'work,call,later,new,email,done' -or `$planned[3].plannedDate -ne '2026-12-13') {throw 'Quick capture escaped today filter'}
`$sample = @([pscustomobject]@{id='p';focused=`$true;title='Pinned';sortOrder=0},
 [pscustomobject]@{id='a';title='Read';sortOrder=1;leads=@(10)},
 [pscustomobject]@{id='b';title='Run';sortOrder=2;note='outside'},
 [pscustomobject]@{id='c';title='Talk';sortOrder=3;subtasks=@([pscustomobject]@{t='read notes'})},
 [pscustomobject]@{id='d';done=`$true;title='Read more'})
`$matchesFound=@(`$sample|Where-Object {MatchesTask `$_ 'READ'})
if((`$matchesFound.id -join '') -ne 'acd' -or !(MatchesTask `$sample[2] 'outside') -or (MatchesTask `$sample[1] 'R*')){throw 'Literal task filter'}
`$moved=@(MoveVisibleTask `$sample `$matchesFound 'c' -1)
if((`$moved.id -join '') -ne 'pcbad' -or `$moved[3].leads[0] -ne 10 -or `$sample[1].sortOrder -ne 1){throw 'Filtered move changed hidden tasks'}
if(@(MoveVisibleTask `$sample `$sample 'p' 1).Count -ne 0){throw 'Moved pinned item'}
`$chain=`$sample+@([pscustomobject]@{id='e';title='Read last';sortOrder=4})
`$visible=@(OrderedTasks `$chain|Where-Object {`$_.id -ne 'b'})
`$dragged=@(MoveVisibleTask `$chain `$visible 'a' 0 'e')
if((`$dragged.id -join '') -ne 'pcbead' -or `$dragged[4].leads[0] -ne 10){throw 'Multi-row drag changed order or reminders'}
if(@(MoveVisibleTask `$dragged `$visible 'a' 0 'c').Count){throw 'Stale drag applied'}
foreach(`$bad in @('p','b','a','d','missing')){
 if(@(MoveVisibleTask `$chain `$visible 'a' 0 `$bad).Count){throw 'Invalid drop allowed'}
}
`$restored=@(MoveVisibleTask `$dragged @(`$dragged|Where-Object {`$_.id -ne 'b'}) 'a' 0 'c')
if((`$restored.id -join '') -ne 'pabced' -or `$sample[1].sortOrder -ne 1){throw 'Reverse drag mutated input'}
Write-Host 'DRAG_UNIT_OK'
`$oldSteps=@([pscustomobject]@{t='A';d=`$true},[pscustomobject]@{title='A';done=`$false},[pscustomobject]@{t='a';d=`$true})
`$changedSteps=@(StepsFromText `$oldSteps (@('a',' A ','','new','A') -join [Environment]::NewLine))
if(`$changedSteps.Count -ne 4 -or !`$changedSteps[0].d -or !`$changedSteps[1].d -or `$changedSteps[2].d -or `$changedSteps[3].done){throw 'Step identity or duplicate order lost'}
`$rejected=`$false
try{[void](StepsFromText @() ((1..21) -join [Environment]::NewLine))}catch{`$rejected=`$true}
if(!`$rejected){throw 'Steps silently truncated'}
`$same=[pscustomobject]@{id='held';plannedDate='2030-04-12';title=' 完成 ';done=`$true;end='100';leads=@(10);note='必须保留'}
WriteRecords @(`$same)
`$lines=@(' 读书 ','读书','  ','完成',('a'*101),'写作')
if((AddPlanTasks '2030-04-12' `$lines) -ne 2){throw 'Wrong new plan task count'}
`$afterPlan=@(Records)
if((`$afterPlan.title -join ',') -cne '读书,写作, 完成 ' -or `$afterPlan[2].note -cne '必须保留' -or `$afterPlan[2].leads[0] -ne 10){throw 'Order, duplicate or finished task changed'}
if(`$afterPlan[0].plannedDate -ne '2030-04-12' -or (HasTaskDeadline `$afterPlan[0]) -or `$afterPlan[0].leads.Count){throw 'Unexpected deadline or day'}
`$planSnapshot=[IO.File]::ReadAllText(`$db)
if((AddPlanTasks '2030-04-12' `$lines) -ne 0 -or [IO.File]::ReadAllText(`$db) -cne `$planSnapshot){throw 'Duplicate plan conversion rewrote tasks'}
if((AddPlanTasks '2030-04-13' @('读书')) -ne 1){throw 'Same title on another day missing'}
if(@(Records).Count -ne 4){throw 'Plan task persistence failed'}
WriteRecords @()
`$stepped=[pscustomobject]@{id='plan';title='work';end='100';leads=@(10);plannedDate='2030-04-12';done=`$false;subtasks=`$oldSteps}
WriteRecords @(`$stepped)
`$summary=StepSummary `$stepped
if(`$summary.total -ne 3 -or `$summary.done -ne 2 -or `$summary.next -ne 1){throw 'Step summary'}
`$afterStep=SetTaskStep `$stepped 1 `$true
if(!(MatchesTask `$afterStep 'A') -or `$afterStep.done -or !`$afterStep.subtasks[1].done -or `$afterStep.end -ne '100' -or `$afterStep.leads[0] -ne 10 -or `$afterStep.plannedDate -ne '2030-04-12'){throw 'Progress changed parent'}
`$rejected=`$false
try{[void](SetTaskStep `$stepped 0 `$false)}catch{`$rejected=`$true}
if(!`$rejected){throw 'Stale checklist overwrote progress'}
[void](SetTaskStep `$afterStep 1 `$false)
`$afterUndo=@(Records)[0]
if(`$afterUndo.subtasks[1].done -or !`$afterUndo.subtasks[0].d){throw 'Undo changed the wrong step'}
`$partial=SetTaskStep `$afterUndo 2 `$false
if(!`$partial.subtasks[0].d -or `$partial.subtasks[1].done -or `$partial.subtasks[2].d){throw 'Reopened wrong step'}
`$jump=SetTaskStep `$partial 2 `$true
if((StepSummary `$jump).next -ne 1 -or `$jump.subtasks[1].done -or !`$jump.subtasks[2].d){throw 'Nonsequential progress'}
`$jump.done=`$true
WriteRecords @(`$jump)
`$rejected=`$false
try{[void](SetTaskStep `$jump 2 `$false)}catch{`$rejected=`$true}
if(!`$rejected){throw 'Completed task changed'}
WriteRecords @()
Write-Host 'STEP_UNIT_OK'
if((NextPlanDay '2028-02-28') -ne '2028-02-29' -or (NextPlanDay '2030-12-31') -ne '2031-01-01'){throw 'Day rollover'}
`$localDay=TodayKey
`$tomorrow=NextPlanDay `$localDay
`$pair=@([pscustomobject]@{id='aa';title='read';done=`$false;end='120';leads=@(20);plannedDate=`$localDay},[pscustomobject]@{id='bb';title='read';done=`$false;end='100';leads=@();plannedDate=`$tomorrow})
WriteRecords `$pair
`$planDraft=@{aa=`$tomorrow;bb=`$localDay}
if((SaveDayDraft `$localDay `$pair `$planDraft) -ne 2){throw 'Plan batch count'}
`$actual=@(Records)
if(`$actual[0].plannedDate -ne `$tomorrow -or `$actual[0].leads[0] -ne 20 -or `$actual[0].end -ne '120' -or `$actual[1].plannedDate -ne `$localDay){throw 'Moving work changed reminder'}
`$before=[IO.File]::ReadAllText(`$db)
`$rejected=`$false
try{[void](SaveDayDraft `$localDay @(`$actual[0],`$pair[1]) @{aa='';bb=''})}catch{`$rejected=`$true}
if(!`$rejected -or [IO.File]::ReadAllText(`$db) -cne `$before){throw 'Partial stale plan write'}
`$rejected=`$false
try{[void](SaveDayDraft `$tomorrow `$actual @{aa=''})}catch{`$rejected=`$true}
if(!`$rejected -or [IO.File]::ReadAllText(`$db) -cne `$before){throw 'Stale day applied'}
[void](SaveDayDraft `$localDay `$actual @{aa=''})
if(@(Records)[0].plannedDate -or @(Records)[1].plannedDate -ne `$localDay){throw 'Planner cleared hidden task'}
WriteRecords @()
Write-Host 'PLANNER_OK'
`$summary = PlanSummary @(
 [pscustomobject]@{plannedDate='2026-12-13';focusMins=20},
 [pscustomobject]@{plannedDate='2026-12-13'},
 [pscustomobject]@{plannedDate='2026-12-13';done=`$true},
 [pscustomobject]@{plannedDate='2026-12-12';focusMins=300}
) '2026-12-13'
if (`$summary.left -ne 2 -or `$summary.done -ne 1 -or `$summary.minutes -ne 45) { throw 'Day plan scope' }
`$tracks = @(FindFocusTracks '$($cmdPath.Replace("'","''"))')
if (`$tracks.Count -ne 8 -or `$tracks[0].path -eq `$tracks[1].path) { throw 'Missing bundled music' }
foreach (`$track in `$tracks) {
  if ((Get-Item -LiteralPath `$track.path).Length -lt 1000000) { throw 'Truncated audio' }
}
`$player = [pscustomobject]@{ history = '' }
`$player | Add-Member ScriptMethod Play { `$this.history += 'play ' }
`$player | Add-Member ScriptMethod Pause { `$this.history += 'pause ' }
`$player | Add-Member ScriptMethod Stop { `$this.history += 'stop ' }
SyncFocusPlayback `$player `$true `$false
SyncFocusPlayback `$player `$false `$false
SyncFocusPlayback `$player `$true `$false
SyncFocusPlayback `$player `$false `$true
if (`$player.history -ne 'play pause play stop ') { throw 'Music did not follow the timer' }
# Task urgency and journal excerpts are shared with the WinForms views.
`$now = [datetime]::new(2026,12,13,10,0,0)
if ((Countdown (`$now.AddMinutes(100)) `$now) -ne '1 小时 40 分后') { throw 'Countdown rounded hours up' }
if ((Countdown (`$now.AddMinutes(-100)) `$now) -ne '已过 1 小时') { throw 'Elapsed hours rounded up' }
`$sampleTask = [pscustomobject]@{end=`$now.Ticks;done=`$false;leads=@();hasDeadline=`$false}
if (IsTaskOverdue `$sampleTask `$now.Ticks) { throw 'Untimed task counted as overdue' }
`$sampleTask.hasDeadline=`$true
if (!(IsTaskOverdue `$sampleTask `$now.Ticks)) { throw 'Deadline without a reminder was missed' }
`$sampleTask.done=`$true
if (IsTaskOverdue `$sampleTask `$now.Ticks) { throw 'Completed task counted as overdue' }
`$story = "下过雨``n天亮了" + ('风' * 50000)
`$preview = JournalPreview ([pscustomobject]@{title=(JournalHeading `$story);body=`$story})
if (`$preview.title -ne '下过雨' -or !`$preview.excerpt.StartsWith('天亮了') -or `$preview.excerpt.Length -gt 320) { throw 'Journal preview lost line boundaries or repeated heading' }
# Test A: 3 Oriental paper themes
foreach (`$k in @('xuan','linen','night')) {
  SetPalette `$k
  if (`$script:themeKey -ne `$k) { throw "Theme switch failed for `$k" }
}
# Test B: Corrupt tasks.json recovery from .bak + .corrupt-* preservation
`$goodTask = @([pscustomobject]@{id='t1';title='恢复验证';plannedDate='2026-12-13';topic='行动';slot='day';focused=`$false;note='';end=([DateTime]::UtcNow.AddHours(2).Ticks.ToString());leads=@(10);done=`$false})
WriteRecords `$goodTask
WriteRecords `$goodTask
[IO.File]::WriteAllText(`$db, '{BROKEN_JSON', [Text.UTF8Encoding]::new(`$false))
`$rec = @(Records)
if (`$rec.Count -ne 1 -or `$rec[0].id -ne 't1') { throw 'Failed to recover from tasks.json.bak' }
`$corruptFiles = @(Get-ChildItem -LiteralPath `$dir -Filter 'tasks.json.corrupt-*')
if (`$corruptFiles.Count -lt 1) { throw 'Missing .corrupt-* preservation file' }

# Test C: InspectBackupFile rejects corrupt JSON without mutating existing tasks
`$badBk = Join-Path `$dir 'bad.json'
[IO.File]::WriteAllText(`$badBk, '{not json', [Text.UTF8Encoding]::new(`$false))
`$blocked = `$false
try { InspectBackupFile `$badBk } catch { `$blocked = `$true }
if (!`$blocked) { throw 'Corrupt backup JSON was not rejected' }

# Test D: InspectBackupFile parses legacy web deadline.{endAt,leads} + deduplicates existing task
`$futureMs = [long]([DateTimeOffset]::UtcNow.AddHours(3).ToUnixTimeMilliseconds())
`$bkObj = [pscustomobject]@{
  schema = 'grow-personal-backup-v1'
  tasks = @(
    [pscustomobject]@{ id='t1'; title='恢复验证'; endMs=`$futureMs; leads=@(10) },
    [pscustomobject]@{ id='w1'; title='旧网页任务'; deadline=[pscustomobject]@{ endAt=`$futureMs; leads=@(30,10) } }
  )
  experiences = @([pscustomobject]@{ id='e1'; date='2026-12-05'; range='10:00-10:30'; topic='觉察'; mood='平和'; title='测试'; body=`$preserved; photos=@() })
  pool = @()
  sessions = @([pscustomobject]@{ id='s1'; taskId='w1'; durationSec=1500 })
}
`$goodBk = Join-Path `$dir 'good.json'
[IO.File]::WriteAllText(`$goodBk, (ConvertTo-Json -InputObject `$bkObj -Depth 6), [Text.UTF8Encoding]::new(`$false))
`$plan = InspectBackupFile `$goodBk
if (`$plan.skipTasks -ne 1) { throw "Expected skipTasks=1 got `$(`$plan.skipTasks)" }
if (`$plan.newTasks.Count -ne 1 -or `$plan.newTasks[0].id -ne 'w1') { throw 'Legacy web task not parsed' }
if (`$plan.newTasks[0].leads.Count -ne 2) { throw 'Legacy web leads count mismatch' }
if (`$plan.newExps.Count -ne 1 -or `$plan.newExps[0].body -cne `$preserved) { throw 'Experience whitespace lost' }

# Test E: Android v0.3 hasDeadline=$false preserves empty leads; omitted/$true/non-boolean falsy default to @(10)
`$hdBkObj = [pscustomobject]@{
  schema = 'grow-personal-backup-v1'
  tasks = @(
    [pscustomobject]@{ id='hd_false_empty'; title='纯专注空提醒'; endMs=`$futureMs; hasDeadline=`$false; leads=@() },
    [pscustomobject]@{ id='hd_false_omit'; title='纯专注省略leads'; endMs=`$futureMs; hasDeadline=`$false },
    [pscustomobject]@{ id='hd_false_with'; title='纯专注带leads'; endMs=`$futureMs; hasDeadline=`$false; leads=@(25) },
    [pscustomobject]@{ id='hd_true_empty'; title='显式开启空提醒'; endMs=`$futureMs; hasDeadline=`$true; leads=@() },
    [pscustomobject]@{ id='hd_omit_empty'; title='旧版省略标志'; endMs=`$futureMs; leads=@() },
    [pscustomobject]@{ id='hd_zero'; title='非布尔零'; endMs=`$futureMs; hasDeadline=0; leads=@() },
    [pscustomobject]@{ id='hd_str'; title='非布尔字符串'; endMs=`$futureMs; hasDeadline='false'; leads=@() }
  )
  experiences = @()
  pool = @()
}
`$hdBk = Join-Path `$dir 'hd.json'
[IO.File]::WriteAllText(`$hdBk, (ConvertTo-Json -InputObject `$hdBkObj -Depth 6), [Text.UTF8Encoding]::new(`$false))
`$hdPlan = InspectBackupFile `$hdBk
function GetById(`$arr, `$id) { `$arr | Where-Object { `$_.id -eq `$id } | Select-Object -First 1 }
foreach (`$id0 in @('hd_false_empty','hd_false_omit')) {
  `$t = GetById `$hdPlan.newTasks `$id0
  if (`$null -eq `$t -or `$null -eq `$t.leads -or @(`$t.leads).Count -ne 0) { throw "Expected empty leads for `$id0" }
}
`$tWith = GetById `$hdPlan.newTasks 'hd_false_with'
if (`$null -eq `$tWith -or `$null -eq `$tWith.leads -or @(`$tWith.leads).Count -ne 1 -or @(`$tWith.leads)[0] -ne 25) { throw 'Expected leads=@(25) for hd_false_with' }
foreach (`$id10 in @('hd_true_empty','hd_omit_empty','hd_zero','hd_str')) {
  `$t = GetById `$hdPlan.newTasks `$id10
  if (`$null -eq `$t -or `$null -eq `$t.leads -or @(`$t.leads).Count -ne 1 -or @(`$t.leads)[0] -ne 10) { throw "Expected default @(10) for `$id10" }
}
# Round-trip WriteRecords -> Records with empty leads preserved as non-null empty array
WriteRecords (@(Records) + @(GetById `$hdPlan.newTasks 'hd_false_empty'))
`$rt = GetById @(Records) 'hd_false_empty'
if (`$null -eq `$rt -or `$null -eq `$rt.leads -or @(`$rt.leads).Count -ne 0) { throw 'Empty leads lost across WriteRecords/Records round-trip' }
# Explicit zero reminders survives desktop import, storage and backup export.
`$zeroItems = @(
  [pscustomobject]@{id='csv_due';plannedDate='2030-02-14';title='有截止无提醒';endMs=`$futureMs;hasDeadline=`$true;reminderCount=0;leads=@()},
  [pscustomobject]@{id='csv_none';title='普通任务';endMs=`$futureMs;hasDeadline=`$false;reminderCount=0;leads=@()}
)
`$zeroFile = Join-Path `$dir 'explicit-zero.json'
[IO.File]::WriteAllText(`$zeroFile, (ConvertTo-Json -InputObject @{tasks=`$zeroItems} -Depth 6))
`$zeroPlan = InspectBackupFile `$zeroFile
if (`$zeroPlan.newTasks.Count -ne 2) {throw 'Expected both zero-reminder tasks'}
WriteRecords (@(Records) + @(`$zeroPlan.newTasks))
`$outFile = Join-Path `$dir 'explicit-roundtrip.json'
[void](ExportBackupToFile `$outFile)
`$round = (Get-Content -LiteralPath `$outFile -Encoding UTF8 -Raw | ConvertFrom-Json).tasks
if ((GetById `$round 'csv_due').plannedDate -ne '2030-02-14') {throw 'Backup lost planned date'}
foreach (`$item in `$zeroItems) {
  `$out = GetById `$round `$item.id
  if (`$null -eq `$out -or `$out.hasDeadline -ne `$item.hasDeadline -or `$out.reminderCount -ne 0 -or @(`$out.leads).Count -ne 0) {
    throw 'Deadline or explicit zero reminder count changed during Windows round trip'
  }
}
# Restore a truncated primary task store, including a valid empty backup.
WriteRecords @()
[IO.File]::WriteAllText(`$db + '.bak', '[]')
[IO.File]::WriteAllText(`$db, '')
if (@(Records).Count -ne 0 -or [IO.File]::ReadAllText(`$db) -ne '[]') {throw 'Truncated store was not recovered'}

# Restore Android task metadata through disk, then re-export over an existing backup.
`$sample = @{id='habit';title='读书';endMs=1735689600000L;focusMins=35;isHabit=`$true;habitGoalMins=90;scene=2;setId='reading';createdAt=1730000000000L;subtasks=@(@{title='摘录';done=`$true})}
[IO.File]::WriteAllText(`$goodBk,(ConvertTo-Json @{tasks=@(`$sample)} -Depth 7))
`$restore = InspectBackupFile `$goodBk
[void](CommitBackupImport `$restore)
[void](ExportBackupToFile `$outFile)
`$round = (Get-Content -Raw -Encoding UTF8 -LiteralPath `$outFile | ConvertFrom-Json).tasks[0]
foreach (`$key in @('id','title','endMs','focusMins','isHabit','habitGoalMins','scene','setId','createdAt')){
  if (`$round.`$key -ne `$sample.`$key){throw "Android backup field lost: `$key"}
}
if (`$round.subtasks.Count -ne 1 -or `$round.subtasks[0].title -ne '摘录' -or !`$round.subtasks[0].done){throw 'Subtasks lost on restore'}
`$before=[IO.File]::ReadAllText(`$outFile)
`$lock=[IO.File]::Open(`$outFile,'Open','Read','Read')
`$blocked=`$false
try {[void](ExportBackupToFile `$outFile)} catch {`$blocked=`$true} finally {`$lock.Close()}
if (!`$blocked -or [IO.File]::ReadAllText(`$outFile) -cne `$before){throw 'Failed export changed the existing backup'}
# A failed write must not leave scheduled reminders for tasks that never reached disk.
`$script:scheduled = 0
function Plan(`$record) { `$script:scheduled++ }
`$pending = InspectBackupFile `$zeroFile
`$pending.newTasks[0].leads = @(10)
`$lock = [IO.File]::Open(`$db,'Open','Read','Read')
`$blocked = `$false
try { [void](CommitBackupImport `$pending) } catch { `$blocked = `$true } finally { `$lock.Close() }
if (!`$blocked -or `$script:scheduled -ne 0 -or @(Records).Count -ne 1) { throw 'Failed import created a reminder or changed tasks' }
# Use the Android system picker's output from this same build in the cross-client job.
# PowerShell 5.1 produces a single Object[] for a JSON array. Each stored entry must be enumerated.
`$journals = @(
  [pscustomobject]@{id='entry-a';body="line one``nline two";date='2026-12-01';range='10:00-11:00';photos=@()},
  [pscustomobject]@{id='entry-b';mood='欣喜';body='another note';date='2026-12-02';range='08:00-09:00';photos=@()}
)
WriteExperiences `$journals
`$loaded = @(LoadExperiences)
if (`$loaded.Count -ne 2 -or `$loaded[0].body -cne `$journals[0].body -or `$loaded[1].id -ne 'entry-b') { throw 'Journal array lost row boundaries' }
`$journalFile = Join-Path `$dir 'journals-backup.json'
ExportBackupToFile `$journalFile | Out-Null
`$duplicateCheck = InspectBackupFile `$journalFile
if (`$duplicateCheck.newExps.Count -or `$duplicateCheck.skipExps -ne 2) { throw 'Repeated journal import must skip both rows' }
WriteExperiences @()
[IO.File]::WriteAllText(`$expDb, '[bad')
if (@(LoadExperiences).Count -ne 2) { throw 'Backup journal array lost row boundaries' }
WriteExperiences @()
if (@(LoadExperiences).Count -ne 0) { throw 'Expected an empty journal' }
`$restoreCheck = InspectBackupFile `$journalFile
if (`$restoreCheck.newExps.Count -ne 2 -or `$restoreCheck.newExps[0].mood -cne '' -or `$restoreCheck.newExps[1].mood -cne '欣喜') {
  throw 'Backup changed a blank or selected mood'
}
if (`$env:GROW_ANDROID_BACKUP) {
  WriteRecords @()
  `$source = Get-Content -LiteralPath `$env:GROW_ANDROID_BACKUP -Raw -Encoding UTF8 | ConvertFrom-Json
  `$pair = @(`$source.tasks | Where-Object { `$_.title -eq '阅读导入测试' } | Sort-Object endMs)
  if (`$pair.Count -ne 2 -or (`$pair[1].endMs - `$pair[0].endMs) -ne 86400000L) { throw 'Expected two distinct reading deadlines' }
  if ((`$pair[0].leads -join ',') -ne '2,1' -or `$pair[1].reminderCount -ne 0) { throw 'Bad Android reminder fixture' }
  `$preview = InspectBackupFile `$env:GROW_ANDROID_BACKUP
  if (`$preview.newTasks.Count -ne `$source.tasks.Count -or `$preview.skipTasks -ne 0) { throw 'First preview lost Android tasks' }
  [void](CommitBackupImport `$preview)
  `$stored = @(Records)
  if (`$stored.Count -ne `$source.tasks.Count) { throw 'Wrong number of saved tasks' }
  [void](ExportBackupToFile `$outFile)
  `$export = Get-Content -Raw -Encoding UTF8 -LiteralPath `$outFile | ConvertFrom-Json
  foreach (`$item in `$source.tasks) {
    `$saved = GetById `$stored `$item.id
    `$out = GetById `$export.tasks `$item.id
    if (`$null -eq `$saved -or `$null -eq `$out -or (TicksToEpochMs ([long]`$saved.end)) -ne `$item.endMs -or `$out.endMs -ne `$item.endMs) {
      throw "Deadline changed for `$(`$item.id)"
    }
    `$expected = (`$item.leads | Sort-Object) -join ','
    foreach (`$record in @(`$saved,`$out)) {
      if (`$record.title -cne `$item.title -or `$record.hasDeadline -ne `$item.hasDeadline -or
          `$null -eq `$record.leads -or ((`$record.leads | Sort-Object) -join ',') -ne `$expected) {
        throw "Task or reminders changed for `$(`$item.id)"
      }
    }
    if (`$out.reminderCount -ne `$item.reminderCount) { throw 'Reminder count changed' }
  }
  `$photo = @(`$source.photoData.PSObject.Properties | Where-Object { `$_.Value -eq 'YWJj' })
  if (`$photo.Count -ne 1 -or `$export.photoData.PSObject.Properties[`$photo[0].Name].Value -ne 'YWJj') { throw 'Attachment contents changed' }
  if (`$source.experiences.Count -ne `$export.experiences.Count) { throw 'Journal count changed' }
  foreach (`$entry in `$source.experiences) {
    `$savedNote = GetById `$export.experiences `$entry.id
    if (`$savedNote.body -cne `$entry.body -or [string]`$savedNote.mood -cne [string]`$entry.mood) { throw 'Journal text changed' }
  }
  `$days = @(`$export.dailyPlans | Where-Object { `$_.date -eq '2039-06-05' })
  if (`$days.Count -ne 1 -or `$days[0].intention -cne '带书' -or `$days[0].reflection -cne '已完成') { throw 'Android daily plan changed' }
  `$midnight = `$days[0].blocks[0]
  if (`$midnight.end -ne '24:00' -or `$midnight.goalId -ne 'g-second' -or (GetById `$export.tasks `$midnight.taskId).goalId -ne 'g-second') { throw 'Android plan links or midnight changed' }
  foreach (`$gid in @('g-first','g-second')) {
    `$goal = GetById `$export.longGoals `$gid
    if (`$goal.title -cne '阅读' -or !`$goal.milestones[0].d) { throw 'Android same-title goals changed' }
  }
  Write-Host 'ANDROID_PLAN_WINDOWS_PASS midnight=OK goals=2 links=OK'
  `$repeat = InspectBackupFile `$env:GROW_ANDROID_BACKUP
  if(`$source.aiDigests.Count){
    if(`$repeat.reviewImport.skip -ne 3 -or `$export.aiDigests.Count -ne 2 -or `$export.aiActionQueue.Count -ne 1){throw 'Repeated review import changed counts'}
    if(`$export.phoneUsage[0].leisureByHour[23] -ne 11 -or `$export.aiActionQueue[0].status -ne 'pending'){throw 'Usage bin or approval state lost'}
    if((`$export.aiDigests|Where-Object {`$_.period -eq 'day'}).focusSeconds -ne 0 -or (`$export.aiDigests|Where-Object {`$_.period -eq 'week'}).focusSeconds -ne 61){throw 'Mixed daily and weekly summaries'}
  }
  if (`$source.phoneUsage.Count -and (`$repeat.skipUsage -ne 1 -or `$export.phoneUsage[0].productivePct -ne 0 -or `$export.phoneUsage[0].triggers[0] -ne '睡前')) { throw 'Android phone usage changed' }
  if (`$export.workAudit.Count -ne 2 -or `$repeat.newWorkAudit.Count -ne 0 -or `$repeat.skipWorkAudit -ne 2) { throw 'Android work ledger roundtrip failed' }
  if ((GetById `$export.workAudit 'wa-35').note -cne '记录35' -or (GetById `$export.workAudit 'wa-15').weeklyMins -ne 15) { throw 'Android work ledger details changed' }
  if (`$repeat.newPlans.Count -or `$repeat.newGoals.Count) { throw 'Repeated Android plans' }
  if (`$repeat.newTasks.Count -ne 0 -or `$repeat.skipTasks -ne `$stored.Count -or `$repeat.newExps.Count -ne 0) { throw 'Repeat import produced duplicates' }
  [void](CommitBackupImport `$repeat)
  if (@(Records).Count -ne `$stored.Count) { throw 'Repeat import changed task count' }
  WriteWorkAudit @()
  foreach(`$table in @('ai_digests','ai_digest_weeks','ai_action_queue')){SaveAssist `$table @()}
  Write-Host "ANDROID_WINDOWS_PASS tasks=`$(`$stored.Count) same_title=2 repeat_added=0 attachment=OK"
}
Remove-Item -LiteralPath (Join-Path `$dir 'mobile-collections.json') -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (DailyPlansPath),(LongGoalsPath) -ErrorAction SilentlyContinue
`$ErrorActionPreference='Stop'
WriteRecords @()
WriteExperiences @()
WriteDailyPlans @()
if(@(LoadDailyPlans).Count -ne 0){throw 'Empty daily array rejected'}
AddDailyIntention '2030-03-12' '第一条'
if((GetDailyPlan '2030-03-12').focus -cne '第一条'){throw 'Single daily record rejected'}
# The following first-import case needs a missing file, not the empty JSON
# array or the single-row backup from the preceding persistence checks.
Remove-Item -LiteralPath (DailyPlansPath),((DailyPlansPath)+'.bak')
`$port=[pscustomobject]@{
 tasks=@(
  [pscustomobject]@{id='a1';title='读书';hasDeadline=`$false;endMs=0;leads=@();goalId='g2'},
  [pscustomobject]@{id='a2';title='读书';hasDeadline=`$false;endMs=0;leads=@();goalId='g1'},
  [pscustomobject]@{id='a3';title='免提醒';hasDeadline=`$false;endMs=`$futureMs;leads=@(15)}
 )
 experiences=@([pscustomobject]@{id='e7';date='2039-06-05';body='读书笔记';taskId='a2';createdAt=2190000000000L})
 sessions=@([pscustomobject]@{id='s9';durationSec=700;taskId='a1'})
 sets=@([pscustomobject]@{id='set1';title='课业'})
 countdowns=@([pscustomobject]@{id='cd1';title='开学'})
 workAlarms=@([pscustomobject]@{id='w7';title='开工';hour=7;minute=30;enabled=`$false})
 dailyPlans=@([pscustomobject]@{date='2039-06-05';intention='聚焦';reflection='开心';updatedAt=2190000000001L;blocks=@(
  [pscustomobject]@{id='b1';title='计划';startMin=540;endMin=620;goalId='g1';taskId='a1';done=`$false},
  [pscustomobject]@{id='b2';title='整理';startMin=1380;endMin=1440;goalId='g2';done=`$false}
 )})
 longGoals=@(
  [pscustomobject]@{id='g1';title='阅读';horizon='year';why='放松';note='周末';createdAt=2190000000002L;milestones=@([pscustomobject]@{id='m1';t='1章';d=`$true})},
  [pscustomobject]@{id='g2';title='阅读';horizon='week';status='paused'},
  [pscustomobject]@{title='阅读';horizon='month';targetDate='2039-07-01'},
  [pscustomobject]@{title='阅读';horizon='month';targetDate='2039-07-01'}
 )
}
`$f=Join-Path `$dir 'planner.json'
[IO.File]::WriteAllText(`$f,(ConvertTo-Json -InputObject `$port -Depth 9))
`$p=InspectBackupFile `$f
if(`$p.newPlans.Count -ne 1 -or `$p.newTasks.Count -ne 3 -or `$p.newGoals.Count -ne 3 -or `$p.skipGoals -ne 1 -or `$p.mobile.added -ne 4){throw 'Planner preview mismatch'}
if([IO.File]::Exists((DailyPlansPath)) -or [IO.File]::Exists((LongGoalsPath)) -or [IO.File]::Exists((Join-Path `$dir 'mobile-collections.json'))){throw 'Preview wrote planner files'}
`$scheduledBefore=`$script:scheduled
[void](CommitBackupImport `$p)
if(`$script:scheduled -ne `$scheduledBefore){throw 'An undated task registered reminders'}
`$again=InspectBackupFile `$f
if(`$again.mobile.added -or `$again.newPlans.Count -or `$again.newGoals.Count -or `$again.newTasks.Count){throw 'Planner duplicate restore'}
[void](ExportBackupToFile `$f)
`$out=Get-Content -Raw -Encoding UTF8 -LiteralPath `$f|ConvertFrom-Json
if(`$out.tasks.Count -ne 3 -or `$out.tasks[0].endMs -ne 0 -or `$out.tasks[0].goalId -ne 'g2' -or `$out.experiences[0].taskId -ne 'a2' -or `$out.experiences[0].createdAt -ne 2190000000000L){throw 'Lost Android task/journal links'}
if(`$out.workAlarms[0].enabled -or `$out.workAlarms[0].title -cne '开工' -or `$out.sessions[0].durationSec -ne 700 -or `$out.sets[0].title -cne '课业' -or `$out.countdowns[0].id -cne 'cd1'){throw 'Android collections missing'}
if(`$out.dailyPlans[0].blocks[1].end -ne '24:00' -or `$out.dailyPlans[0].blocks[0].goalId -ne 'g1' -or `$out.dailyPlans[0].updatedAt -ne 2190000000001L){throw 'Block round trip'}
`$g=GetById `$out.longGoals 'g1'
if(`$g.why -cne '放松' -or `$g.note -cne '周末' -or `$g.milestones[0].id -ne 'm1' -or !`$g.milestones[0].d -or `$g.progress -ne 100 -or `$g.horizonKey -ne 'year'){throw 'Lost Android goal state'}
`$start=[datetime]::new(2039,6,5,8,30,0)
if(@(FindScheduleConflicts `$start 30 '' @()).Count -ne 0 -or @(FindScheduleConflicts `$start 31 '' @()).Count -ne 1){throw 'Conflict boundaries'}
if(@(FindScheduleConflicts (`$start.AddMinutes(30)) 30 '' @([pscustomobject]@{id='a1';done=`$true})).Count -ne 0){throw 'Completed linked task remained occupied'}
if((FindNextFreeSlot (`$start.AddMinutes(30)) 45 '' @()) -ne `$start.AddMinutes(110)){throw 'Adjacent slot skipped'}
if(`$null -ne (FindNextFreeSlot (`$start.Date.AddHours(22)) 100 '' @() -SameDay)){throw 'Wrong date suggested'}
`$backup=GetDailyPlan '2039-06-05'
`$backup.focus='调整';SaveDailyPlan `$backup
[IO.File]::WriteAllText((DailyPlansPath),'[bad')
if((GetDailyPlan '2039-06-05').focus -ne '聚焦' -or @(Get-ChildItem -LiteralPath `$dir -Filter 'daily-plans.json.corrupt-*').Count -ne 1){throw 'Planner recovery lost records'}
foreach(`$invalid in @(@{day='2039-06-05';line='   '},@{day='2039-02-29';line='不应写入'})){
 `$rejected=`$false
 try{AddDailyIntention `$invalid.day `$invalid.line}catch{`$rejected=`$true}
 if(!`$rejected){throw 'Invalid quick plan accepted'}
}
AddDailyIntention '2039-06-05' '  读书  '
AddDailyIntention '2039-06-05' '整理笔记'
`$expectedPlan=@('聚焦','读书','整理笔记') -join [Environment]::NewLine
`$quickSaved=GetDailyPlan '2039-06-05'
if(`$quickSaved.focus -cne `$expectedPlan -or `$quickSaved.reflection -cne '开心' -or `$quickSaved.blocks.Count -ne 2 -or `$quickSaved.blocks[0].goalId -ne 'g1'){throw 'Quick plan did not preserve daily data'}
`$startFocus=[datetime]::new(2039,6,5,23,58,0)
`$entry=NewFocusEntry ([pscustomobject]@{id='w42';title='整理';topic='生活'}) `$startFocus
SaveFocusEntry `$entry ([timespan]::FromMilliseconds(65999)) 900 (`$startFocus.AddMinutes(3))
SaveFocusEntry `$entry ([timespan]::FromMilliseconds(65999)) 900 (`$startFocus.AddMinutes(3))
`$free=NewFocusEntry `$null (`$startFocus.AddMinutes(4))
SaveFocusEntry `$free ([timespan]::FromSeconds(901)) 900 (`$startFocus.AddMinutes(24))
`$allSaved=ReadMobileCollections
if(`$allSaved.sessions.Count -ne 3 -or (FocusSecondsOn `$allSaved.sessions '2039-06-06') -ne 965 -or `$allSaved.sessions[1].taskId -ne 'w42' -or `$allSaved.sessions[1].hour -ne 0 -or `$allSaved.sessions[1].durationSec -ne 65 -or `$allSaved.sessions[2].taskTitle -ne '自由专注'){throw 'Focus accounting failed'}
`$focusExport=Join-Path `$dir 'focus-export.json'
`$null=ExportBackupToFile `$focusExport
`$focusDoc=[IO.File]::ReadAllText(`$focusExport)|ConvertFrom-Json
if(`$focusDoc.dailyPlans[0].intention -cne `$expectedPlan -or `$focusDoc.dailyPlans[0].focus -cne `$expectedPlan -or `$focusDoc.tasks.Count -ne 3){throw 'Quick plan backup or task isolation failed'}
if(`$focusDoc.sessions.Count -ne 3 -or `$focusDoc.sessions[1].startMs -ne `$entry.startMs -or `$focusDoc.sets[0].title -cne '课业'){throw 'Focus backup did not preserve Android collections'}
`$queue=@([pscustomobject]@{id='1'},[pscustomobject]@{id='2';done=`$true},[pscustomobject]@{id='3'})
if((FollowingTask `$queue '3').id -ne '1' -or (FollowingTask `$queue '1').id -ne '3' -or (FollowingTask @(`$queue[0]) '1')){throw 'Next task did not respect queue'}
Write-Host 'WIN_PLANNER_OK tasks=3 goals=3 collections=4 boundary=ok recovery=ok'
WriteExperiences @()
`$photoFile=Join-Path `$dir 'photo-test.json'
`$collision=Join-Path `$attDir 'same.png'
`$missing=Join-Path `$attDir 'omitted.png'
`$identical=Join-Path `$attDir 'reused.png'
[IO.File]::WriteAllBytes(`$collision,[byte[]](4,5,6))
[IO.File]::WriteAllBytes(`$missing,[byte[]](9))
[IO.File]::WriteAllBytes(`$identical,[byte[]](1,2,3))
`$fixture=[pscustomobject]@{
 experiences=@(
  [pscustomobject]@{id='a';body='第一张';photos=@('same.png','omitted.png','reused.png')},
  [pscustomobject]@{id='b';body='共用照片';photos=@('same.png')}
 )
 photoData=[pscustomobject]@{'same.png'='AQID';'reused.png'='AQID'}
}
[IO.File]::WriteAllText(`$photoFile,(ConvertTo-Json -InputObject `$fixture -Depth 6))
`$preview=InspectBackupFile `$photoFile
`$name=`$preview.newExps[0].photos[0]
`$target=Join-Path `$attDir `$name
if(!`$name -or `$name -eq 'same.png' -or `$preview.newExps[1].photos[0] -ne `$name -or [IO.File]::Exists(`$target)){throw 'Unsafe collision preview'}
if(`$preview.newExps[0].photos.Count -ne 2 -or `$preview.newExps[0].photos[1] -ne 'reused.png' -or `$preview.missingPhotos -ne 1 -or `$preview.summary -notmatch '未包含 1 张'){throw 'Omitted or identical photo linked incorrectly'}
[IO.File]::WriteAllBytes(`$target,[byte[]](3,2,1))
`$blocked=`$false
try{[void](CommitBackupImport `$preview)}catch{`$blocked=`$true}
if(!`$blocked -or @(LoadExperiences).Count -or ! (SamePhotoBytes `$target ([byte[]](3,2,1)))){throw 'Changed file after preview was accepted'}
[IO.File]::Delete(`$target)
[void](CommitBackupImport `$preview)
if(!(SamePhotoBytes `$collision ([byte[]](4,5,6))) -or !(SamePhotoBytes `$target ([byte[]](1,2,3)))){throw 'Attachment collision changed original or restored wrong bytes'}
`$stats=ExportBackupToFile `$photoFile
`$data=Get-Content -Raw -Encoding UTF8 -LiteralPath `$photoFile|ConvertFrom-Json
if(`$stats.missingPhotos -or `$data.photoData.`$name -ne 'AQID' -or `$data.photoData.'omitted.png' -or `$data.experiences[1].photos[0] -ne `$name){throw 'Unexpected re-exported image'}
[IO.File]::Delete(`$target)
[IO.File]::WriteAllBytes(`$identical,[byte[]]::new(2097153))
`$stats=ExportBackupToFile `$photoFile
if(`$stats.missingPhotos -ne 2 -or `$stats.photos -ne 0){throw 'Missing and oversized photos must be reported'}
WriteExperiences @()
`$fixture.photoData.'same.png'='invalid'
[IO.File]::WriteAllText(`$photoFile,(ConvertTo-Json -InputObject `$fixture -Depth 6))
`$blocked=`$false
try{[void](InspectBackupFile `$photoFile)}catch{`$blocked=`$true}
if(!`$blocked){throw 'Damaged photo payload accepted'}
Write-Host 'WIN_PHOTOS_OK collision=renamed missing=detached identical=reused stale=blocked export=warned'
`$waDay=TodayKey
[void](SaveWorkAuditItem ([pscustomobject]@{id='wa_u1';date=`$waDay;kind='draining';stage='跨表手工对账';toolOrCause='多系统导出字段不一致';weeklyMins=75;intensity=3;note='内部项目甲密码勿外发'}))
[void](SaveWorkAuditItem ([pscustomobject]@{id='wa_u2';date=`$waDay;kind='replaced';stage='日报汇总';toolOrCause='PowerShell 定时脚本';weeklyMins=40;intensity=2;note='每天自动产出'}))
`$waLoaded=@(LoadWorkAudit)
if(`$waLoaded.Count -ne 2){throw 'WorkAudit save/load count mismatch'}
`$wcTasks=@(
 [pscustomobject]@{id='A';title='检查成本';plannedDate='2032-03-06';done=`$false}
 [pscustomobject]@{id='a';title='只有一天';done=`$false}
 [pscustomobject]@{id='B';title='核对字段';done=`$false}
 [pscustomobject]@{id='C';title='已完成';plannedDate='2032-03-10';done=`$true}
 [pscustomobject]@{id='D';title='已入账';plannedDate='2032-03-10'}
 [pscustomobject]@{id='E';title='上周任务';plannedDate='2032-03-05'}
 [pscustomobject]@{id='F';title='明日任务';plannedDate='2032-03-13'}
)
`$wcSessions=@(
 [pscustomobject]@{taskId='A';date='2032-03-06';durationSec=1}
 [pscustomobject]@{taskId='A';date='2032-03-12';durationSec=1}
 [pscustomobject]@{taskId='a';date='2032-03-10';durationSec=65}
 [pscustomobject]@{taskId='a';date='2032-03-10';durationSec=20}
 [pscustomobject]@{taskId='a';date='2032-03-11';durationSec=0}
)
`$wcJournals=@(
 [pscustomobject]@{taskId='A';date='2032-03-11';body='卡住 PRIVATE'}
 [pscustomobject]@{taskId='a';date='2032-03-12';body='受阻';draft=`$true}
 [pscustomobject]@{taskId='B';date='2032-03-12';body='反复核对 PRIVATE'}
)
`$wcLog=@([pscustomobject]@{stage='已入账';date='2032-03-12'})
`$wcPicks=@(WorkCandidates `$wcTasks `$wcSessions `$wcJournals `$wcLog '2032-03-12')
if(`$wcPicks.Count -ne 2 -or `$wcPicks[0].score -ne 3 -or `$wcPicks[0].days -ne 2 -or `$wcPicks[1].stage -cne '核对字段'){throw 'Wrong candidate ranking, date window or task linkage'}
if((ConvertTo-Json `$wcPicks) -match 'PRIVATE' -or @(LoadWorkAudit).Count -ne 2){throw 'Candidate preview changed ledger or included a note'}
`$wcSafe=FormatColleagueComparisonText @([pscustomobject]@{date='2032-03-12';stage='核对 PRIVATE@example.org';kind='draining';weeklyMins=0;intensity=1;note='token=PRIVATE'}) '2032-03-12' `$true
if(`$wcSafe -match 'PRIVATE' -or `$wcSafe -notmatch '核对' -or `$wcSafe -notmatch '0 分钟'){throw 'Ledger redaction failed'}
Write-Host 'WORK_CANDIDATES_PASS'
`$sheetSafe=FormatColleagueComparisonText `$waLoaded `$waDay `$false
`$sheetWithNote=FormatColleagueComparisonText `$waLoaded `$waDay `$true
if(`$sheetSafe -notmatch '跨表手工对账' -or `$sheetSafe -notmatch '日报汇总' -or `$sheetSafe -match '内部项目甲|多系统导出字段不一致|PowerShell 定时脚本'){throw 'Colleague sheet leaked private note or missed stage'}
if(`$sheetWithNote -notmatch '内部项目甲' -or `$sheetWithNote -notmatch '多系统导出字段不一致' -or `$sheetWithNote -notmatch 'PowerShell 定时脚本'){throw 'Explicit note toggle did not include note'}
[void](SaveWorkAuditItem ([pscustomobject]@{id='wa_u3';date=`$waDay;kind='draining';stage='跨表手工对账';weeklyMins=25;note='第二次'}))
`$waBk=Join-Path `$dir 'wa-backup.json'
[void](ExportBackupToFile `$waBk)
WriteWorkAudit @()
if(@(LoadWorkAudit).Count -ne 0){throw 'WorkAudit clear failed'}
`$waPlan=InspectBackupFile `$waBk
if(`$waPlan.newWorkAudit.Count -ne 3 -or [IO.File]::ReadAllText((WorkAuditPath)) -ne '[]'){throw 'WorkAudit preview mutated file or missed entries'}
[void](CommitBackupImport `$waPlan)
`$waAgain=InspectBackupFile `$waBk
if(@(LoadWorkAudit).Count -ne 3 -or `$waAgain.newWorkAudit.Count -ne 0 -or `$waAgain.skipWorkAudit -ne 3){throw 'WorkAudit roundtrip or dedup failed'}
`$legacyRow=[pscustomobject]@{date=`$waDay;kind='draining';stage='跨表手工对账';weeklyMins=25;note='第二次'}
`$different=[pscustomobject]@{date=`$waDay;kind='draining';stage='跨表手工对账';weeklyMins=25;note='另一次'}
@{workAudit=@(`$legacyRow,`$different,`$different)} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath `$waBk -Encoding UTF8
`$waNoId=InspectBackupFile `$waBk
if(`$waNoId.newWorkAudit.Count -ne 1 -or `$waNoId.skipWorkAudit -ne 2){throw 'ID-less work audit dedup failed'}
Write-Host 'WORK_LEDGER_PASS same_stage=3 legacy=OK private_fields=hidden'
`$phone=[pscustomobject]@{date='2032-03-12';totalMinutes=0;productivePct=0;leisurePct=15;topApps=@('阅读');triggers=@('睡前');valuableNotes='目录'}
WriteJsonAtomic (PhoneUsagePath) @()
SavePhoneUsage `$phone
`$native=Join-Path `$dir 'phone-backup.json'
[void](ExportBackupToFile `$native)
`$check=(Get-Content -Raw -Encoding UTF8 `$native|ConvertFrom-Json)
if(`$check.schema -ne 'grow-personal-backup-v1' -or `$check.phoneUsage[0].totalMinutes -ne 0){throw 'Missing usage in v1'}
WriteJsonAtomic (PhoneUsagePath) @()
`$preview=InspectBackupFile `$native
if(`$preview.newUsage.Count -ne 1 -or @(LoadPhoneUsage).Count){throw 'Phone preview changed storage'}
[void](CommitBackupImport `$preview)
if((InspectBackupFile `$native).skipUsage -ne 1 -or (LoadPhoneUsage).triggers[0] -ne '睡前'){throw 'Phone restore duplicate'}
`$phone.productivePct=99
`$blocked=`$false
try{SavePhoneUsage `$phone}catch{`$blocked=`$true}
if(!`$blocked -or (LoadPhoneUsage).productivePct -ne 0){throw 'Invalid percentage updated storage'}
`$fixture=[pscustomobject]@{
 tasks=@([pscustomobject]@{completed=`$false;token='REMOVE_ME'},[pscustomobject]@{photos=@('REMOVE_ME')})
 sessions=@([pscustomobject]@{duration=0})
 experiences=@([pscustomobject]@{body='保留 C:\Temp\REMOVE_ME.txt 以及 /sdcard/REMOVE_ME 文字'},[pscustomobject]@{body=('data:image/png;base64,'+('B'*240))})
 drafts=@('REMOVE_ME')
}
`$before=ConvertTo-Json -InputObject `$fixture -Depth 8
`$clean=CleanBackupForAI `$fixture
`$outJson=ConvertTo-Json -InputObject `$clean.data -Depth 8
if(`$outJson -match 'REMOVE_ME|BBBBBB' -or `$outJson -notmatch '已剥离' -or `$clean.data.tasks.Count -ne 1 -or `$clean.data.experiences.Count -ne 1 -or `$clean.data.tasks[0].completed -ne `$false -or `$clean.data.sessions[0].duration -ne 0){throw 'AI cleanup lost false/0 or retained a secret'}
if(`$before -cne (ConvertTo-Json -InputObject `$fixture -Depth 8)){throw 'AI cleanup mutated original'}
`$audit=[pscustomobject]@{workAudit=@([pscustomobject]@{date='2032-03-12';stage='对账';toolOrCause='REMOVE_ME';note='REMOVE_ME'},[pscustomobject]@{date='2032-03-05';stage='REMOVE_ME'})}
`$external=GetReviewPackage (CleanBackupForAI `$audit).data '2032-03-12' 2
if(`$external -match 'REMOVE_ME' -or `$external -notmatch '对账'){throw 'Comparison not scoped to seven days and public fields'}
`$at=[datetime]::new(2032,3,12,14,0,0)
`$cfg=[pscustomobject]@{enabled=`$true;quietStart=1410;quietEnd=420;morning=420}
`$riskTask=[pscustomobject]@{id='a';title='复习';focused=`$true;plannedDate='2032-03-12';hasDeadline=`$true;end=`$at.ToUniversalTime().AddMinutes(179).Ticks}
`$one=AssistDecision @(`$riskTask) @() @() `$at 0 0 0 `$cfg
if(`$one.kind -ne 'risk' -or !(CheckAssistOutput `$one.message @('focus','schedule'))){throw 'Risk not offered'}
`$session=[pscustomobject]@{taskId='a';durationSec=1}
if(AssistDecision @(`$riskTask) @(`$session) @() `$at 1500 0 0 `$cfg){throw 'Early focus ignored or scroll boundary'}
if((AssistDecision @(`$riskTask) @(`$session) @() `$at 1501 0 0 `$cfg).kind -ne 'scroll'){throw 'Missing scroll'}
if(AssistDecision @(`$riskTask) @() @() (`$at.Date.AddMinutes(15)) 2000 0 0 `$cfg){throw 'Quiet hours'}
`$event=[pscustomobject]@{day='2032-03-12';kind='risk';ticks=`$at.ToUniversalTime().AddMinutes(-119).Ticks;response='dismiss'}
if(AssistDecision @(`$riskTask) @() @(`$event) `$at 0 0 0 `$cfg){throw 'Cooldown'}
`$event.ticks=`$at.ToUniversalTime().AddMinutes(-120).Ticks
if(!(AssistDecision @(`$riskTask) @() @(`$event) `$at 0 0 0 `$cfg)){throw 'Cooldown at two hours'}
if(AssistDecision @(`$riskTask) @() @(`$event,`$event,`$event) `$at 0 0 0 `$cfg){throw 'Feedback ignored'}
`$one.message.actions=@('execute')
if(CheckAssistOutput `$one.message @('focus','schedule')){throw 'Unknown action'}
`$one.message.actions=@('focus','focus')
if(CheckAssistOutput `$one.message @('focus')){throw 'Repeated action'}
`$one.message.shouldNotify=`$false;`$one.message.actions=@()
if(!(CheckAssistOutput `$one.message @('focus'))){throw 'Cannot choose silence'}
`$one.message|Add-Member -NotePropertyName tool -NotePropertyValue 'write'
if(CheckAssistOutput `$one.message @('focus')){throw 'Unknown field accepted'}
`$draft=[pscustomobject]@{day='2032-03-12';seconds=0}
WriteDigest `$draft
WriteDigest `$draft
if(@(ReadAssist 'ai_digest_drafts').Count -ne 1 -or @(ReadAssist 'ai_digests').Count){throw 'Draft overwrote confirmed data'}
WriteDigest `$draft -ConfirmDraft
`$draft.seconds=20
WriteDigest `$draft
if((ReadAssist 'ai_digests').seconds -ne 0 -or (ReadAssist 'ai_digest_drafts').seconds -ne 20){throw 'Regeneration not isolated'}
`$sample=[pscustomobject]@{day='2032-03-12';completed=0;minutes=0;pending=4;triggers=@('REMOVE_ME');body='REMOVE_ME'}
`$metrics=PublicDigestMetrics @(`$sample)
if(`$null -eq `$metrics.minutes -or (ConvertTo-Json `$metrics) -match 'REMOVE_ME'){throw 'Invalid deep review context'}
`$sample.minutes='REMOVE_ME'
`$rejected=`$false
try{`$null=PublicDigestMetrics @(`$sample)}catch{`$rejected=`$true}
if(!`$rejected){throw 'Free text in numeric field accepted'}
Write-Host 'ASSIST_UNIT_PASS'
if((ReviewPreview ([pscustomobject]@{})).present){throw 'Legacy backup created review records'}
`$rd='2038-07-11'
`$dayRow=[pscustomobject]@{date=`$rd;done=1;open=2;focusSeconds=0}
`$weekRow=[pscustomobject]@{date=`$rd;period='week';seconds=61}
`$action=[pscustomobject]@{id='external';date=`$rd;kind='ledger';status='approved'}
`$doc=[pscustomobject]@{aiDigests=@(`$dayRow,`$dayRow,`$weekRow);aiActionQueue=@(`$action,`$action)}
`$rv=ReviewPreview `$doc
if(`$rv.skip -ne 2 -or `$rv.ai_digests.Count -ne 1 -or `$rv.ai_digest_weeks.Count -ne 1 -or `$rv.ai_action_queue[0].status -ne 'pending'){throw 'Invalid review merge'}
if(@(ReadAssist 'ai_action_queue').Count -or `$action.status -ne 'approved'){throw 'Review preview mutated state'}
CommitReviewBackup `$rv
CommitReviewBackup `$rv
if((ReviewPreview `$doc).skip -ne 5 -or @(ReviewRows 'aiActionQueue').Count -ne 1){throw 'Import replayed a suggestion'}
`$reports=@(ReviewRows 'aiDigests'|Where-Object {`$_.date -eq `$rd})
if(`$reports.Count -ne 2 -or `$reports[0].completed -ne 1 -or `$reports[0].seconds -ne 0 -or `$reports[1].focusSeconds -ne 61){throw 'Digest alias or period lost'}
`$bad=`$false
try{`$null=ReviewPreview ([pscustomobject]@{aiActionQueue='wrong'})}catch{`$bad=`$true}
if(!`$bad){throw 'Malformed queue accepted'}
`$hours=@(0)*23+@(11)
SavePhoneUsage ([pscustomobject]@{date=`$rd;leisureByHour=`$hours})
SavePhoneUsage ([pscustomobject]@{date=`$rd;totalMinutes=80;productivePct=0})
`$tracks=ReviewTracks `$rd
if(`$tracks.rows[-1].time -ne '23:00' -or `$tracks.rows[-1].leisure -ne '11 分钟' -or (UsagePct `$tracks.usage.productivePct) -ne '0%'){throw 'Hourly usage was lost'}
`$bad=`$false
try{SavePhoneUsage ([pscustomobject]@{date=`$rd;leisureByHour=@(0)*23+@(61)})}catch{`$bad=`$true}
if(!`$bad){throw 'Invalid hourly minutes accepted'}
`$db=Join-Path `$dir 'approval-test.json'
`$td=TodayKey
`$item=NewQuickTask '阅读' `$td 0
`$item.hasDeadline=`$true
`$item.end=[datetime]::UtcNow.AddHours(2).Ticks.ToString()
`$item.leads=@(10)
WriteRecords @(`$item)
`$parsed=@(ParseReviewCommand '把阅读改到明天' @(`$item) `$td)
if(`$parsed.Count -ne 1 -or `$parsed[0].target -ne (NextPlanDay `$td)){throw 'Schedule command failed'}
ProposePlanChange `$item `$parsed[0].target
ProposePlanChange `$item `$parsed[0].target
`$queue=@(ReadAssist 'ai_action_queue'|Where-Object {`$_.taskId -eq `$item.id})
if(`$queue.Count -ne 1 -or (Records).plannedDate -ne `$td){throw 'Command duplicated or changed the task'}
DecidePlanChange `$queue[0] `$true
`$updated=Records
if(`$updated.plannedDate -ne `$parsed[0].target -or `$updated.end -ne `$item.end -or `$updated.leads[0] -ne 10){throw 'Changed deadline or reminder during approval'}
`$bad=`$false
try{DecidePlanChange `$queue[0] `$true}catch{`$bad=`$true}
if(!`$bad){throw 'Repeated approval accepted'}
ProposePlanChange `$updated `$td
`$stale=ReadAssist 'ai_action_queue'|Where-Object {`$_.taskId -eq `$item.id}
`$updated.done=`$true
WriteRecords @(`$updated)
`$bad=`$false
try{DecidePlanChange `$stale `$true}catch{`$bad=`$true}
if(!`$bad -or (Records).plannedDate -ne `$parsed[0].target){throw 'Stale suggestion applied'}
Write-Host 'REVIEW_ROUNDTRIP_PASS'
Write-Host 'WIN_UNIT_INNER_OK'
"@

  $harnessPath = Join-Path $tmpRoot 'run_unit.ps1'
  [IO.File]::WriteAllText($harnessPath, $testHarness, [Text.UTF8Encoding]::new($true))
  $out = & powershell -NoProfile -ExecutionPolicy Bypass -File $harnessPath 2>&1
  if ($LASTEXITCODE -ne 0 -or !($out -contains 'WIN_UNIT_INNER_OK')) {
    throw ("Windows unit harness failed: " + ($out -join "`n"))
  }
  $out | Where-Object { $_ -like 'ANDROID*PASS *' -or $_ -like 'WIN_PLANNER_OK *' -or $_ -like 'WIN_PHOTOS_OK *' } | Write-Host
  Write-Host 'WINDOWS_UNIT_PASS parse=OK bom=True bak_recovery=OK corrupt_blocked=OK legacy_web=OK'
} finally {
  Remove-Item -LiteralPath $tmpRoot -Recurse -Force -ErrorAction SilentlyContinue
}
