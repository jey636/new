$ErrorActionPreference='Stop'
$env:LOCALAPPDATA = Join-Path $env:RUNNER_TEMP 'trial'
$dir=Join-Path $env:LOCALAPPDATA 'GrowPersonal'
[void](New-Item -ItemType Directory -Force $dir)
$raw=[IO.File]::ReadAllText((Resolve-Path 'trial/windows/Grow.cmd'))
$ps=$raw.Substring($raw.LastIndexOf('#--GROW-PS--')+12)
$path=Join-Path $dir 'Grow.ps1'
$demo=@'
 function Capture($name){
  $form.Refresh()
  [Windows.Forms.Application]::DoEvents()
  $bmp=New-Object Drawing.Bitmap($form.ClientSize.Width,$form.ClientSize.Height)
  $form.DrawToBitmap($bmp,[Drawing.Rectangle]::new(0,0,$bmp.Width,$bmp.Height))
  $bmp.Save((Join-Path $env:GITHUB_WORKSPACE "$name.png"),[Drawing.Imaging.ImageFormat]::Png)
  $bmp.Dispose()
 }
 $form.Show()
 $tasks=@()
 foreach($n in @(44,-27,68,0)){
  $tasks += [pscustomobject]@{id="demo$n";end=[datetime]::UtcNow.AddMinutes($n).Ticks.ToString();hasDeadline=$n -ne 0;done=$false;title=$(switch($n){44{'把读完的书写成一页笔记'} -27{'沿着河岸慢跑，顺路买一束花'} 68{'读一章书，记录自己对这一章的看法，并找一个能和生活联系起来的例子'} 0{'整理桌上的资料'}});topic='行动';slot='day';leads=@();focused=$n -eq 44}
 }
 $tasks[0]|Add-Member -NotePropertyName subtasks -NotePropertyValue @([pscustomobject]@{t='选好章节';d=$true},[pscustomobject]@{title='摘下打动我的三句话';done=$false},[pscustomobject]@{t='写下自己的理解';d=$false})
 WriteRecords $tasks
 RefreshToday
 if($script:shown.Count -ne 4){throw 'task count'}
 $taskList.SelectedIndex=0
 $focusToggle.PerformClick()
 $quickTitle.Text='把刚才的想法发给同事'
 $quickNext.PerformClick()
 if(!$script:focusRunning -or !$script:shown[0].focused -or $script:shown[1].title -ne '把刚才的想法发给同事'){throw 'queue capture'}
 $quickTitle.Text='整理这周的手记'
 $quickEnd.PerformClick()
 if($script:shown[-1].title -ne '整理这周的手记' -or $script:shown[-1].hasDeadline){throw 'queue append'}
 $taskList.SelectedIndex=0
 $due=$script:shown[0].end
 $actPlan.PerformClick()
 $taskList.SelectedIndex=2
 $actPlan.PerformClick()
 $tFltBtns[5].PerformClick()
 if($script:shown.Count -ne 2 -or $script:shown[0].end -ne $due -or !$script:focusRunning -or $planTime.Text -notlike '*50 分钟*'){throw 'today filter or deadline'}
 $taskList.SelectedIndex=0
 if(!$stepBar.Visible -or $stepText.Text -notlike '*三句话*' -or $taskList.Bottom -ge $stepBar.Top){throw 'desktop step UI'}
 $stepNext.PerformClick()
 if(!$stepUndo.Visible -or $stepText.Text -notlike '*自己的理解*' -or $stepCount.Text -notlike '*2 / 3*'){throw 'desktop step advance'}
 Capture 'steps-desktop'
 $stepNext.PerformClick()
 if($stepNext.Visible -or !$stepUndo.Visible -or $script:shown[0].done){throw 'last step closed task'}
 $stepUndo.PerformClick()
 if(!$stepNext.Visible -or $stepUndo.Visible -or !$script:focusRunning -or $script:shown[0].end -ne $due){throw 'undo changed task timing'}
 Write-Host 'STEP_DESKTOP_OK'
 $stepCount.PerformClick()
 if(!$script:checklistOk -or !$script:focusRunning -or $script:shown[0].end -ne $due -or $stepNext.Visible -or $script:shown[0].done){throw 'nonlinear checklist'}
 $stepCount.PerformClick()
 if(!$stepNext.Visible -or $stepText.Text -notlike '*自己的理解*' -or $stepUndo.Visible){throw 'reopen checklist'}
 Write-Host 'CHECKLIST_DESKTOP_OK'
 Capture 'day-desktop'
 $taskList.SelectedIndex=1
 $actPlan.PerformClick()
 if($script:shown.Count -ne 1 -or $planTime.Text -notlike '*25 分钟*'){throw 'remove from day'}
 $quickTitle.Text='出门前拿上书'
 $quickNext.PerformClick()
 if($script:shown.Count -ne 2 -or $script:shown[1].title -ne '出门前拿上书' -or $script:shown[0].end -ne $due -or !$script:focusRunning){throw 'today quick capture'}
 $tFltBtns[0].PerformClick()
 $taskList.SelectedIndex=0
 Capture 'desktop'
 function RaiseMouse([string]$name,[int]$x,[int]$y){
  $method=[Windows.Forms.Control].GetMethod('OnMouse'+$name,[Reflection.BindingFlags]'NonPublic,Instance')
  $ev=[Windows.Forms.MouseEventArgs]::new([Windows.Forms.MouseButtons]::Left,1,$x,$y,0)
  [void]$method.Invoke($taskList,@($ev))
 }
 function SimulateMove([int]$from,[int]$to,[bool]$captureShot){
  $taskList.SelectedIndex=$from
  $x=$taskList.ClientSize.Width-21
  $y1=$taskList.GetItemRectangle($from).Top+28
  $y2=$taskList.GetItemRectangle($to).Top+28
  RaiseMouse Down $x $y1
  $taskList.SelectedIndex=$to
  RaiseMouse Move $x $y2
  if($captureShot){
   if(!$script:taskDrag.active -or $script:taskDrag.target -ne $to){throw 'no drop preview'}
   $preview=New-Object Drawing.Bitmap($form.ClientSize.Width,$form.ClientSize.Height)
   $form.DrawToBitmap($preview,[Drawing.Rectangle]::new(0,0,$preview.Width,$preview.Height))
   $preview.Save((Join-Path $env:GITHUB_WORKSPACE 'drag-desktop.png'),[Drawing.Imaging.ImageFormat]::Png)
   $preview.Dispose()
   if(!$script:taskDrag.active){throw 'preview interrupted drag'}
  }
  RaiseMouse Click 16 $y2
  RaiseMouse Up $x $y2
  if($taskList.Capture){$taskList.Capture=$false}
 }
 $beforeIds=@($script:shown.id)
 SimulateMove 1 3 $true
 if($script:shown[0].id -ne $beforeIds[0] -or $script:shown[1].id -ne $beforeIds[2] -or $script:shown[2].id -ne $beforeIds[3] -or $script:shown[3].id -ne $beforeIds[1]){throw 'drag rotation'}
 SimulateMove 3 1 $false
 SimulateMove 1 0 $false
 if(($script:shown.id -join ',') -ne ($beforeIds -join ',') -or @($script:shown|Where-Object {$_.done}).Count){throw 'drag moved pinned or accidentally checked item'}
 $findTask.Text='NO_MATCH'
 LocateFocus
 if($taskList.SelectedIndex -ne 0 -or !$script:focusRunning -or $findTask.Text -or !$script:shown[0].focused){throw 'return to focus'}
 if($focusStrip.Bottom -gt $capRest.Top -or $capRest.Bottom -gt $tFltPanel.Top){throw 'overlap'}
 ApplyTheme 'night'
 Capture 'desktop-night'
 ApplyTheme 'xuan'
 Write-Host 'DESKTOP_DRAG_OK'
 $findTask.Text='一'
 if($script:shown.Count -lt 3){throw 'title search'}
 $taskList.SelectedIndex=2
 $moving=$script:shown[2].id
 $actUp.PerformClick()
 if($script:shown[1].id -ne $moving -or !$script:focusRunning){throw 'move under search changed focus'}
 Capture 'search'
 $actDown.PerformClick()
 $findTask.Text='NO_MATCH'
 if($script:shown.Count -or !$tEmpty.Visible){throw 'empty search'}
 $findClear.PerformClick()
 if(!$script:shown.Count){throw 'clear search'}
 $taskList.SelectedIndex=0
 Write-Host 'FILTER_OK'
 $savedJson=[IO.File]::ReadAllText($db)
 $planOpen.PerformClick()
 if(!$script:cancelPlanProof -or [IO.File]::ReadAllText($db) -cne $savedJson){throw 'plan cancel wrote data'}
 $planOpen.PerformClick()
 $plannedRow=@(Records|Where-Object {$_.id -eq 'demo-27'})[0]
 if(!$script:savePlanProof -or $plannedRow.plannedDate -ne (NextPlanDay (TodayKey)) -or !$script:focusRunning -or $script:shown[0].end -ne $due){throw 'plan save or timer'}
 $tFltBtns[0].PerformClick()
 $taskList.SelectedIndex=0
 Write-Host 'PLANNER_UI_OK'
 $before=$taskList.Size
 $form.ClientSize=New-Object Drawing.Size(1140,800)
 [Windows.Forms.Application]::DoEvents()
 if($taskList.Width -le $before.Width -or $taskList.Height -le $before.Height){throw 'resize'}
 SetCaptureOpen $true
 if($taskList.Bottom -ge $actBar.Top){throw 'list overlaps toolbar'}
 SetCaptureOpen $false
 if($taskList.Bottom -ne $stepBar.Top-8){throw 'collapsed list height'}
 Capture 'wide'
 $form.ClientSize=New-Object Drawing.Size(920,668)
 $focusToggle.PerformClick()
 $tFltBtns[4].PerformClick()
 if($script:shown.Count -ne 1){throw 'filter overdue'}
 $taskList.SelectedIndex=0
 ToggleSelectedTask
 if(!$script:justDone -or $script:shown.Count -ne 0){throw 'mark done'}
 if($capRestLbl.Text -notlike '*今天完成了 1 项*'){throw 'missing completion time'}
 $doneBannerUndo.PerformClick()
 if($capRestLbl.Text -like '*今天完成了*'){throw 'undo review'}
 if($script:shown.Count -ne 1){throw 'undo'}
 WriteExperiences @([pscustomobject]@{title='风吹过来的时候';body='傍晚没有戴耳机，走了平时那条路。桥下有人在练萨克斯，曲子断断续续，风却把每个音都送了过来。我在栏杆边多站了一会儿。';topic='觉察';date='2026-12-13';mood='轻盈';range='17:10-17:35';fromTask='沿着河岸散步'},[pscustomobject]@{title='在页边写字';body='以前总怕把书弄脏，今天第一次在空白处写了一个问号。后来翻到下一章，竟然找到了答案。';topic='阅读';date='2026-12-12';mood='平和';range='09:10-09:25'})
 SwitchTab 'journal'
 Capture 'desktop-journal'
 $expList.SelectedIndex=0
 $jRead.PerformClick()
 if($expList.Visible -or !$readBody.Visible -or !$reader.Visible -or $readPrev.Enabled -or !$readNext.Enabled){throw 'missing reader controls'}
 Capture 'desktop-reader'
 $original=$readBody.Text
 $readLarger.PerformClick()
 if($readBody.Font.Size -ne 14){throw 'font increase'}
 $readSmaller.PerformClick()
 $readNext.PerformClick()
 if($readBody.Text -eq $original -or $readNext.Enabled){throw 'page boundary'}
 $readPrev.PerformClick()
 if($readBody.Text -ne $original){throw 'previous page'}
 $readBack.PerformClick()
 if(!$expList.Visible -or $reader.Visible -or $expList.SelectedIndex -ne 0){throw 'return to feed'}
 $jSearchBox.Text='轻盈'
 if($script:expShown.Count -ne 1){throw 'mood filter'}
 $expList.SelectedIndex=0;$jRead.PerformClick()
 if($readPrev.Enabled -or $readNext.Enabled -or $readBody.Text -ne $original){throw 'reader escaped mood filter'}
 $readBack.PerformClick()
 Write-Host 'READING_OK'
 $jSearchBox.Clear()
 $script:storyTest=0
 $script:bodyText='  傍晚没有戴耳机，走了平时那条路。'+[Environment]::NewLine+[Environment]::NewLine+'桥下有人在练萨克斯，曲子断断续续，风却把每个音都送了过来。'+[Environment]::NewLine+'我在栏杆边多站了一会儿。'+[Environment]::NewLine+[Environment]::NewLine+'这大概就是我喜欢散步的原因。'+[Environment]::NewLine
 ShowExpDialog $null
 if($script:storyTest -ne 1 -or $jNewBtn.Text -ne '继续草稿'){throw 'missing new draft'}
 ShowExpDialog $null
 if($script:storyTest -ne 2 -or $jNewBtn.Text -ne '＋ 写手记' -or @(LoadExperiences)[0].body -cne $script:bodyText){throw 'missing story'}
 $script:storyId=@(LoadExperiences)[0].id
 ShowExpDialog @(LoadExperiences)[0]
 if($script:storyTest -ne 3 -or !(Test-Path (JournalDraftPath $script:storyId))){throw 'edit draft lost'}
 ShowExpDialog @(LoadExperiences)[0]
 if($script:storyTest -ne 4 -or (Test-Path (JournalDraftPath $script:storyId)) -or @(LoadExperiences)[0].body -cne $script:bodyText){throw 'discard affected saved entry'}
 Write-Host 'WINDOWS_WRITING_OK'
 SwitchTab 'today'
 ShowTaskDialog $null
 $savedTask=@(Records|Where-Object {$_.title -eq '出门散步'})[0]
 if(!$savedTask -or $savedTask.subtasks.Count -ne 3 -or $savedTask.subtasks[0].t -ne '带好水杯' -or $savedTask.hasDeadline){throw 'new checklist not saved'}
 $advanced=SetTaskStep $savedTask 0 $true
 RefreshToday
 ShowTaskDialog $advanced
 $savedTask=@(Records|Where-Object {$_.title -eq '出门散步'})[0]
 if($savedTask.subtasks.Count -ne 4 -or !$savedTask.subtasks[1].d -or $savedTask.subtasks[0].d -or $savedTask.subtasks[2].d){throw 'progress lost after editing'}
 $script:editorProof=$true
 $stepCount.PerformClick()
 $savedTask=@(Records|Where-Object {$_.title -eq '出门散步'})[0]
 if(!$script:duplicateProof -or $savedTask.subtasks[1].d -or !$savedTask.subtasks[2].d -or $savedTask.done){throw 'edit with duplicates'}
 Write-Host 'EDIT_CHECKLIST_OK'
 $form.Close()
 Write-Host 'WINDOWS_PREVIEW_OK'
