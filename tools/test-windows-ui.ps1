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
$lineProbe = @'
     if($checks.Items.Count -ne 3 -or $confirmLines.Enabled){throw 'Invalid plan choices'}
     $checks.SetItemChecked(2,$true)
     $checks.SetItemChecked(0,$true)
     if(!$confirmLines.Enabled -or $confirmLines.Text -ne '加入 2 项待办'){throw 'Check count did not update'}
     if($script:cancelLinesTest){return}
'@
$pattern = "     if(`$picker.ShowDialog(`$d) -ne 'OK'){return}"
if(!$body.Contains($pattern)){throw 'Missing plan task picker'}
$body=$body.Replace($pattern,$lineProbe)
$plannerProbe = @'
  $d.Show($form)
  if($script:checkTomorrow){
   if($st.dayKey -ne (NextPlanDay (TodayKey)) -or $tbFocus.Text -cne '读第二章'){throw 'Preview did not open tomorrow'}
   $bNext.PerformClick()
   if($st.dayKey -ne (NextPlanDay (NextPlanDay (TodayKey)))){throw 'Relative next day misrouted'}
   $bPrev.PerformClick()
   if($tbFocus.Text -cne '读第二章'){throw 'Previous day did not restore tomorrow'}
   $d.Close()
   $d.Dispose()
   return
  }
  $tbFocus.Text='今天的计划'
  $tbRefl.Text=$longBody
  $btnTabDaily.PerformClick()
  if($tbFocus.Text -ne '今天的计划'){throw 'Re-selecting current tab lost edits'}
  $btnTabGoals.PerformClick()
  if(!$pGoals.Visible){throw 'Long-term goals not visible'}
  $btnTabDaily.PerformClick()
  if($tbFocus.Text -ne '今天的计划' -or $tbRefl.Text -cne $longBody){throw 'Switching tabs lost edits'}
  $tbFocus.Text="写摘要`r`n读文档`r`n写摘要`r`n发邮件"
  $prior=@(Records).Count
  $script:cancelLinesTest=$true
  $pickLines.PerformClick()
  if(@(Records).Count -ne $prior){throw 'Cancel wrote plan tasks'}
  $script:cancelLinesTest=$false
  $pickLines.PerformClick()
  $newLines=@(Records | Where-Object {$_.title -in @('写摘要','发邮件','读文档')})
  if($newLines.Count -ne 2 -or ($newLines.title -join ',') -cne '写摘要,发邮件' -or $newLines[0].plannedDate -ne $st.dayKey -or $newLines[1].leads.Count){throw 'Wrong selected rows, day, order or reminders'}
  if((GetDailyPlan $st.dayKey).focus -cne $tbFocus.Text){throw 'Plan conversion changed source text'}
  $tbFocus.Text='离开时继续保存'
  $d.Close()
