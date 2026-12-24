import {readFileSync} from 'node:fs';
const html=readFileSync(new URL('../index.html',import.meta.url),'utf8');
const engine=html.split('<script id="engine">')[1].split('</script>')[0];
const Archive=Function(engine+'\nreturn Archive')();
const day='2032-03-12';
const {review,report,audit}=Archive;
const check=(ok,msg)=>{if(!ok)throw Error(msg)};
const ingest=(x,base)=>review(JSON.stringify(x),day,base?JSON.stringify(base):'');
const csv='任务名称,主题,截止时间,提前分钟\r\n"读,书",行动,2032-03-12,"1,10"\r\n"读,书",,2032-03-13,\r\n"读,书",,2032-03-12,';
const one=review(csv,day);
check(one.stats.added===2&&one.stats.skipped===1,'same name, different due date');
const two=review(csv,day,JSON.stringify(one.data));
check(two.stats.added===0&&two.stats.skipped===3,'repeat import');
check(review(report(one.data,day,'csv'),day).data.tasks[0].reminders.join()==='1,10','csv round trip');
check(report({tasks:[{title:'=1+1'}]},day,'csv').includes("'=1+1"),'sheet formula');
const bad=source=>{try{review(source,day);return false}catch{return true}};
check(bad('{"tasks":')&&bad('任务名称,主题\n一,二,三'),'reject malformed');
const marker='NEVER_RETAIN';
const stash='B'.repeat(220);
const sample=ingest({
  tasks:[{id:'task_12345',title:'阅读',done:false,plannedDate:'2032-03-10',hasDeadline:false,end:1230000000000,token:marker},
         {id:'task_12345',topic:'学习'},{id:'empty',photos:[marker]},{title:marker,isDraft:true}],
  sessions:[{taskId:'task_12345',date:day,startedAt:'08:00:00',durationSec:0},
    {taskId:'task_12345',date:day,startedAt:'08:00:00',duration:0},
    {taskId:'task_12345',date:day,startedAt:'09:00:00',endedAt:'09:01:00',pauseSec:14,breakSec:7,offline:true}],
  experiences:[{taskId:'task_12345',date:day,body:'保留正文 '+marker+'@example.invalid /tmp/'+marker+' 继续 C:\\demo\\'+marker+' 还有 file:///'+marker+' 再看 content://'+marker+' 收尾 '+stash,attachments:[marker]},
    {id:'junk',body:'\u0000'+marker},{body:'sk-'+marker},{content:'头 data:image/png;base64,'+stash+' 尾'},
    {body:'密码：'+marker+'。保留'},{drafts:marker},{body:'正文',localPath:marker,filePath:marker}],
  dailyPlans:[{date:day,intention:'已存',blocks:[{title:'时间块',startMin:0,endMin:45}]}],
  longGoals:[{title:'里程碑',milestones:[{t:'第一章',d:false}]}],
  workAudit:[{date:day,kind:'draining',stage:'整理',weeklyMins:0,toolOrCause:'内部',note:'不外发'}],
  androidSchedule:[{title:marker}],cookie:marker,photoData:stash,drafts:[{body:marker}],media:marker
});
const data=sample.data;
check(sample.warning&&sample.stats.removed>=6,'risk notice and counter');
check(data.tasks.length===1&&data.tasks[0].completed===false&&!data.tasks[0].dueDate&&data.tasks[0].topic==='学习','task merge and false');
check(data.sessions.length===2&&data.sessions[0].duration===0&&data.sessions[1].duration===39,'active seconds');
for(const mode of ['daily','compare','weekly','json','csv']){
  const out=report(data,day,mode)+audit(sample);
  check(!out.includes(marker)&&!out.includes(stash),mode+' leak');
}
check(data.journals[0].content.includes('继续')&&data.journals[0].content.includes('[已剥离]'),'surrounding text');
check(report(data,day).includes('原计划 2032-03-10')&&report(data,day).includes('阅读｜39秒｜线下补录'),'rollover + focus link');
check(report(data,day).includes('00:00–00:45')&&report(data,day).includes('第一章'),'boundaries');
check(!/内部|不外发/.test(report(data,day,'compare'))&&report(data,day,'compare').includes('整理'),'external');
const again=ingest(data,data);
check(!again.stats.added&&!again.stats.conflicts,'idempotence');
const clash=ingest({plans:[{date:day,intention:'不同'}]},data);
check(clash.stats.conflicts===1&&clash.stats.skipped===1&&clash.data.plans[0].intention==='已存'&&audit(clash).includes('不同'),'plan conflict');
const journal=ingest({journals:[{id:'a',date:day,content:'字'.repeat(20)+'甲'},{id:'b',date:day,content:'字'.repeat(20)+'乙'},{id:'a',date:day,content:'别的'}]});
check(journal.data.journals.length===1,'journal id and prefix');
const speech=review('完成了阅读\n补录：抄写｜38秒｜图书馆\n亮屏 2小时\n读书 1小时 有效\n短片 30分钟 刷屏\n地图 5分钟\n触发点：晚饭后\n明天：校对\n明天：收尾\n上限：视频限时20分钟',day);
const daily=report(speech.data,day);
check(daily.includes('有效50%/刷屏25%')&&daily.includes('晚饭后')&&daily.includes('38秒'),'speech and explicit classification');
check(daily.includes('校对')&&daily.includes('视频限时20分钟')&&!daily.includes('收尾'),'tomorrow boundary');
const weekly=report({usage:[...speech.data.usage,{date:'2032-03-05',total:10800},{date:'2032-02-22',total:0,value:'过期'}]},day,'weekly');
check(weekly.split('\n').length===4&&weekly.includes('减少1小时')&&!weekly.includes('过期'),'week boundaries');
check(!report(speech.data,day,'compare').includes('图书馆'),'no private notes');
check(!report(ingest({workLedger:[{date:'2032-03-05',kind:'draining',stage:'过期'}]}).data,day,'compare').includes('过期'),'ledger boundary');
const mixed=review('今天完成了复习，专注了25分钟，刷视频40分钟。',day);
check(mixed.data.tasks[0].title==='复习'&&mixed.data.sessions[0].duration===1500&&mixed.data.usage[0].apps[0].duration===2400,'mixed speech');
const screen=review('屏幕使用时间\n3小时2分钟\n阅读\n45分钟\n视频\n1小时5分钟',day).data;
check(screen.usage[0].total===10920&&screen.usage[0].apps.length===2&&!report(screen,day).includes('%'),'OCR text lines without implied categories');
check(ingest({dailyPlans:{[day]:{intention:'复习'}}}).data.plans[0].date===day,'date map');
check(!audit(ingest({tasks:[{id:'test',title:'token='+marker}]},{tasks:[{id:'test',title:'之前'}]})).includes(marker),'conflict redaction');
check(!review('任务名称,草稿,密码\n版本核对,private,private',day).data.tasks[0].draft,'CSV private columns');
check(!JSON.stringify(review('草稿：未完成\n'+marker,day)).includes(marker),'multiline draft');
check(ingest({journals:[{content:'核对 /tmp/'+marker+'，继续记录。'}]}).data.journals[0].content==='核对 [已剥离]，继续记录。','punctuation after path');
check(!JSON.stringify(ingest({journals:[{content:'附注 password="'+marker+' '+marker+'" 继续。'}]})).includes(marker),'quoted credentials');

