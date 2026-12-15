import re, runpy, sys, time, subprocess, json, datetime
from xml.etree import ElementTree as ET
from pathlib import Path

ui=runpy.run_path("grow-personal/scripts/test-android-form.py")
pkg='cn.grow.personal.focus.studio'
device,cmd=ui['device'],ui['command']
assert device('getprop','ro.kernel.qemu')=='1'
cmd('install','-t',sys.argv[1])
device("pm","grant",pkg,"android.permission.POST_NOTIFICATIONS")
device("cmd","appops","set",pkg,"SCHEDULE_EXACT_ALARM","allow")
device("wm","size","1080x2280")
device("wm","density","340")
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
def open_updates():
    ui['press'](text="我的")
    for _ in range(8):
        tree=ui['screen']()
        node=ui['find'](tree,text="检查更新")
        if node is not None and int(re.findall(r"\d+", node.get("bounds"))[1]) < 2000: break
        device("input","swipe",690,1880,690,970,400)
    ui['press'](text="检查更新")
    ui['locate'](text="应用内更新")
    ui['locate'](text="导出备份")
open_updates()
ui['locate'](text="这是独立体验版，不能用正式版覆盖")
shot('preview-channel')
print("PREVIEW_CHANNEL_OK",flush=True)
cmd('install','-t',sys.argv[2])
pkg='cn.grow.personal.focus'
device("pm","grant",pkg,"android.permission.POST_NOTIFICATIONS")
device("cmd","appops","set",pkg,"SCHEDULE_EXACT_ALARM","allow")
launch()
open_updates()
ui['locate'](text='当前已是最新版本')
ui['locate'](text='重新检查更新')
assert not any('安装' in n.get('text','') for n in ui['screen']().iter('node'))
shot('stable-channel')
print("NO_REINSTALL_OK",flush=True)
ui['press'](text="收起")
device("am","force-stop",pkg)
write("experiences",{'one':dict(id='one',date='2026-12-14',range='17:10-17:35',topic='觉察',mood='轻盈',title='风吹过来的时候',body='傍晚没有戴耳机，走了平时那条路。\n\n桥下有人在练萨克斯，曲子断断续续，风却把每个音都送了过来。\n我在栏杆边多站了一会儿。\n\n这大概就是我喜欢散步的原因。')})
launch()
ui['press'](text='手记')
ui['press'](text='静读')
ui['press'](text='编辑')
ui['dismiss_keyboard']()
shot('story')
ui['press'](text='段落')
ui['locate'](**ui['row']('跳到第 4 段'))
shot('paragraphs')
ui['press'](**ui['row']('跳到第 2 段'))
time.sleep(.4)
device('input','text','Z')
ui['dismiss_keyboard']()
assert '\n\nZ桥下' in ui['locate'](**ui['row']('手记正文')).get('text')
ui['press'](text='段落')
ui['press'](**ui['row']('搜索段落内容'))
device('input','text','z')
ui['dismiss_keyboard']()
ui['press'](**ui['row']('跳到第 2 段'))
time.sleep(.4)
shot('jump')
ui['locate'](**ui['row']('手记正文'))
ui['press'](text='段落')
ui['press'](text='去文末')
time.sleep(.4)
device("input","text","X")
ui['dismiss_keyboard']()
assert ui['locate'](**ui['row']('手记正文')).get('text').endswith('。X')
print('JUMP_OK',flush=True)
