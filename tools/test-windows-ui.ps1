# Render real WinForms controls with disposable data and no Task Scheduler access.
$ErrorActionPreference = 'Stop'
$launcher = Join-Path $PSScriptRoot '..\grow-personal\windows\Grow.cmd'
$raw = [IO.File]::ReadAllText($launcher)
$marker = '#--GROW-PS--'
$start = $raw.LastIndexOf($marker)
if ($start -lt 0) { throw 'Launcher marker is missing' }
$body = $raw.Substring($start + $marker.Length)
$dialog = '[void]$form.ShowDialog()'
if ($body.Split([string[]]@($dialog), [StringSplitOptions]::None).Length -ne 2) { throw 'Expected one editor entry point' }
$plannerProbe = @'
  $d.Show($form)
  $tbFocus.Text='今天的计划'
  $tbRefl.Text=$longBody
  $btnTabDaily.PerformClick()
  if($tbFocus.Text -ne '今天的计划'){throw 'Re-selecting current tab lost edits'}
  $btnTabGoals.PerformClick()
  if(!$pGoals.Visible){throw 'Long-term goals not visible'}
  $btnTabDaily.PerformClick()
  if($tbFocus.Text -ne '今天的计划' -or $tbRefl.Text -cne $longBody){throw 'Switching tabs lost edits'}
  $tbFocus.Text='离开时继续保存'
  $d.Close()
'@
$pattern = "  SyncPcTab`n  [void]`$d.ShowDialog(`$form)"
if(!$body.Contains($pattern)){throw 'Planner entry point missing'}
$body = $body.Replace($pattern, "  SyncPcTab`n" + $plannerProbe)
$probe = @'
 function Sweep { return 0 }
 function Message($s) { throw [string]$s }
 $form.Show()
 try {
   $form.Refresh()
   if (!$pnlToday.Visible) { throw 'Missing Today view' }
   $quickTitle.Text = '周五整理读书笔记'
   $quickEnd.PerformClick()
   $savedTasks = @(Records)
   if ($savedTasks.Count -ne 1 -or $savedTasks[0].title -ne '周五整理读书笔记') { throw 'Quick task was not persisted' }
   SetCaptureOpen $true
   if (!$capInput.Visible) { throw 'Capture not expanded' }
   $longBody = ("这段记录需要完整保存。`r`n" * 300) + '最后一行'
   $capInput.Text = $longBody
   $navPool.PerformClick()
   $form.Refresh()
   if (!$pnlPool.Visible -or $pnlToday.Visible) { throw 'Pool did not open' }
   foreach ($button in $thBtns) {
     $button.PerformClick()
     $form.Refresh()
     if (!$pnlPool.Visible -or $script:themeKey -ne $button.Tag) { throw 'Theme switch lost the active view' }
   }
   $navToday.PerformClick()
   if (!$capInput.Visible -or $capInput.Text -cne $longBody) { throw 'Draft lost during navigation' }
   $capSave.PerformClick()
   $navJournal.PerformClick()
   $form.Refresh()
   $savedNotes = @(LoadExperiences)
   if (!$pnlJournal.Visible -or $savedNotes.Count -ne 1 -or $savedNotes[0].body -cne $longBody) { throw 'Journal round trip failed' }
   $planCenterBtn.PerformClick()
   $today = GetDailyPlan (TodayKey)
   if($today.focus -ne '离开时继续保存' -or $today.reflection -cne $longBody){throw 'Planner close did not persist changes'}
   Write-Host "WINFORMS_PASS task=1 themes=$($thBtns.Count) journal_chars=$($longBody.Length) planner=ok"
 } finally {
   $form.Dispose()
   $deadlineTimer.Dispose()
 }
'@
$old = $env:LOCALAPPDATA
$tmp = Join-Path ([IO.Path]::GetTempPath()) ('grow-ui-' + [guid]::NewGuid())
[void][IO.Directory]::CreateDirectory($tmp)
try {
  $env:LOCALAPPDATA = $tmp
  $env:GROW_LAUNCHER = (Resolve-Path -LiteralPath $launcher).Path
  $editor = Join-Path $tmp 'GrowPersonal\Grow.ps1'
  [void][IO.Directory]::CreateDirectory((Split-Path $editor))
  [IO.File]::WriteAllText($editor, $body.Replace($dialog, $probe), [Text.UTF8Encoding]::new($true))
  try { & $editor } catch { Write-Host $_.ScriptStackTrace; throw }
} finally {
  $env:LOCALAPPDATA = $old
  Remove-Item -LiteralPath $tmp -Recurse -Force
}