// Native backups use endMs even when a reminder-free task has no real deadline.
const noon=new Date(2032,2,12,12,30,0).getTime();
const later=new Date(2032,2,13,12,30,0).getTime();
const nativeRow={title:'复习',topic:'学习',leads:[15],done:false,hasDeadline:true,endMs:noon};
const backup={tasks:[nativeRow,{...nativeRow,endMs:String(later)},nativeRow]};
const checked=ingest(backup);
check(checked.stats.added===2&&checked.stats.skipped===1,'distinct mobile and Windows deadline values');
check(checked.data.tasks[0].dueDate==='2032-03-12 12:30:00','local deadline');
check(ingest(backup,checked.data).stats.skipped===3,'reimport native backup');
const exported=report(checked.data,day,'csv');
check(exported.includes('复习,学习,2032-03-13 12:30,15')&&review(exported,day,JSON.stringify(checked.data)).stats.added===0,'native to CSV to clean backup');
const none=ingest({tasks:[{...nativeRow,hasDeadline:false},{title:'待定',endMs:0},{title:'待定二',endMs:'0'}]});
check(none.data.tasks.every(x=>!x.dueDate),'no fake epoch or placeholder deadline');
const precise=ingest({tasks:[{...nativeRow,endMs:noon+10},{...nativeRow,endMs:noon+20}]});
check(precise.stats.added===2,'distinct subsecond deadlines');
const old=ingest({tasks:[{...nativeRow,id:'a'}]},{tasks:[{id:'a',title:'复习',completed:false}]});
check(old.stats.merged===1&&old.data.tasks[0].dueDate==='2032-03-12 12:30:00','recover lost deadline by ID');

