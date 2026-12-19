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
 function PointerEvent($ctrl,$evt,[int]$x,[int]$y){
   $method=[Windows.Forms.Control].GetMethod(('OnMouse'+$evt),[Reflection.BindingFlags]'Instance,NonPublic')
   $pointer=[Windows.Forms.MouseEventArgs]::new([Windows.Forms.MouseButtons]::Left,1,$x,$y,0)
   [void]$method.Invoke($ctrl,@($pointer))
 }
 function Message($s) { throw [string]$s }
 $form.Show()
 try {
   $form.Refresh()
   if (!$pnlToday.Visible) { throw 'Missing Today view' }
   $quickTitle.Text = '周五整理读书笔记'
   $quickEnd.PerformClick()
   $savedTasks = @(Records)
   if ($savedTasks.Count -ne 1 -or $savedTasks[0].title -ne '周五整理读书笔记') { throw 'Quick task was not persisted' }
   $quickTitle.Text = '会议 & 复盘'
   $quickEnd.PerformClick()
   $taskList.SelectedIndex = 0
   $ids = ($script:shown.id -join ',')
   PointerEvent $taskList Down 120 84
   PointerEvent $taskList Up 120 84
   if(!$deckPanel.Visible -or $deckTitle.Text -ne '会议 & 复盘' -or (LoadSingleMode)){throw 'Single click should only peek'}
   $deckToggle.PerformClick()
   if(!$taskList.Visible -or $taskList.SelectedIndex -ne 1){throw 'Return lost the focused row'}
   PointerEvent $taskList Down 164 84
   PointerEvent $taskList Move 164 28
   PointerEvent $taskList Up 164 28
   if($deckPanel.Visible -or $script:shown[0].title -ne '会议 & 复盘'){throw 'Dragging the title should reorder only'}
   PointerEvent $taskList Down 170 30
   PointerEvent $taskList Move 170 86
   PointerEvent $taskList Up 170 86
   if(($script:shown.id -join ',') -ne $ids){throw 'Drag round trip failed'}
   $taskList.SelectedIndex=0
   $deckToggle.PerformClick()
   if (!$deckPanel.Visible -or $taskList.Visible -or $deckPrev.Enabled -or !(LoadSingleMode)) { throw 'Single view failed' }
   $deckNext.PerformClick()
   if ($deckTitle.Text -cne '会议 & 复盘' -or $deckNext.Enabled) { throw 'Single navigation failed' }
   $deckTomorrow.PerformClick()
   $second = @(OrderedTasks @(Records))[1]
   if ($second.plannedDate -ne (NextPlanDay (TodayKey)) -or $ids -ne ($script:shown.id -join ',')) { throw 'Reschedule changed order' }
   $deckClear.PerformClick()
   if (@(OrderedTasks @(Records))[1].plannedDate) { throw 'Cannot clear planned date' }
   $actDone.PerformClick()
   if (!$doneBanner.Visible -or $doneBanner.Bottom -gt $actBar.Top -or $deckPanel.Bottom -gt $doneBanner.Top -or $deckTitle.Text -ne '周五整理读书笔记') { throw 'Completion did not advance' }
   $doneBannerUndo.PerformClick()
   if ($deckTitle.Text -ne '会议 & 复盘' -or $ids -ne ($script:shown.id -join ',')) { throw 'Undo lost selection' }
   $deckToday.PerformClick()
   $tFltBtns[5].PerformClick()
   if ($script:shown.Count -ne 1) { throw 'Today filter failed' }
   $deckTomorrow.PerformClick()
   if ($deckPanel.Visible -or !$tEmpty.Visible) { throw 'Stale single after rescheduling' }
   $tFltBtns[0].PerformClick()
   $deckPrev.PerformClick()
   $deckNext.PerformClick()
   $quickTitle.Text = '下一步'
   $quickNext.PerformClick()
   if (@(OrderedTasks @(Records))[2].title -ne '下一步') { throw 'Quick capture lost anchor' }
   SetCaptureOpen $true
   if ($deckPanel.Bottom -gt $actBar.Top -or $deckMeta.Bottom -gt $deckPanel.Height) { throw 'Compact layout overlaps' }
   $deckToggle.PerformClick()
   if (!$taskList.Visible -or (LoadSingleMode)) { throw 'Return to list failed' }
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
   PointerEvent $expList Click 120 45
   if(!$reader.Visible -or $readBody.Text -cne $longBody){throw 'Clicking the card should read the entire entry'}
   $readBack.PerformClick()
   if(!$expList.Visible){throw 'Missing handoff back to journal'}
   $planCenterBtn.PerformClick()
   $today = GetDailyPlan (TodayKey)
   if($today.focus -ne '离开时继续保存' -or $today.reflection -cne $longBody){throw 'Planner close did not persist changes'}
   Write-Host "WINFORMS_PASS task=3 deck=ok click=ok drag=ok themes=$($thBtns.Count) journal_chars=$($longBody.Length) planner=ok"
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