'@
$ps=$ps.Replace('[void]$form.ShowDialog()', $demo).Replace('try{$swept=Sweep $script:rows;', 'try{$swept=0;')
$storyHarness=@'
  function CaptureStory($name){
   $d.Refresh()
   $bmp=New-Object Drawing.Bitmap($d.Width,$d.Height)
   $d.DrawToBitmap($bmp,[Drawing.Rectangle]::new(0,0,$d.Width,$d.Height))
   $bmp.Save((Join-Path $env:GITHUB_WORKSPACE ($name+'.png')),[Drawing.Imaging.ImageFormat]::Png)
   $bmp.Dispose()
  }
  $d.Add_Shown({
   try{
    if(!$script:storyTest){
     $tbTitle.Text='风吹过来的时候';$tbBody.Text=$script:bodyText
     $showDetails.PerformClick()
     if(!$cbMd.Visible -or $pad.Bottom -gt $photoHint.Top){throw 'metadata layout'}
     $cbMd.SelectedItem='轻盈'
     $showDetails.PerformClick()
     $showIndex.PerformClick()
     if($sectionList.Items.Count -ne 4){throw 'index count'}
     $findLine.Text='桥下'
     if($sectionList.Items.Count -ne 1){throw 'search match'}
     JumpSection
     if($tbBody.SelectionStart -ne $tbBody.Text.IndexOf('桥下')){throw 'wrong offset'}
     Start-Sleep -Milliseconds 660
     [Windows.Forms.Application]::DoEvents()
     if(!$docState.stored){throw 'autosave timer'}
     $script:storyTest=1;$btnCan.PerformClick()
    }elseif($script:storyTest -eq 1){
     if($tbBody.Text -cne $script:bodyText -or $tbBody.SelectionStart -ne $tbBody.Text.IndexOf('桥下') -or $cbMd.Text -ne '轻盈'){throw 'restore failed'}
     CaptureStory 'editing'
     $showIndex.PerformClick()
     CaptureStory 'index'
     $goEnd.PerformClick()
     if($tbBody.SelectionStart -ne $tbBody.TextLength){throw 'end failed'}
     $script:storyTest=2;$btnSave.PerformClick()
    }elseif($script:storyTest -eq 2){
     $tbBody.AppendText('未保存')
     $script:storyTest=3;$btnCan.PerformClick()
    }else{
     if(!$tbBody.Text.EndsWith('未保存')){throw 'lost edit'}
     $script:storyTest=4;$btnDrop.PerformClick()
    }
   }catch{Write-Host $_.Exception.ToString();$script:storyTest=-1;$docState.discard=$true;$d.Close()}
  })