const privateNames=ingest({journals:[
  {content:'正文 "/tmp/test '+marker+'.txt" 保留'},
  {content:'正文二 “C:\\Example\\text '+marker+'.txt” 保留'},
  {content:'正文三 「content://local/file '+marker+'」 保留'}
]});
check(privateNames.data.journals.length===3&&privateNames.data.journals.every(x=>x.content.includes('保留')&&!x.content.includes(marker)),'full quoted local paths with spaces');
const web='https://example.invalid/public/page';
check(ingest({journals:[{content:web}]}).data.journals[0].content===web,'preserve ordinary web links');
check(!JSON.stringify(ingest({journals:[{content:'普通 C:\\Program Files (x86)\\App\\'+marker+' 继续'}]})).includes(marker),'Windows path with multiple spaces');

const {cleanBackupForAI,pack}=Archive.aiBridge;
const hourly=Array(24).fill(0);
hourly[23]=11;
const phone={date:day,leisureByHour:hourly,totalMinutes:60,productivePct:0,leisurePct:25,topApps:['书架','时钟'],valuableNotes:'书目',triggers:['睡前','通知']};
const privateBackup={
  tasks:[{id:'a',completed:false,attachments:[marker],token:marker},{photos:[marker]},{}],
  sessions:[{duration:0}],phoneUsage:[phone],androidSchedule:{title:marker},
  experiences:[{body:'阅读 /sdcard/'+marker+' 继续 C:\\Temp\\'+marker+' 笔记 '+marker+'@example.invalid'},
    {content:'data:image/png;base64,'+stash},{id:'empty',base64:stash},{drafts:marker}],
  aiDigests:[{date:day,summary:marker}],aiActionQueue:[{id:'s',title:marker}],
  drafts:[{body:marker}],workAudit:[{date:day,stage:'查找',kind:'draining',note:marker,toolOrCause:marker}]
};
const untouched=JSON.stringify(privateBackup);
const clean=cleanBackupForAI(privateBackup);
check(JSON.stringify(privateBackup)===untouched,'AI cleaning mutated source');
check(clean.stripped>0&&clean.data.tasks.length===1&&clean.data.tasks[0].completed===false&&clean.data.sessions[0].duration===0,'false, zero and empty shells');
check(clean.data.experiences.length===1&&clean.data.experiences[0].body.includes('继续')&&!JSON.stringify(clean.data.experiences).includes(marker),'local path and mail redaction');
check(!JSON.stringify(clean).includes(stash)&&!clean.data.androidSchedule&&!clean.data.drafts,'base64, schedule and draft');
check(clean.data.phoneUsage[0].productivePct===0,'zero phone use');
check(JSON.stringify(clean.data.phoneUsage[0].leisureByHour)===JSON.stringify(hourly),'hourly usage lost midnight or zero values');
check(!clean.data.aiDigests&&!clean.data.aiActionQueue,'private suggestions or previous summaries in AI export');
const sampleUsage=ingest(privateBackup);
const view=report(sampleUsage.data,day);
check(view.includes('有效0%/刷屏25%')&&view.includes('书架')&&view.includes('睡前')&&view.includes('书目'),'native phone usage mapping');
check(!pack(sampleUsage,day,'compare').includes(marker),'private ledger detail in external prompt');
const java=readFileSync(new URL('../grow-personal/android/src/main/java/cn/grow/personal/AiBridge.java',import.meta.url),'utf8').replaceAll('\r\n','\n');
const ps=readFileSync(new URL('../grow-personal/windows/Grow.cmd',import.meta.url),'utf8').replaceAll('\r\n','\n');
// Check the shared regex subset independently of platform builds.
const javaRules=Array.from(java.matchAll(/Pattern\.compile\(("[^\n]+")\)/g),m=>JSON.parse(m[1]));
const psRules=ps.split(' $patterns=@(\n')[1].split('\n )')[0].trim().split('\n').map(line=>line.trim().slice(1,-1).replaceAll("''","'").replace(/\\u201([89cd])/g,(_,h)=>String.fromCharCode(parseInt('201'+h,16))));
check(javaRules.length>=11&&JSON.stringify(javaRules)===JSON.stringify(psRules),'native redaction rules diverged');
const patterns=javaRules.map(p=>new RegExp(p.replace(/^\(\?im?\)/,''),p.startsWith('(?i')?'gimu':'gmu'));
const redact=s=>patterns.reduce((a,p)=>a.replace(p,'[已剥离]'),s);
for(const input of ['C:\\Program Files\\App\\PRIVATE.txt','/sdcard/PRIVATE','content://media/PRIVATE','file:///home/PRIVATE','PRIVATE@example.org','sk-PRIVATE','data:image/png;base64,PRIVATE','PRIVATE'.repeat(50),'token=PRIVATE']){
  const result=redact('前文 '+input+'，尾句');
  check(result.includes('前文')&&result.includes('尾句')&&!result.includes('PRIVATE')&&result.includes('[已剥离]'),'native inline redaction');
}
check(redact('task_12345678')==='task_12345678','lost task links');
const evidence=ingest({
  tasks:[
    {id:'a',title:'核对账单',done:false,plannedDate:'2032-03-06'},
    {id:'b',title:'同日两次',done:false},{id:'c',title:'已完成',done:true,plannedDate:'2032-03-11'},
    {id:'d',title:'过期',done:false,plannedDate:'2032-03-05'},
    {id:'e',title:'未来',done:false,plannedDate:'2032-03-13'},
    {id:'f',title:'已记',done:false,plannedDate:'2032-03-09'},
    {id:'g',title:'重新排版',done:false},{id:'h',title:'同日两次',done:false},
    {id:'i',title:'尚未开始',done:false,plannedDate:day}
  ],
  sessions:[['a',day,1],['a','2032-03-06',8],['b',day,30],['b',day,60],['b','2032-03-11',0],
     ['h','2032-03-10',200],['d','2032-03-05',20],['d',day,34]].map(([taskId,date,durationSec])=>({taskId,date,durationSec})),
  experiences:[{date:day,taskId:'a',body:'卡住 PRIVATE'},{date:day,taskId:'g',body:'反复核对具体地址'},
    {date:day,taskId:'b',body:'卡壳',isDraft:true},{date:'2032-03-13',taskId:'e',body:'受阻'}],
  workAudit:[{date:day,stage:'已记',kind:'draining',weeklyMins:0}]
});
const originalEvidence=JSON.stringify(evidence);
const options=Archive.workCandidates(evidence.data,day);
check(options.length===2&&options[0].stage==='核对账单'&&options[0].score===3&&options[0].days===2,'rank by independent evidence and distinct days');
check(options[1].stage==='重新排版'&&!JSON.stringify(options).includes('具体地址'),'no raw notes in reasons');
check(JSON.stringify(evidence)===originalEvidence&&!report(evidence.data,day,'compare').includes('核对账单'),'preview wrote to report');
check(!pack(evidence,day,'compare').includes('PRIVATE'),'unapproved content in AI pack');
const rollover=Archive.workCandidates({tasks:[
  {id:'1',title:'上月',planDate:'2032-02-24'},
  {id:'2',title:'坏日期',planDate:'2032-02-30'},
  {id:'3',title:'闰日',planDate:'2032-02-29'},
  {id:'4',title:'第一天',planDate:'2032-02-25'}]},'2032-03-02');
