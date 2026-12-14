import re, runpy, sys, time, subprocess, json, datetime
from xml.etree import ElementTree as ET
from pathlib import Path

ui=runpy.run_path("grow-personal/scripts/test-android-form.py")
pkg='cn.grow.personal.focus.flowdesk'
device,cmd=ui['device'],ui['command']
assert device('getprop','ro.kernel.qemu')=='1'
cmd('install','-t',sys.argv[1])
device("pm","grant",pkg,"android.permission.POST_NOTIFICATIONS")
device("cmd","appops","set",pkg,"SCHEDULE_EXACT_ALARM","allow")
device("wm","size","1080x2280")
device("wm","density","440")
device("input","keyevent","KEYCODE_WAKEUP")
device("wm","dismiss-keyguard")
def launch():
    device('am','start','-W','-n',pkg+'/cn.grow.personal.Main')
    time.sleep(.9)
    root = ui['screen']()
    if ui['find'](root,text='提醒已恢复') is not None:
        ui['press'](text='知道了')
        print('RECOVERY_ACK', flush=True)
def shot(n):
    time.sleep(.4)
    Path(n+'.png').write_bytes(cmd("exec-out","screencap","-p"))
def write(name,values):
    root=ET.Element('map')
    for k,v in values.items():
        ET.SubElement(root,'string',name=k).text=json.dumps(v,ensure_ascii=False)
    subprocess.run(['adb','shell','-T','run-as',pkg,'sh','-c',"'cat > shared_prefs/"+name+".xml'"],input=ET.tostring(root,encoding='utf-8'),check=True)
launch()
device('am','force-stop',pkg)
now=int(device('date','+%s'))
date=device("date","+%F")
write("tasks",{
    "a":dict(id='a',title='把读完的书写成一页笔记',topic='阅读',scene=5,sortOrder=0,end=(now+2380)*1000,hasDeadline=True,leads=[10,5],focusMins=25,subtasks=[{'t':'选好章节','d':True},{'title':'摘下打动我的三句话','done':False},{'t':'写下自己的理解','d':False}]),
    "b":dict(id='b',title='沿着河岸慢跑，顺路买一束花',topic='身体',scene=3,note='RIVER route',sortOrder=1,end=(now-3300)*1000,leads=[],hasDeadline=True,focusMins=20),
    "c":dict(id='c',title='读一章书，记录自己对这一章的看法，并找一个能和生活联系起来的例子',topic='习惯',scene=1,sortOrder=2,end=now*1000,leads=[],hasDeadline=False,focusMins=20),
    "d":dict(id='d',title='给窗台的薄荷浇水',topic='生活',done=True,completedAt=(now-150)*1000,end=now*1000,leads=[],hasDeadline=False)})
write("experiences",{
    'one':dict(id='one',date=date,createdAt=now*1000,range='17:10-17:35',topic='觉察',mood='轻盈',title='风吹过来的时候',body='傍晚没有戴耳机，走了平时那条路。桥下有人在练萨克斯，曲子断断续续，风却把每个音都送了过来。\n我在栏杆边多站了一会儿。',fromTask='沿着河岸散步'),
    'two':dict(id='two',date=date,createdAt=(now-2080)*1000,range='09:10-09:25',topic='阅读',mood='平和',title='在页边写字',body='以前总怕把书弄脏，今天第一次在空白处写了一个问号。后来翻到下一章，竟然找到了答案。' * 5)})
write("focus_sessions",{"s":dict(id="s",date=date,startMs=(now-1600)*1000,endMs=(now-100)*1000,taskId='a',taskTitle='把读完的书写成一页笔记',durationSec=1500)})
launch()
if ui['find'](ui['screen'](),text='知道了') is not None:
    ui['press'](text='知道了')
def read_tasks():
    xml = ET.fromstring(cmd("exec-out", "run-as", pkg, "cat", "shared_prefs/tasks.xml"))
    return {x.get('name'):json.loads(x.text) for x in xml.findall("string")}
first, other = read_tasks()['a']['title'], read_tasks()['c']['title']
ui['press'](text='排计划')
ui['press'](**ui['row']('安排今天 '+first))
ui['press'](**ui['row']('安排今天 '+other))
ui['locate'](text='今天  2 项\n45 分钟')
ui['press'](**ui['row']('安排明天 '+read_tasks()['b']['title']))
ui['locate'](text='1 项安排在截止日之后，原提醒不变。')
ui['locate'](text='明天  1 项\n20 分钟')
shot('two-days-mobile')
ui['press'](**ui['row']('只看明天计划'))
assert ui['find'](ui['screen'](), **ui['row']('安排今天 '+first)) is None
ui['press'](**ui['row']('显示全部明天计划'))
ui['press'](**ui['row']('搜索待办'))
device('input','text','RIVER')
ui['dismiss_keyboard']()
ui['locate'](**ui['row']('安排明天 '+read_tasks()['b']['title']))
assert ui['find'](ui['screen'](), **ui['row']('安排今天 '+first)) is None
ui['locate'](text='今天  2 项\n45 分钟')
shot('planner')
ui['press'](text='保存计划')
ui['locate'](text='今天还剩 2 项  ·  预计 45 分钟')
shot('today')
ui['press'](**ui['row']('设为首项 '+other))
ui['locate'](**ui['row']('设为首项 '+first))
def check_order(expected):
    raw = read_tasks()
    actual = [raw[i]['sortOrder'] for i in 'abc']
    assert actual == expected,actual
