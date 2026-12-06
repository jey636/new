/* 向内生长 · 结束时间与多次提醒（待接入网站）
 * 在 app.js 之前以 defer 加载。validState 对每条任务调用 validDeadline(task.deadline)。
 * 任务详情提供 data-action="deadline-open" 和 data-id。点击与表单事件分别委托给
 * handleDeadlineAction(action, id, el) 与 handleDeadlineSubmit(form, data, event.submitter)。
 * 在现有提醒循环、首次渲染及页面重新可见时调用 checkDeadlineAlerts()。
 * 网页关闭后由用户导入的系统日历日程提醒。提醒次数取决于日历客户端。
 */
/* A deadline uses an absolute instant. Reminder offsets are minutes before it. */
const deadlinePresets = [10, 30, 60, 1440];
const deadlineMinute = 60000;
function validDeadline(value) {
 if (value === undefined || value === null) return true;
 return typeof value === 'object' && Number.isSafeInteger(value.endAt) && value.endAt > 0 && value.endAt <= 253402300799999
  && Array.isArray(value.leads) && value.leads.length <= 8 && new Set(value.leads).size === value.leads.length
  && value.leads.every(n => Number.isInteger(n) && n >= 1 && n <= 525600)
  && Array.isArray(value.seen) && new Set(value.seen).size === value.seen.length && value.seen.every(n => value.leads.includes(n))
  && Number.isSafeInteger(value.revision) && value.revision >= 0;
}
function deadlineOffsetLabel(n) {
 if (n%1440===0) return n/1440+' 天';
 if (n%60===0) return n/60+' 小时';
 return n+' 分钟';
}
function deadlineDateLabel(at) {
 return new Date(at).toLocaleString('zh-CN',{year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hour12:false});
}
function deadlineLabel(task) {
 const d=task?.deadline;
 return d ? '结束于 '+deadlineDateLabel(d.endAt)+(d.leads.length?' · '+d.leads.length+' 次提前提醒':'') : '';
}
function deadlineFields(d, embedded=false) {
 const selected=d?.leads || [10];
 const custom=selected.filter(n=>!deadlinePresets.includes(n)).join(', ');
 const body=`<div class="stack deadline-fields"><div class="field"><label>结束时间<input type="datetime-local" name="deadlineEnd" value="${d?personalLocalDateTime(d.endAt):''}" ${embedded?'':'required'}></label></div>
  <fieldset><legend>提前多久提醒（可多选）</legend><div class="deadline-options">${deadlinePresets.map(n=>`<label><input type="checkbox" name="deadline-${n}" ${selected.includes(n)?'checked':''}>提前 ${deadlineOffsetLabel(n)}</label>`).join('')}</div></fieldset>
  <div class="field"><label>自定义提前分钟数<input name="deadlineCustom" type="text" maxlength="100" value="${custom}" placeholder="例如 5, 90"></label><small class="form-help">用逗号分隔，合计最多 8 次。已经过去的提醒时间会跳过。</small></div></div>`;
 return embedded?`<details class="deadline-disclosure"><summary>结束时间与提前提醒（可选）</summary>${body}</details>`:body;
}
function readDeadline(data, old, optional=false) {
 if(!data.deadlineEnd && optional)return null;
 const end=new Date(data.deadlineEnd);
 const endAt=end.getTime();
 if(!Number.isFinite(endAt)||personalLocalDateTime(endAt)!==data.deadlineEnd||endAt<=Date.now())throw Error('请选择将来的有效结束时间。');
 const raw=(data.deadlineCustom||'').trim();
 const custom=raw?raw.split(/[，,、;；\s]+/).filter(Boolean):[];
 if(custom.some(v=>!/^\d+$/.test(v)))throw Error('自定义提醒请输入整数分钟，可用逗号分隔。');
 const leads=[...new Set([...deadlinePresets.filter(n=>data['deadline-'+n]==='on'),...custom.map(Number)])].sort((a,b)=>b-a);
 const deadline={endAt,leads,seen:leads.filter(n=>endAt-n*deadlineMinute<=Date.now() || (old?.endAt===endAt && old.seen.includes(n))),revision:(old?.revision||0)+1};
 if(!validDeadline(deadline))throw Error('最多设置 8 次提醒，每次提前 1 至 525600 分钟。');
 return deadline;
}
function snoozeDeadline(deadline, deltaMinutes, now = Date.now()) {
 if (!deadline || typeof deadline !== 'object' || !validDeadline(deadline)) throw Error('无效的结束时间设置。');
 if (!Number.isInteger(deltaMinutes) || deltaMinutes < 1 || deltaMinutes > 10080) throw Error('顺延分钟数需为 1 至 10080 的整数。');
 if (!Number.isFinite(now)) throw Error('无效的当前时间。');
 const endAt = Math.max(deadline.endAt, now) + deltaMinutes * deadlineMinute;
 const leads = [...new Set(deadline.leads)].sort((a, b) => b - a);
 const prevSeen = new Set(deadline.seen);
 const seen = leads.filter(n => prevSeen.has(n) && endAt - n * deadlineMinute <= now);
 const next = { endAt, leads, seen, revision: deadline.revision + 1 };
 if (!validDeadline(next)) throw Error('顺延后的结束时间超出有效范围。');
 return next;
}
function deadlineForm(id){
 const task=state.tasks.find(t=>t.id===id);if(!task||task.done)return;
 openModal('结束时间与提醒',`<form data-form="deadline" data-id="${esc(id)}"><div class="modal-body stack"><h3>${esc(task.title)}</h3>${deadlineFields(task.deadline)}<p class="form-help">关闭网站后也需要提醒？选择「保存并添加到日历」，打开下载的文件，在系统日历中确认添加，并允许日历通知。修改时间或完成任务后，请同步更新或删除日历中的旧日程。</p><p class="deadline-error" role="alert"></p></div><div class="modal-actions">${task.deadline?'<button class="text-button" type="button" data-action="deadline-remove" data-id="'+esc(id)+'">清除结束时间</button>':''}<button type="submit" class="secondary">仅保存</button><button type="submit" class="primary" data-calendar-export>保存并添加到日历</button></div></form>`,true);
}
function persistDeadline(task, deadline) {
 const next={...state,tasks:state.tasks.map(t=>t.id===task.id?{...t,deadline}:t)};
 if(!validState(next))throw Error('提醒未保存，请检查日期和提醒时间。');
 try{localStorage.setItem('grow-personal-v1',JSON.stringify(next));}catch{throw Error('浏览器空间不足，提醒未保存。');}
 state=next;storageAvailable=true;return next.tasks.find(t=>t.id===task.id);
}
function handleDeadlineSubmit(form,data,submitter) {
 if(form.dataset.form!=='deadline')return false;
 const task=state.tasks.find(t=>t.id===form.dataset.id);if(!task||task.done){closeModal();return true;}
 try{
  const schedule=readDeadline(data,task.deadline);
  const calendar=submitter?.hasAttribute('data-calendar-export');
  if(calendar && !schedule.leads.some(n=>schedule.endAt-n*deadlineMinute>Date.now()))throw Error('要添加日历提醒，请至少选择一次尚未到点的提前提醒。');
  const saved=persistDeadline(task,schedule);closeModal();render();checkTaskReminders();
  if(calendar)exportDeadlineCalendar(saved);else toast('结束时间已保存。');
 }catch(err){const out=form.querySelector('.deadline-error');if(out)out.textContent=err.message;else toast(err.message);}
 return true;
}
function handleDeadlineAction(action,id,el) {
 if(action==='deadline-open'){deadlineForm(id);return true;}
 if(action==='deadline-calendar'){const task=state.tasks.find(t=>t.id===id);if(task?.deadline&&!task.done)exportDeadlineCalendar(task);return true;}
 if(action==='deadline-remove'){
  const task=state.tasks.find(t=>t.id===id);
  if(task)try{persistDeadline(task,null);closeModal();render();checkTaskReminders();toast('已清除网站提醒。已添加到日历的日程请在日历中删除。');}catch(err){toast(err.message);}
  return true;
 }
 if(action==='deadline-snooze'){
  const task=state.tasks.find(t=>t.id===id);
  if(task&&!task.done&&task.deadline)try{
   const minutes=Number(el?.dataset?.minutes||30);
   persistDeadline(task,snoozeDeadline(task.deadline,minutes));
   render();checkTaskReminders();
  }catch(err){toast(err.message);}
  return true;
 }
 if(action==='deadline-seen'){
  const task=state.tasks.find(t=>t.id===id),lead=Number(el.dataset.lead);
  if(task?.deadline?.leads.includes(lead))try{
   const passed=task.deadline.leads.filter(n=>task.deadline.endAt-n*deadlineMinute<=Date.now());
   persistDeadline(task,{...task.deadline,seen:[...new Set([...task.deadline.seen,...passed])]});
   checkTaskReminders();
  }catch(err){toast(err.message);}
  return true;
 }
 return false;
}
function checkDeadlineAlerts(now=Date.now()){
 let item=null;
 for(const task of state.tasks){
  if(!task.deadline||task.done)continue;
  for(const lead of task.deadline.leads){
   const at=task.deadline.endAt-lead*deadlineMinute;
   if(at<=now&&!task.deadline.seen.includes(lead)&&(!item||at<item.at))item={task,lead,at};
  }
 }
 let box=document.getElementById('deadline-alert');
 if(!item||document.hidden||!document.getElementById('task-reminder')?.hidden&&document.getElementById('task-reminder')){if(box)box.hidden=true;return;}
 if(!box){box=document.createElement('aside');box.id='deadline-alert';box.className='personal-reminder-alert';box.setAttribute('role','alert');document.body.appendChild(box);}
 const {task,lead}=item,key=task.id+':'+task.deadline.endAt+':'+lead;
 if(!box.hidden&&box.dataset.key===key)return;
 box.hidden=false;box.dataset.key=key;
 box.innerHTML=`<div class="personal-alert-head"><span>${icon('clock')}结束时间提醒</span></div><strong>${esc(task.title)}</strong><p>${task.deadline.endAt<=now?'已到结束时间':'将于 '+deadlineDateLabel(task.deadline.endAt)+' 结束'}</p><div class="personal-alert-actions"><button class="secondary" data-action="personal-view" data-id="${esc(task.id)}">查看任务</button><button class="primary" data-action="deadline-seen" data-id="${esc(task.id)}" data-lead="${lead}">知道了</button></div>`;
}
// iCalendar requires CRLF and limits each physical line to 75 octets.
function deadlineFold(line){
 const encoder=new TextEncoder(),parts=[];let current='',bytes=0;
 for(const cp of line){const n=encoder.encode(cp).length;if(bytes+n>75){parts.push(current);current=' ';bytes=1;}current+=cp;bytes+=n;}
 parts.push(current);return parts.join('\r\n');
}
function deadlineICSText(value){return value.replace(/[\x00-\x09\x0b\x0c\x0e-\x1f\x7f]/g,'').replace(/\\/g,'\\\\').replace(/\r\n?|\n/g,'\\n').replace(/([,;])/g,'\\$1');}
function deadlineCalendarText(task,now=Date.now()){
 const d=task.deadline,stamp=at=>new Date(at).toISOString().replace(/[-:]/g,'').replace(/\.\d{3}Z$/,'Z');
 const title=deadlineICSText(task.title);
 const lines=['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Grow Personal//Task deadlines//ZH-CN','CALSCALE:GREGORIAN','BEGIN:VEVENT','UID:'+encodeURIComponent(task.id)+'@grow-personal','DTSTAMP:'+stamp(now),'SEQUENCE:'+d.revision,'DTSTART:'+stamp(d.endAt),'SUMMARY:'+title+'（任务结束）','TRANSP:TRANSPARENT'];
 for(const n of d.leads.filter(n=>d.endAt-n*deadlineMinute>now))lines.push('BEGIN:VALARM','ACTION:DISPLAY','TRIGGER:-PT'+n+'M','DESCRIPTION:'+title+' · 提前 '+deadlineOffsetLabel(n),'END:VALARM');
 lines.push('END:VEVENT','END:VCALENDAR');
 return lines.map(deadlineFold).join('\r\n')+'\r\n';
}
function exportDeadlineCalendar(task){
 if(!task.deadline.leads.some(n=>task.deadline.endAt-n*deadlineMinute>Date.now())){toast('没有尚未到点的提前提醒。');return;}
 const blob=new Blob([deadlineCalendarText(task)],{type:'text/calendar;charset=utf-8'}),url=URL.createObjectURL(blob);
 const a=document.createElement('a');a.href=url;a.download='任务提醒-'+task.title.replace(/[\\/:*?"<>|\r\n]/g,'').slice(0,45)+'.ics';document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),60000);
 openModal('添加到系统日历',`<div class="modal-body stack"><strong>${esc(task.title)}</strong><p>已生成日历文件。打开文件并在你的日历中确认添加，再检查日程的提醒次数以及系统的日历通知权限。</p><p class="form-help">不同日历对多次提醒的支持有所不同。已添加的日程需在日历中更新或删除。</p></div><div class="modal-actions"><button class="secondary" data-action="deadline-calendar" data-id="${esc(task.id)}">重新下载</button><button class="primary" data-action="close-modal">完成</button></div>`);
}