check(rollover.length===2&&rollover.every(x=>['闰日','第一天'].includes(x.stage)),'leap day and invalid date');
const many=Array.from({length:8},(_,i)=>({id:'t'+i,title:'候选'+(i%4),completed:false,planDate:'2032-03-09'}));
const picks=Archive.workCandidates({tasks:many},day);
check(picks.length===3&&new Set(picks.map(x=>x.stage)).size===3,'distinct, bounded shortlist');
{
  // Run the actual offline page handlers with only the DOM operations they need.
  function element(){
    return {children:[],value:'',textContent:'',append(...nodes){this.children.push(...nodes)},
      replaceChildren(){this.children=[]},get childElementCount(){return this.children.length},
      setAttribute(){},scrollIntoView(){},click(){this.onclick()}};
  }
  const controls=Object.fromEntries([...html.matchAll(/\bid="([^"]+)"/g)].map(m=>[m[1],element()]));
  const modes=Object.fromEntries([...html.matchAll(/data-mode="([^"]+)"/g)].map(m=>[m[1],{...element(),dataset:{mode:m[1]}}]));
  const doc={getElementById:id=>controls[id],createElement:element,querySelector:()=>modes.compare,querySelectorAll:()=>Object.values(modes)};
  Function('Archive','document','confirm',html.split('<script>')[1].split('</script>')[0])(Archive,doc,()=>true);
  controls.date.value=day;
  controls.source.value=JSON.stringify({tasks:[{id:'T',title:'梳理流程',plannedDate:'2032-03-11',done:false}],
    experiences:[{date:day,taskId:'T',body:'需要返工 PRIVATE'}]});
  controls.review.click();
  check(modes.compare.textContent.includes('1 项待核对'),'missing suggestion indicator');
  check(!controls.warn.textContent&&controls.candidates.hidden,'shortlist should be local to comparison');
  modes.compare.click();
  check(!controls.candidates.hidden&&!controls.out.textContent.includes('梳理流程'),'unconfirmed draft leaked');
  const toggle=controls.choices.children[0].children[0];
  toggle.checked=true;toggle.onchange();
  check(controls.out.textContent.includes('梳理流程')&&!/PRIVATE|返工|原计划|分钟/.test(controls.out.textContent),'copy only approved stage without time estimate');
  modes.json.click();
  check(JSON.parse(controls.out.textContent).workLedger.length===1,'selection lost after changing views');
  const roundTrip=review(controls.out.textContent,day);
  check(Archive.workCandidates(roundTrip.data,day).length===0,'confirmed stage reappeared after reimport');
  modes.compare.click();toggle.checked=false;toggle.onchange();
  check(!controls.out.textContent.includes('梳理流程'),'unchecking did not remove suggestion');
  controls.clear.click();toggle.checked=true;toggle.onchange();
  check(controls.candidates.hidden&&controls.save.disabled&&controls.choices.childElementCount===0,'stale selection could be saved');
  check(controls.choicesCount.textContent===''&&modes.compare.textContent==='对照单','stale checkbox changed cleared indicators');
}
console.log('ARCHIVE_OK');