'@
$pattern = "  SyncPcTab`n  [void]`$d.ShowDialog(`$form)"
if(!$body.Contains($pattern)){throw 'Planner entry point missing'}
$body = $body.Replace($pattern, "  SyncPcTab`n" + $plannerProbe)
$reviewProbe = @'
   $planner.Show($form)
   if(!$Review -or $view.rows.Count -ne 7 -or $pageNum.Text -ne '1/2' -or $addAllToday.Text -ne '全部加入今天'){throw 'Wrong review scope'}
   if($savePlan.Enabled){throw 'No changes yet'}
   if($totals[0].Text -notlike '*1 项*40 分钟' -or $totals[1].Text -notlike '*1 项*30 分钟'){throw 'Missing existing plans'}
   $nextPage.PerformClick()
   if($slots[0].caption.Text -ne '旧计划7'){throw 'Missing second page'}
   $prevPage.PerformClick()
   $queryBox.Text='旧计划2'
   if($addAllToday.Text -notlike '*匹配*1 项*'){throw 'Bulk scope unclear'}
   $addAllToday.PerformClick()
   if(!$savePlan.Enabled -or $advice.Text -notlike '*今天增加 10 分钟*'){throw 'Missing projected work'}
   if($draft['p2'] -ne $today -or $totals[0].Text -notlike '*2 项*50 分钟'){throw 'Search escaped scope'}
   $slots[0].choices[0].PerformClick()
   if($draft['p2'] -ne '2001-01-02'){throw 'Deselect lost original date'}
   $queryBox.Clear()
   $onClick=[Windows.Forms.Control].GetMethod('OnClick',[Reflection.BindingFlags]'Instance,NonPublic')
   foreach($expectedDay in @($today,$dates[1],'2001-01-01')){
     [void]$onClick.Invoke($slots[0].caption,@([EventArgs]::Empty))
     if($draft['p1'] -ne $expectedDay){throw 'Row cycle lost original date'}
   }
   $addAllToday.PerformClick()
   if($view.rows.Count -ne 7 -or $draft['p7'] -ne $today -or $totals[0].Text -notlike '*8 项*110 分钟'){throw 'Bulk missed a page or hid a row'}
   $slots[0].choices[1].PerformClick()
   if($totals[1].Text -notlike '*2 项*40 分钟' -or [IO.File]::ReadAllText($db) -cne $script:beforeReview){throw 'Incorrect totals or premature write'}
   if($script:cancelReview){$dismissPlan.PerformClick()}else{$savePlan.PerformClick()}
   if(!$script:cancelReview -and $view.saved -ne 7){throw "Expected 7 changes, saved $($view.saved)"}
   if($planner.DialogResult -eq [Windows.Forms.DialogResult]::OK){
'@
$pattern = '   if($planner.ShowDialog($form) -eq [Windows.Forms.DialogResult]::OK){'
if(!$body.Contains($pattern)){throw 'Day planner entry point missing'}
$body = $body.Replace($pattern, $reviewProbe)
$toolProbe = @'
   $palette.Show($form)
   [Windows.Forms.Application]::DoEvents()
   if($matchesList.Items.Count -lt 13){throw 'Missing toolbox commands'}
   $filterBox.Text='[does not exist]*'
   if($openTool.Enabled -or $matchesList.Items.Count){throw 'Unmatched input must not launch an action'}
   $filterBox.Text='查历史 复盘'
   if($matchesList.Items.Count -ne 1 -or $matchesList.Items[0].Tag.query -ne '复盘'){throw 'Journal command missing'}
   $filterBox.Text='本周复盘'
   if($matchesList.Items.Count -ne 1 -or $matchesList.Items[0].Tag.command -ne 'week'){throw 'Weekly command missing'}
   $filterBox.Text='JSON'
   if($matchesList.Items.Count -ne 2){throw 'Missing restore/export aliases'}
   $clearBox.PerformClick()
   if($matchesList.Items.Count -lt 13){throw 'Clear did not restore commands'}
   $filterBox.Text='Ctrl+K'
   if($matchesList.SelectedItems.Count -ne 1 -or $matchesList.SelectedItems[0].Text -ne '搜索手记'){throw 'Wrong selected command'}
   $result=if($script:cancelTools){'Cancel'}else{'OK'}
'@
$pattern = '   $result=$palette.ShowDialog($form)'
if (!$body.Contains($pattern)) { throw 'Missing toolbox entry point' }
$body = $body.Replace($pattern, $toolProbe)
$taskProbe = @'
   $d.Show($form)
   if(!$FromQuick -or $tbTitle.Text -cne '周五整理读书笔记'){throw 'Lost the quick title'}
   $deadlineControls[2].PerformClick()
   if($tbLeads.Text -ne '3, 1' -or $leadPresets[3].Enabled -or !$leadPresets[0].Enabled){throw 'Five-minute defaults or disabled presets incorrect'}
   if(!$deadlineHint.Text.Contains($dtp.Value.AddMinutes(-3).ToString('HH:mm'))){throw 'Reminder preview missing'}
   $tbLeads.Text='10, 2'
   SyncDeadlineFields
   if($deadlineHint.Text -notlike '提醒时间已过*'){throw 'Expired reminders not flagged'}
   $deadlineControls[4].PerformClick()
   if($tbLeads.Text -ne '10, 2' -or !$leadPresets[3].Enabled){throw 'Custom reminders changed'}
   $tbLeads.Text='1, 1'
   if($deadlineHint.Text -notlike '*重复*'){throw 'Duplicate reminders not flagged'}
   $deadlineBox.Checked=$false
   if(@(ReadReminderMinutes $dtp.Value).Count -or $tbLeads.Enabled){throw 'Disabled reminders must not be scheduled'}
   $taskResult=[Windows.Forms.DialogResult]::Cancel
'@
$pattern='   $taskResult=$d.ShowDialog($form)'
if(!$body.Contains($pattern)){throw 'Missing task editor'}
$body=$body.Replace($pattern,$taskProbe)
$workspaceProbe = @'
  $editor.Show($form)
  [Windows.Forms.Application]::DoEvents()
  if((@(WorkspaceChoices) -join ',') -ne ($script:workspace -join ',')){throw 'Workspace editor lost current selection'}
  SetWorkspaceChoices @('daily','daily','newTask')
  if($save.Enabled -or !$warning.Text){throw 'Duplicate workspace actions allowed'}
  SetWorkspaceChoices @('','','')
  if($save.Enabled){throw 'Empty workspace allowed'}
  $preset.PerformClick()
  if(!$save.Enabled -or (@(WorkspaceChoices) -join ',') -ne 'today,startFocus,reflect'){throw 'Execution preset missing'}
  switch($script:workspaceCase){
   'cancel' {$dismiss.PerformClick()}
   'failed' {
    $oldDb=$setDb
    try{
     $setDb=Join-Path $dir 'missing\settings.json'
     $save.PerformClick()
     if($warning.Text -notlike '保存失败*'){throw 'Write error not surfaced'}
    }finally{$setDb=$oldDb}
    $dismiss.PerformClick()
   }
   'custom' {
    $selectors[0].SelectedItem='搜索手记'
    $selectors[1].SelectedIndex=0
    $selectors[2].SelectedItem='随手添加'
    $save.PerformClick()
   }
   'preset' {$save.PerformClick()}
   'reset' {$reset.PerformClick();$save.PerformClick()}
   default {throw 'Unexpected workspace editor'}
  }
'@
$pattern = '[void]$editor.ShowDialog($form)'
if(!$body.Contains($pattern)){throw 'Workspace editor missing'}
$body = $body.Replace($pattern, [Environment]::NewLine + $workspaceProbe + [Environment]::NewLine)
$auditProbe = @'
  try{
   $wd.Show($owner)
   if(!$picks.Visible -or $picks.Bottom -gt $lbAudit.Top -or $lbAudit.Bottom -gt $btnToTodo.Top){throw 'Work shortlist overlaps other controls'}
   $option=$picks.Controls | Where-Object {$_ -is [Windows.Forms.Button] -and $_.Tag -ceq 'WorkCandidate'} | Select-Object -First 1
   if(!$option){throw 'Missing suggestion for a recent unfinished task'}
   $option.PerformClick()
   if($tbStage.Text -cne 'WorkCandidate' -or $tbMins.Text -ne '0' -or @(LoadWorkAudit).Count){throw 'Work prefill changed storage or assumed a duration'}
   $btnAdd.PerformClick()
   $savedAudit=@(LoadWorkAudit)
   if($savedAudit.Count -ne 1 -or $savedAudit[0].weeklyMins -ne 0 -or $picks.Visible){throw 'Saved candidate suggested again or duration lost'}
   if([IO.File]::ReadAllText($db) -cne $script:preAudit){throw 'Recording work changed tasks'}
   Write-Host 'WORK_PICK_UI_PASS consent=ok dedup=ok zero=ok'
  }finally{$wd.Close();$wd.Dispose()}
'@
$pattern='  try{[void]$wd.ShowDialog($owner)}finally{$wd.Dispose()}'
if(!$body.Contains($pattern)){throw 'Audit dialog missing'}
$body=$body.Replace($pattern,$auditProbe)
$probe = @'
 function Sweep { return 0 }
 function PointerEvent($ctrl,$evt,[int]$x,[int]$y,[int]$clicks=1){
   $method=[Windows.Forms.Control].GetMethod(('OnMouse'+$evt),[Reflection.BindingFlags]'Instance,NonPublic')
   $pointer=[Windows.Forms.MouseEventArgs]::new([Windows.Forms.MouseButtons]::Left,$clicks,$x,$y,0)
   [void]$method.Invoke($ctrl,@($pointer))
 }
 function Message($s) { throw [string]$s }
 $form.Show()
 try {
   $form.Refresh()
   if (!$pnlToday.Visible) { throw 'Missing Today view' }
   if (!$clientVersion -or !$form.Text.Contains("v$clientVersion") -or !$brandSub.Text.Contains("v$clientVersion")) { throw 'Inconsistent desktop version' }
   if(!$launcherBtn.Visible -or $launcherBtn.Bottom -gt $quickLabel.Top -or $launcherBtn.Top -lt $navJournal.Bottom){throw 'Toolbox button obscured'}
   if($quickHelp.Visible -or $preferencesMenu.Visible -or !$preferences.Visible){throw 'Idle sidebar is cluttered'}
   $preferences.PerformClick()
   [Windows.Forms.Application]::DoEvents()
   if(!$preferencesMenu.Visible -or !$btnExportBk.Visible -or !$btnImportBk.Visible -or !$btnOpenDir.Visible -or @($thBtns | Where-Object {$_.Checked}).Count -ne 1){throw 'Settings menu has incomplete actions'}
   $preferencesMenu.Close()
   Write-Host 'SIDEBAR_PASS theme=ok backup=ok directory=ok'
   function CheckWorkspaceLayout {
    $above=$quickHelp
    if($quickDetails.Visible){$above=$quickDetails}
    foreach($control in @($workspaceEdit)+$workspaceButtons+@($navPool,$preferences)){
     if(!$control.Visible){continue}
     if($control.Top -lt $above.Bottom -or $control.Right -gt $side.ClientSize.Width){throw "Workspace overlap near $($control.Text)"}
     $above=$control
    }
   }
   function WorkspaceKey([Windows.Forms.Keys]$key){
    $method=[Windows.Forms.Control].GetMethod('OnKeyDown',[Reflection.BindingFlags]'Instance,NonPublic')
    $argsKey=[Windows.Forms.KeyEventArgs]::new(([Windows.Forms.Keys]::Alt -bor $key))
    [void]$method.Invoke($form,@($argsKey))
    return $argsKey.SuppressKeyPress
   }
   CheckWorkspaceLayout
   function CheckFocusArt {
    if($green.Left -lt $focusTitle.Right -or $amber.Right -gt $focusMusic.Left -or $green.Bottom -gt $amber.Top){throw 'Usage controls overlap'}
    $img=$focusStrip.BackgroundImage
    if(!$img -or $img.Width -ne $focusStrip.ClientSize.Width -or $img.Height -ne $focusStrip.ClientSize.Height){throw 'Focus landscape did not resize'}
    if($img.GetPixel($img.Width-286,30).ToArgb() -eq $img.GetPixel(100,30).ToArgb()){throw 'Landscape missing behind focus controls'}
    if($focusMusic.Top -le $focus15.Bottom -or $focusMusic.Right -ge $focusToggle.Left -or $focusMusic.Bottom -gt $focusStrip.Height -or $focusTitle.Right -ge $focusMusic.Left){throw 'Focus controls overlap'}
   }
   CheckFocusArt
   $tapHeader=[Windows.Forms.Control].GetMethod('OnClick',[Reflection.BindingFlags]'Instance,NonPublic')
   [void]$tapHeader.Invoke($tStats,@([EventArgs]::Empty))
   if($script:taskFilter -ne 3 -or $tH1.Text -ne '已完成'){throw 'Statistics shortcut did not show completed tasks'}
   [void]$tapHeader.Invoke($tPie,@([EventArgs]::Empty))
   if($script:taskFilter -ne 0 -or $tH1.Text -ne '待办'){throw 'Statistics shortcut could not return'}
   Write-Host 'VISUAL_NAV_PASS'
   function QuickKey([Windows.Forms.Keys]$keys){
    $method=[Windows.Forms.Control].GetMethod('OnKeyDown',[Reflection.BindingFlags]'Instance,NonPublic')
    $eventArgs=[Windows.Forms.KeyEventArgs]::new($keys)
    [void]$method.Invoke($form,@($eventArgs))
    if(!$eventArgs.SuppressKeyPress){throw "Unhandled quick entry key $keys"}
   }
   $quickTitle.Text='待办草稿'
   QuickKey 'Control, Shift, J'
   if(!$quickPlanInput.Focused -or $quickDetails.Visible -or !$quickHelp.Visible -or $quickEnd.Text -ne '记到今天'){throw 'Plan shortcut or layout failed'}
   $quickPlanInput.Text='写提纲'
   QuickKey Escape
   if(!$quickTitle.Focused -or $quickTitle.Text -cne '待办草稿' -or !$quickDetails.Visible){throw 'Task draft lost'}
   $quickPlan.PerformClick()
   if($quickPlanInput.Text -cne '写提纲'){throw 'Plan draft lost'}
   QuickKey Enter
   if($quickPlanInput.Text -or (GetDailyPlan (TodayKey)).focus -cne '写提纲'){throw 'Quick today failed'}
   $quickPlanInput.Text='读第二章'
   QuickKey 'Control, Enter'
   if((GetDailyPlan (NextPlanDay (TodayKey))).focus -cne '读第二章' -or (GetDailyPlan (TodayKey)).focus -cne '写提纲' -or @(Records).Count){throw 'Quick tomorrow changed today or tasks'}
   $quickLabel.PerformClick()
   $quickTitle.Clear()
   if($agendaOpen.Text -notlike '读第二章*' -or $agendaOpen.Tag -ne (NextPlanDay (TodayKey))){throw 'Preview failed to follow saved date'}
   $script:checkTomorrow=$true
   $agendaOpen.PerformClick()
   $script:checkTomorrow=$false
   QuickKey 'Control, Shift, J'
   if($quickHelp.Text -notlike 'Enter 记到明天*'){throw 'Tomorrow shortcut hint wrong'}
   $quickPlanInput.Text='第二条'
   QuickKey Enter
   if($agendaOpen.Text -notlike '第二条*' -or (GetDailyPlan (TodayKey)).focus -cne '写提纲'){throw 'Enter did not follow selected day'}
   QuickKey Escape
   $agendaToday.PerformClick()
   if($agendaOpen.Text -notlike '写提纲*'){throw 'Preview failed to switch back'}
   $agendaTomorrow.PerformClick()
   if($agendaOpen.Text -notlike '第二条*'){throw 'Preview failed to switch forward'}
   $agendaToday.PerformClick()
   if($agendaOpen.Right -gt $capRestLbl.Left -or $capRest.Bottom -gt $tFltPanel.Top){throw 'Agenda overlaps journal or filters'}
   $capRestLbl.PerformClick()
   if(!$capCard.Visible -or $capRest.Visible){throw 'Journal access lost'}
   SetCaptureOpen $false
   $sample=[pscustomobject]@{focus="第一行`n保留内容";blocks=@(
    @{start='11:00';end='12:00';title='午饭'},
    @{start='09:00';end='10:00';title='阅读'},
    @{start='10:00';end='11:00';title='跳过';done=$true}
   )}
   if((AgendaPreview $sample 540) -notlike "保留内容*现在*阅读*11:00*午饭"){throw 'In-progress agenda or next missing'}
   if((AgendaPreview $sample 600) -notlike "保留内容*接下来*11:00*午饭"){throw 'Ended or completed block included'}
   if((AgendaPreview $sample -1) -notlike "保留内容*首项*09:00*阅读"){throw 'Future date uses current time'}
   Write-Host 'QUICK_PLAN_PASS'
   if(!$workspaceEdit.Visible -or $workspaceButtons[1].Tag.id -ne 'daily' -or (@(LoadWorkspace) -join ',') -ne 'dayPlanner,daily,newTask'){throw 'Old settings did not get workspace defaults'}
   $beforePrefs=[IO.File]::ReadAllText($setDb)
   try{
    foreach($prefs in @('{"theme":"linen","singleMode":true}','{"workspace":["unknown","quick","daily"]}','{"workspace":["today","today","daily"]}')){
     [IO.File]::WriteAllText($setDb,$prefs)
     if((@(LoadWorkspace) -join ',') -ne 'dayPlanner,daily,newTask'){throw 'Legacy or invalid IDs must restore default actions'}
    }
   }finally{[IO.File]::WriteAllText($setDb,$beforePrefs)}
   foreach($testCase in @('failed','cancel')){
    $script:workspaceCase=$testCase
    $workspaceEdit.PerformClick()
    if([IO.File]::ReadAllText($setDb) -cne $beforePrefs -or $workspaceButtons[1].Tag.id -ne 'daily'){throw 'Unsaved workspace applied'}
   }
   $script:workspaceCase='custom'
   $workspaceEdit.PerformClick()
   $quickTitle.Text='保留快记草稿'
   CheckWorkspaceLayout
   if($workspaceButtons[1].Visible -or $workspaceButtons[2].Top -ne $workspaceButtons[0].Bottom+6 -or (WorkspaceKey D2)){throw 'Hidden action retained shortcut or gap'}
   $workspaceButtons[0].PerformClick()
   if(!$pnlJournal.Visible -or !(WorkspaceKey D3) -or !$quickTitle.Focused -or $quickTitle.Text -ne '保留快记草稿'){throw 'Workspace action lost draft or focus'}
   $thBtns[1].PerformClick()
   $navToday.PerformClick()
   StopWorkspaceMotion
   if(!$navRail.Visible -or $navRail.Top -lt $navToday.Top -or $navRail.Bottom -gt $navToday.Bottom -or $motionTimer.Enabled){throw 'Navigation motion did not settle on Today'}
   $deckToggle.PerformClick()
   if(!(LoadSingleMode) -or (LoadThemeKey) -ne 'linen' -or (@(LoadWorkspace) -join ',') -ne 'findJournal,,quick'){throw 'Preferences overwrite each other'}
   $deckToggle.PerformClick()
   $script:workspaceCase='preset'
   $workspaceEdit.PerformClick()
   $navPool.PerformClick()
   $workspaceButtons[0].PerformClick()
   if(!$pnlToday.Visible -or $script:taskFilter -ne 5){throw 'Workspace did not open Today'}
   $workspaceButtons[1].PerformClick()
   $workspaceButtons[1].PerformClick()
   if(!$script:focusRunning){throw 'Focus shortcut must start once and never pause a running timer'}
   $focusToggle.PerformClick()
   if(!$focusEnd.Visible -or !$focusDrop.Visible -or $focus25.Visible){throw 'Paused session cannot be ended safely'}
   [void](FinishFocus -Discard)
   if((ReadMobileCollections).sessions.Count){throw 'Discard must not record a session'}
   $focus25.PerformClick()
   $tFltBtns[0].PerformClick()
   $quickTitle.Clear()
   $script:workspaceCase='reset'
   $workspaceEdit.PerformClick()
   if((@(LoadWorkspace) -join ',') -ne 'dayPlanner,daily,newTask' -or @(Records).Count){throw 'Reset failed or wrote task data'}
   Write-Host 'WORKSPACE_PASS preferences=ok shortcuts=ok focus=ok layout=ok'
   $script:cancelTools=$true
   $launcherBtn.PerformClick()
   if(!$pnlToday.Visible){throw 'Cancel navigated away'}
   $script:cancelTools=$false
   $launcherBtn.PerformClick()
   if(!$pnlJournal.Visible -or @(Records).Count){throw 'Expected search without saving a task'}
   $navToday.PerformClick()
   $quickTitle.Text = '周五整理读书笔记'
   if(!$quickDetails.Visible -or $quickHelp.Visible){throw 'Expected quick details'}
   $quickDetails.PerformClick()
   if($quickTitle.Text -cne '周五整理读书笔记' -or @(Records).Count){throw 'Cancel changed task or quick text'}
   Write-Host 'REMINDER_EDITOR_PASS'
   $quickEnd.PerformClick()
   $savedTasks = @(Records)
   if ($savedTasks.Count -ne 1 -or $savedTasks[0].title -ne '周五整理读书笔记') { throw 'Quick task was not persisted' }
   $quickTitle.Text = '会议 & 复盘'
   $quickEnd.PerformClick()
   $taskList.SelectedIndex = 0
   $ids = ($script:shown.id -join ',')
   $firstId=$script:shown[0].id
   $beforeCheck=[IO.File]::ReadAllText($db)
   $priorSize=$form.ClientSize
   $candidate=$script:shown[0]
   $planTarget=if($candidate.plannedDate -eq (TodayKey)){NextPlanDay (TodayKey)}else{TodayKey}
   $proposalId=ProposePlanChange $candidate $planTarget
   if((ProposePlanChange $candidate $planTarget) -cne $proposalId){throw 'Repeated proposal was not deduplicated'}
   $form.ClientSize=[Drawing.Size]::new(920,668)
   ShowPlanApprovals $proposalId
   if(!$approvalPanel.Visible -or $side.Visible -or $approvalPanel.Right -gt $canvas.Left -or $statusLine.Right -gt $approvalToggle.Left){throw 'Compact approvals overlap the workspace'}
   if(!$approvalApply.Enabled -or $approvalTask.Text -cne $candidate.title -or $approvalAfter.Text -notlike "*$planTarget"){throw 'Missing approval preview'}
   $form.ClientSize=[Drawing.Size]::new(1280,700)
   if(!$side.Visible -or $approvalPanel.Left -lt $canvas.Right -or $approvalPanel.Right -gt $form.ClientSize.Width){throw 'Wide approvals overlap the workspace'}
   $approvalToggle.PerformClick()
   if($approvalPanel.Visible -or !$side.Visible -or $canvas.Right -ne $form.ClientSize.Width){throw 'Closing approvals did not restore the workspace'}
   $form.ClientSize=$priorSize
   $approvalToggle.PerformClick()
   if($approvalList.Items.Count -ne 1){throw 'Pending suggestion not retained on close'}
   $approvalIgnore.PerformClick()
   if($approvalPanel.Visible -or !$side.Visible -or @(ReadAssist 'ai_action_queue').Count -or [IO.File]::ReadAllText($db) -cne $beforeCheck){throw 'Ignoring a proposal changed task data or left it queued'}
   Write-Host 'APPROVAL_DRAWER_PASS compact=ok wide=ok ignore=ok'
   $taskList.SelectedIndex=0
   $focusToggle.PerformClick()
   if($script:nowRowId -cne $script:activeFocus.taskId -or $script:nextRowId -cne $focusNext.Tag.id){throw 'Focus strip and row markers disagree'}
   Write-Host 'VISUAL_ROLES_PASS focus=ok next=ok navigation=ok'
   if($focusTitle.Text -cne '周五整理读书笔记' -or $focusNext.Text -notlike '*会议 & 复盘' -or $focusNext.Right -gt $focusMusic.Left -or $focusEnd.Right -gt $focusDrop.Left){throw 'Current or next focus obscured'}
   Start-Sleep -Milliseconds 1100
   $focusToggle.PerformClick()
   $paused=$focusClock.Elapsed
   $taskList.SelectedIndex=1
   if($focusTitle.Text -cne '周五整理读书笔记' -or $script:focusRunning){throw 'Changing selection moved a paused timer'}
   Start-Sleep -Milliseconds 1200
   $focusEnd.PerformClick()
   [void](FinishFocus)
   $records=(ReadMobileCollections).sessions
   if($records.Count -ne 1 -or $records[0].taskId -ne $firstId -or $records[0].durationSec -ne [Math]::Floor($paused.TotalSeconds) -or $focusKicker.Text -notlike '*今日*秒' -or !$focus25.Visible){throw 'Early finish lost, inflated or duplicated focus'}
   $taskList.SelectedIndex=0
   Write-Host 'FOCUS_EARLY_PASS'
   PointerEvent $taskList Down 52 30
   PointerEvent $taskList Move 52 84
   PointerEvent $taskList Up 52 30
   PointerEvent $taskList Down 52 30
   PointerEvent $taskList Up 120 30
   PointerEvent $taskList Down 120 30
   PointerEvent $taskList Up 52 30
   if($deckPanel.Visible -or [IO.File]::ReadAllText($db) -cne $beforeCheck){throw 'Crossing a row or check boundary triggered an action'}
   $taskList.SelectedIndex=1
   PointerEvent $taskList Move 52 30
   $taskList.Refresh()
   PointerEvent $taskList Down 52 30
   PointerEvent $taskList Click 52 30
   PointerEvent $taskList Up 52 30
   PointerEvent $taskList Down 52 30 2
   PointerEvent $taskList DoubleClick 52 30 2
   PointerEvent $taskList Up 52 30
   $doneRows=@(Records | Where-Object {$_.done})
   if($deckPanel.Visible -or !$doneBanner.Visible -or $doneRows.Count -ne 1 -or $doneRows[0].id -ne $firstId -or !$doneRows[0].completedAt){throw 'Wide check target should complete exactly the pressed task'}
   if(!$doneBannerNext.Visible -or $doneBannerNext.Tag -ne $script:shown[0].id -or $doneBannerNext.Right -gt $doneBannerWrite.Left){throw 'Next action missing or overlapping'}
   $afterCheck=[IO.File]::ReadAllText($db)
   StopWorkspaceMotion
   if($motionTimer.Enabled -or $script:motionProgress -ne 1.0){throw 'Completion animation did not settle'}
   $doneBannerNext.PerformClick()
   if(!$deckPanel.Visible -or $deckTitle.Text -ne '会议 & 复盘' -or $doneBanner.Visible -or $script:focusRunning){throw 'Next task preview changed the timer or opened the wrong task'}
   $deckToggle.PerformClick()
   if([IO.File]::ReadAllText($db) -cne $afterCheck -or !$taskList.Visible){throw 'Next task preview modified data'}
   Write-Host 'NEXT_PREVIEW_PASS'
   $tFltBtns[3].PerformClick()
   $taskList.Refresh()
   PointerEvent $taskList Down 52 30
   PointerEvent $taskList Up 52 30
   if(!$tEmpty.Visible -or $doneBanner.Visible -or @(Records | Where-Object {$_.done -or $_.completedAt}).Count){throw 'Checked row did not reopen from completed filter'}
   $tFltBtns[0].PerformClick()
   if(($script:shown.id -join ',') -ne $ids -or $taskList.SelectedIndex -ne 0){throw 'Reopening lost order or selection'}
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
   $actDone.PerformClick()
   if(!$doneBanner.Visible -or $doneBannerNext.Visible){throw 'Next task leaked outside Today'}
   $doneBannerUndo.PerformClick()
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
     CheckFocusArt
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
   $workspaceButtons[1].PerformClick()
   $today = GetDailyPlan (TodayKey)
   if($today.focus -ne '离开时继续保存' -or $today.reflection -cne $longBody){throw 'Planner close did not persist changes'}
   $navToday.PerformClick()
   $dayKey=TodayKey
   $nextKey=NextPlanDay $dayKey
   $oldEnd=[datetime]::UtcNow.AddDays(-2).Ticks.ToString()
   $fixture=@(foreach($n in 1..7){
     [pscustomobject]@{id="p$n";title="旧计划$n";sortOrder=$n;plannedDate="2001-01-0$n";focusMins=10;done=$false;end=$oldEnd;hasDeadline=($n -eq 1);leads=@(15);subtasks=@(@{t='继续';d=$false});goalId='keep'}
   })
   $fixture+=@(
     [pscustomobject]@{id='done';title='已完成';done=$true;plannedDate='2001-01-01';end=$oldEnd;leads=@()}
     [pscustomobject]@{id='invalid';title='无效';plannedDate='2001-02-29';end=$oldEnd;leads=@()}
     [pscustomobject]@{id='empty';title='空';plannedDate='';end=$oldEnd;leads=@()}
     [pscustomobject]@{id='late';title='仅逾期';end=$oldEnd;leads=@(30)}
     [pscustomobject]@{id='next';title='明天';plannedDate=$nextKey;focusMins=30;end=$oldEnd;leads=@()}
   )
   WriteRecords $fixture
   $tFltBtns[5].PerformClick()
   if(!$tEmpty.Visible -or !$reviewPrevious.Visible -or $reviewPrevious.Text -notlike '之前未完成 7 项*' -or $reviewPrevious.Bottom -gt $tEmpty.Top){throw 'Empty Today review failed'}
   $fixture+=[pscustomobject]@{id='now';title='今天';plannedDate=$dayKey;focusMins=40;end=$oldEnd;leads=@()}
   WriteRecords $fixture
   $script:beforeReview=[IO.File]::ReadAllText($db)
   $tFltBtns[0].PerformClick()
   $taskList.SelectedIndex=0
   SetCaptureOpen $true
   $initialSize=$form.Size
   foreach($size in @([Drawing.Size]::new(1024,750),$initialSize)){
     $form.Size=$size
     $form.Refresh()
     CheckWorkspaceLayout
     CheckFocusArt
     if(!$reviewPrevious.Visible -or !$stepBar.Visible -or $reviewPrevious.Top -le $tSep.Bottom -or $reviewPrevious.Bottom -gt $taskList.Top -or $taskList.Bottom -gt $stepBar.Top -or $reviewPrevious.Width -ne $taskList.Width){throw 'Review overlaps capture, steps or list'}
   }
   $deckToggle.PerformClick()
   if(!$deckPanel.Visible -or $reviewPrevious.Bottom -gt $deckPanel.Top -or $deckMeta.Bottom -gt $deckPanel.Height -or $deckPanel.Bottom -gt $stepBar.Top){throw 'Review overlaps compact deck'}
   $deckToggle.PerformClick()
   SetCaptureOpen $false
   $script:cancelReview=$true
   $reviewPrevious.PerformClick()
   if([IO.File]::ReadAllText($db) -cne $script:beforeReview){throw 'Cancel changed tasks'}
   $tFltBtns[5].PerformClick()
   $script:cancelReview=$false
   $reviewPrevious.PerformClick()
   $expected=$script:beforeReview | ConvertFrom-Json
   $expected[0].plannedDate=$nextKey
   foreach($n in 1..6){$expected[$n].plannedDate=$dayKey}
   $live=[IO.File]::ReadAllText($db)
   $actualRows=$live | ConvertFrom-Json
   if($actualRows.Count -ne $expected.Count){throw 'Lost task records'}
   for($i=0;$i -lt $expected.Count;$i++){
     $want=ConvertTo-Json -InputObject $expected[$i] -Depth 8 -Compress
     $got=ConvertTo-Json -InputObject $actualRows[$i] -Depth 8 -Compress
     if($want -cne $got){throw "Row $i expected $want got $got"}
   }
   if($reviewPrevious.Visible -or $script:shown.Count -ne 7){throw "Stale view previous=$script:previousCount today=$($script:shown.Count) filter=$script:taskFilter"}
   $yesterday=[datetime]::Today.AddDays(-1).ToString('yyyy-MM-dd',[Globalization.CultureInfo]::InvariantCulture)
   WriteRecords @([pscustomobject]@{id='candidate';title='WorkCandidate';plannedDate=$yesterday;done=$false;end=$oldEnd;leads=@()})
   $script:preAudit=[IO.File]::ReadAllText($db)
   ShowWorkAuditDialog $form
   Write-Host "WINFORMS_PASS workspace=ok review=ok task=3 deck=ok check=ok click=ok drag=ok themes=$($thBtns.Count) journal_chars=$($longBody.Length) planner=ok"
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