check_order([2,1,0])
shot('swapped')
ui['press'](**ui['row']('设为首项 '+first))
ui['locate'](**ui['row']('设为首项 '+other))
check_order([0,1,2])
assert read_tasks()['a']['leads']==[10,5]
device('am','force-stop',pkg)
launch()
assert read_tasks()['b']['plannedDate']==(datetime.date.fromisoformat(date)+datetime.timedelta(days=1)).isoformat()
print('PLAN_RESTART_OK',flush=True)
ui['press'](**ui['row']('今天的计划'))
ui['locate'](text='今天还剩 2 项  ·  预计 45 分钟')
ui['press'](**ui['row']('全部待办'))
print('PLAN_OK',flush=True)
shot('todo')
snapshot = read_tasks()
ui['press'](**ui['row']('切换到清单视图'))
ui['locate'](**ui['row']('标记完成 '+other))
shot('list')
def grip(task):
    n=ui['locate'](**ui['row']('拖动排序 '+task))
    left,top,right,bottom=map(int,re.findall(r'-?\d+',n.get('bounds')))
    return (left+right)//2,(top+bottom)//2
def slide(source,target,expected):
    device('input','swipe',*grip(source),*grip(target),420)
    time.sleep(.45)
    check_order(expected)
slide(other,first,[1,2,0])
shot('drag-mobile')
slide(other,read_tasks()['b']['title'],[0,1,2])
assert read_tasks()==snapshot
ui['press'](**ui['row']('今天的计划'))
slide(first,other,[2,1,0])
shot('drag-filter')
slide(first,other,[0,1,2])
ui['press'](**ui['row']('全部待办'))
ui['press'](**ui['row']('拖动排序 '+first))
ui['locate'](text='↑  上移一条')
device('input','keyevent','KEYCODE_BACK')
assert read_tasks()==snapshot
print('DRAG_FILTER_OK',flush=True)
ui['press'](**ui['row']('完成步骤 摘下打动我的三句话'))
ui['locate'](**ui['row']('撤回步骤 摘下打动我的三句话'))
shot('steps-list')
ui['press'](**ui['row']('撤回步骤 摘下打动我的三句话'))
ui['locate'](**ui['row']('完成步骤 摘下打动我的三句话'))
assert read_tasks()==snapshot
print('STEP_LIST_OK',flush=True)
ui['press'](**ui['row']('全部步骤 '+first))
ui['press'](**ui['row']('第3步 写下自己的理解 未完成'))
ui['locate'](text='子步骤清单 · 2/3')
shot('checklist-mobile')
ui['press'](text='收起')
ui['locate'](**ui['row']('完成步骤 摘下打动我的三句话'))
assert read_tasks()['a']['subtasks'][2]['d']
device('am','force-stop',pkg)
launch()
ui['press'](**ui['row']('全部步骤 '+first))
ui['locate'](**ui['row']('第3步 写下自己的理解 已完成'))
ui['press'](**ui['row']('第2步 摘下打动我的三句话 未完成'))
ui['locate'](text='子步骤清单 · 3/3')
assert not read_tasks()['a'].get('done')
ui['press'](**ui['row']('第2步 摘下打动我的三句话 已完成'))
ui['press'](**ui['row']('第3步 写下自己的理解 已完成'))
device('input','keyevent','KEYCODE_BACK')
ui['press'](**ui['row']('切换到重点视图'))
print('CHECKLIST_RESTART_OK',flush=True)
ui['locate'](**ui['row']('完成步骤 摘下打动我的三句话'))
assert read_tasks()==snapshot
print('LIST_OK', flush=True)
ui['press'](**ui['row']('快捷菜单'))
ui['press'](text='查找待办')
ui['press'](**ui['row']('输入待办关键词'))
device('input','text','river')
ui['dismiss_keyboard']()
ui['locate'](**ui['row']('打开待办 '+read_tasks()['b']['title']))
assert ui['find'](ui['screen'](),**ui['row']('打开待办 '+first)) is None
shot('lookup')
ui['press'](**ui['row']('打开待办 '+read_tasks()['b']['title']))
ui['locate'](text='RIVER route')
device('input','keyevent','KEYCODE_BACK')
ui['locate'](**ui['row']('切换到清单视图'))
assert read_tasks()==snapshot
print('SEARCH_OK', flush=True)
ui['press'](**ui['row']('完成步骤 摘下打动我的三句话'))
ui['locate'](**ui['row']('完成步骤 写下自己的理解'))
shot('progress')
ui['press'](**ui['row']('完成步骤 写下自己的理解'))
ui['locate'](text='✓  步骤已全部完成')
ui['press'](**ui['row']('撤回步骤 写下自己的理解'))
ui['locate'](**ui['row']('完成步骤 写下自己的理解'))
xml = ET.fromstring(cmd("exec-out", "run-as", pkg, "cat", "shared_prefs/tasks.xml"))
task=json.loads(xml.find("string[@name='a']").text)
assert [i.get('d',i.get('done')) for i in task['subtasks']] == [True, True, False]
assert not task.get('done') and task['leads']==[10,5]
print('STEP_PROGRESS_OK',flush=True)
ui['press'](text='手记')
shot('journal')
ui['press'](text='风吹过来的时候')
ui['locate'](text='1 / 2')
assert ui['locate'](text='上一篇').get('enabled')=='false'
shot('reader')
ui['press'](text='下一篇')
ui['locate'](text='在页边写字')
assert ui['locate'](text='下一篇').get('enabled')=='false'
ui['press'](**ui['row']('放大正文字号'))
ui['press'](**ui['row']('缩小正文字号'))
ui['press'](text='上一篇')
ui['locate'](text='风吹过来的时候')
ui['press'](text='‹ 返回')
print('READER_OK', flush=True)
ui['press'](text='今日回望')
ui['locate'](**ui['row']('回顾任务 给窗台的薄荷浇水'))
shot('reflection')
ui['press'](text='关闭')
ui['press'](text='月历')
shot('cal')
ui['press'](text='月历')
ui['press'](text='待办')
device('wm','density','520')
time.sleep(1)
shot('narrow')
ui['press'](text='排计划')
ui['locate'](**ui['row']('安排明天 '+first))
shot('plan-narrow')
ui['press'](text='取消')
assert ui['locate'](**ui['row']('标记完成 把读完的书写成一页笔记')) is not None
ui['press'](**ui['row']('开始专注 把读完的书写成一页笔记'))
ui['locate'](text='快记')
shot('focus')
ui['press'](text='快记')
ui['press'](**ui['row']('快记标题'))
device('input','text','CallBack')
ui['dismiss_keyboard']()
shot('quick')
device('input','keyevent','KEYCODE_BACK')
ui['press'](text='快记')
assert ui['locate'](**ui['row']('快记标题')).get('text')=='CallBack'
ui['press'](text='接着做')
ui['locate'](text='暂停')
ui['press'](text='结束')
ui['press'](text='放弃当前计时')
ui['press'](**ui['row']('随手添加待办'))
assert ui['locate'](**ui['row']('快记标题')).get('text') != 'CallBack'
ui['press'](**ui['row']('快记标题'))
device('input','text','BuyTea')
device('input','keyevent','KEYCODE_ENTER')
ui['locate'](**ui['row']('随手添加待办'))
xml = ET.fromstring(cmd("exec-out", "run-as", pkg, "cat", "shared_prefs/tasks.xml"))
items = sorted([t for t in (json.loads(x.text) for x in xml.findall("string")) if not t.get("done")],key=lambda x:x["sortOrder"])
assert [t["title"] for t in items][1::3]==['CallBack','BuyTea'],items
assert [items[i]['id'] for i in (0,2,3)]==['a','b','c'] and items[0]['leads']==[10,5]
assert all(not items[i]['hasDeadline'] and not items[i]['leads'] for i in (1,4))
ui['press'](**ui['row']('今天的计划'))
ui['press'](**ui['row']('随手添加待办'))
ui['locate'](text='添加到今天')
ui['press'](**ui['row']('快记标题'))
device('input','text','TodayOnly')
ui['dismiss_keyboard']()
ui['press'](text='接着做')
ui['locate'](text='今天还剩 3 项  ·  预计 1 小时 10 分钟')
today_items = sorted([t for t in read_tasks().values() if t.get('plannedDate')==date],key=lambda x:x["sortOrder"])
assert [t['title'] for t in today_items]==[first,'TodayOnly',other]
ui['press'](text='排计划')
ui['press'](**ui['row']('安排今天 TodayOnly'))
ui['press'](text='保存计划')
ui['locate'](text='今天还剩 2 项  ·  预计 45 分钟')
assert 'plannedDate' not in read_tasks()[today_items[1]['id']]
print('PREVIEW_OK')
