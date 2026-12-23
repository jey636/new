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

console.log('ARCHIVE_OK');