'@
$insert='$result=$d.ShowDialog($form)'
$ps=$ps.Replace($insert,$storyHarness+[Environment]::NewLine+'   '+$insert)
$ps=$ps.Replace("if([Windows.Forms.MessageBox]::Show(`$d,'放弃草稿？已保存的手记不会改变。','放弃草稿','YesNo','Question','Button2') -ne 'Yes'){return}",'')
$editTest=@'
  $d.Add_Shown({
   if(!$old){
    $tbTitle.Text='出门散步'
    $deadlineBox.Checked=$false
    $tbSteps.Lines=@('带好水杯','带好水杯','走一圈')
   }else{
    $tbSteps.Lines=@('穿好鞋','带好水杯','带好水杯','走一圈')
    [Windows.Forms.Application]::DoEvents()
    $bmp=New-Object Drawing.Bitmap($d.Width,$d.Height)
    $d.DrawToBitmap($bmp,[Drawing.Rectangle]::new(0,0,$d.Width,$d.Height))
    $bmp.Save((Join-Path $env:GITHUB_WORKSPACE 'steps-editor.png'),[Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
   }
   $btnOk.PerformClick()
   if($d.Visible){$d.Close()}
  })
'@
$needle='if($d.ShowDialog($form) -eq [Windows.Forms.DialogResult]::OK){SwitchTab'
$ps=$ps.Replace($needle,$editTest+[Environment]::NewLine+$needle)
$panelTest=@'
  $sheet.Add_Shown({
   try{
    if($script:editorProof){
     $items.Controls[2].Checked=$true
     $items.Controls[1].Checked=$false
     $script:duplicateProof=$true
    }elseif(!$script:checklistOk){
     $items.Controls[2].Checked=$true
     if($counter.Text -notlike '*3 / 3*'){throw 'count after click'}
     $items.Controls[1].Checked=$false
     [Windows.Forms.Application]::DoEvents()
     $bmp=New-Object Drawing.Bitmap($sheet.Width,$sheet.Height)
     $sheet.DrawToBitmap($bmp,[Drawing.Rectangle]::new(0,0,$sheet.Width,$sheet.Height))
     $bmp.Save((Join-Path $env:GITHUB_WORKSPACE 'checklist-desktop.png'),[Drawing.Imaging.ImageFormat]::Png)
     $bmp.Dispose()
     $items.Controls[1].Checked=$true
     $script:checklistOk=$true
    }else{
     $items.Controls[2].Checked=$false
    }
   }catch{Write-Host $_.Exception.ToString()}finally{$sheet.Close()}
  })
'@
$needle='try{[void]$sheet.ShowDialog($form)}'
$ps=$ps.Replace($needle,$panelTest+[Environment]::NewLine+$needle)
$planTest=@'
  $planner.Add_Shown({
   try{
    if(!$nextPage.Enabled){throw 'paging unavailable'}
    $nextPage.PerformClick()
    if($view.offset -ne 6){throw 'paging failed'}
    $prevPage.PerformClick()
    $queryBox.Text='花'
    if($view.rows.Count -ne 1){throw 'plan search'}
    $slots[0].choices[1].PerformClick()
    if($totals[1].Text -notlike '*25 分钟*' -or $advice.Text -notlike '1 项安排*'){throw 'late plan warning'}
    $queryBox.Clear()
    $totals[1].PerformClick()
    if($view.rows.Count -ne 1){throw 'day filter'}
    $totals[1].PerformClick()
    if(!$script:cancelPlanProof){
     $script:cancelPlanProof=$true
     $dismissPlan.PerformClick()
    }else{
     [Windows.Forms.Application]::DoEvents()
     $bmp=New-Object Drawing.Bitmap($planner.Width,$planner.Height)
     $planner.DrawToBitmap($bmp,[Drawing.Rectangle]::new(0,0,$planner.Width,$planner.Height))
     $bmp.Save((Join-Path $env:GITHUB_WORKSPACE 'two-days-desktop.png'),[Drawing.Imaging.ImageFormat]::Png)
     $bmp.Dispose()
     $script:savePlanProof=$true
     $savePlan.PerformClick()
    }
   }catch{Write-Host $_.Exception.ToString();$planner.Close()}
  })
'@
$needle='if($planner.ShowDialog($form)'
$ps=$ps.Replace($needle,$planTest+[Environment]::NewLine+$needle)
[IO.File]::WriteAllText($path,$ps,[Text.UTF8Encoding]::new($true))
& $path
