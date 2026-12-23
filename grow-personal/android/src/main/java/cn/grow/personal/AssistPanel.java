package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class AssistPanel {
    static AlertDialog sheet(Main m,LinearLayout col){
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(m.dp(18),m.dp(12),m.dp(18),m.dp(20));
        ScrollView scroll=new ScrollView(m);scroll.addView(col);
        AlertDialog d=CraftViews.createGlassSheet(m,m.th,m.liquidGlass,scroll,true,true);
        m.registerDialog(d);return d;
    }
    static void button(Main m,LinearLayout box,String label,Runnable run){
        Button b=m.styledButton(box,label,m.ACCENT_SOFT,m.ACCENT,0,13,12,11,v->run.run());
        b.setMinimumHeight(m.dp(46));b.setLayoutParams(m.vParams(8,0));
    }
    static String time(int minute){return String.format(Locale.US,"%02d:%02d",minute/60,minute%60);}
    static void options(Main m){
        SharedPreferences p=AssistReceiver.prefs(m);
        LinearLayout col=new LinearLayout(m);
        AlertDialog d=sheet(m,col);
        m.text(col,"主动助手",21,m.INK,true);
        m.text(col,"仅在本机处理。同类提醒间隔至少 2 小时。关闭后原有闹钟照常运行。",13,m.SUB,false);
        boolean on=AssistReceiver.enabled(m);
        button(m,col,on?"已开启 · 关闭主动提醒":"开启主动提醒",()->{
            p.edit().putBoolean("enabled",!on).apply();
            if(on){
                p.edit().putBoolean("usage",false).apply();
                AssistReceiver.respond(m,AssistReceiver.history(m).getString("active",null),"off");
            }
            AssistReceiver.schedule(m);
            if(!on)AssistReceiver.kick(m);
            d.dismiss();m.home();options(m);
        });
        if(on){
            if(Build.VERSION.SDK_INT>=33 && m.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0)
                button(m,col,"允许系统通知",m::askNotify);
            String[] names={"免打扰开始","免打扰结束","晨间开始（两小时内一次）"};
            String[] keys={"from","until","morning"};
            int[] defaults={1410,420,420};
            for(int i=0;i<keys.length;i++){
                int value=p.getInt(keys[i],defaults[i]);String key=keys[i];
                button(m,col,names[i]+"    "+time(value),()->new TimePickerDialog(m,(v,h,min)->{
                    p.edit().putInt(key,h*60+min).apply();d.dismiss();options(m);
                },value/60,value%60,true).show());
            }
            m.text(col,"22:30 后充电熄屏巡检时生成日结草稿。用机采集仅在授权后估算亮屏、前五应用和每小时娱乐社交时长，保留手填值。",13,m.SUB,false);
            if(Build.VERSION.SDK_INT>=28){
                boolean use=p.getBoolean("usage",false);
                button(m,col,use?"关闭用机采集":"启用本机用机采集",()->{
                    p.edit().putBoolean("usage",!use).apply();d.dismiss();
                    if(!use && !UsageWindow.allowed(m)){
                        try{m.startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS));}
                        catch(Exception e){m.note("请在系统设置中允许使用情况访问");}
                    }else options(m);
                });
                if(use && !UsageWindow.allowed(m))m.text(col,"未授权使用情况访问，采集暂停。",13,m.SUB,false);
            }else m.text(col,"自动估算亮屏需要 Android 9 及以上。",13,m.SUB,false);
            long now=System.currentTimeMillis();
            m.text(col,"近 7 天  ·  点击 "+AssistReceiver.feedback(m,"",false,now)+" 次    忽略 "+AssistReceiver.feedback(m,"",true,now)+" 次",13,m.SUB,false);
        }
        button(m,col,"待确认建议  ·  "+ReviewBackup.queue(m).getAll().size(),()->{d.dismiss();ReviewSurface.pending(m);});
        button(m,col,"查看日结与近况",()->{d.dismiss();memory(m,Store.todayDate());});
        button(m,col,"收集文字或链接",()->{d.dismiss();capture(m,"");});
        if(Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(m))
            button(m,col,"离线语音快记",()->{d.dismiss();voice(m);});
        d.show();
    }

    static void weekly(Main m){
        String day=Store.todayDate();
        LinearLayout col=new LinearLayout(m);
        AlertDialog d=sheet(m,col);
        m.text(col,"近 7 天复盘",19,m.INK,true);
        m.text(col,DigestMemory.rollup(m,7),15,m.INK,false).setLayoutParams(m.vParams(12,8));
        m.text(col,"仅统计已确认日结，缺失日期不计入日均值。",13,m.SUB,false);
        button(m,col,"复制周复盘包",()->PhoneUsage.output(m,1,day,null));
        button(m,col,"查看今日双轨复盘",()->{d.dismiss();memory(m,day);});
        d.show();
    }
    static void memory(Main m,String day){
        LinearLayout col=new LinearLayout(m);
        AlertDialog d=sheet(m,col);
        m.text(col,day+"   双轨复盘",19,m.INK,true);
        ReviewSurface.timeline(m,col,day);
        digest(m,col,day,()->{d.dismiss();memory(m,day);});
        m.text(col,"仅统计已确认日结",14,m.SUB,true).setLayoutParams(m.vParams(14,6));
        for(int days:new int[]{7,30})m.text(col,DigestMemory.rollup(m,days),14,m.INK,false).setLayoutParams(m.vParams(4,6));
        button(m,col,"上一天",()->{d.dismiss();memory(m,Store.shiftDate(day,-1));});
        if(day.compareTo(Store.todayDate())<0)button(m,col,"下一天",()->{d.dismiss();memory(m,Store.shiftDate(day,1));});
        button(m,col,"复制近 7 天脱敏对照单",()->PhoneUsage.output(m,2,day,null));
        for(JSONObject row:Store.loadWorkAudit(m)){
            if(!"draining".equals(row.optString("kind")) || row.optString("date").compareTo(Store.shiftDate(day,-6))<0
                    || row.optString("date").compareTo(day)>0)continue;
            button(m,col,"起草改进待办 · "+row.optString("stage"),()->{
                d.dismiss();m.createFromQuickEntry("简化"+row.optString("stage"),null);
            });
            break;
        }
        d.show();
    }
    static void digest(Main m,LinearLayout col,String day,Runnable refresh){
        m.text(col,"AI 日结  ·  独立保存",16,m.INK,true).setLayoutParams(m.vParams(0,6));
        String draft=DigestMemory.drafts(m).getString(day,null),saved=DigestMemory.saved(m).getString(day,null);
        String text=draft==null?saved:draft;
        if(text==null)m.text(col,"根据已保存的记录生成草稿，确认后归档。",13,m.SUB,false);
        if(text!=null)try{
            m.text(col,(draft==null?"已确认":"待确认 · 本机生成")+"\n"+DigestMemory.show(new JSONObject(text)),15,m.INK,false);
        }catch(Exception e){m.note("日结读取失败，可重新生成");}
        if(draft!=null)button(m,col,saved==null?"确认归档":"确认替换已归档的这一天",()->{
            if(!DigestMemory.confirm(m,day,draft)){m.note("记录已变化，请重新查看");return;}
            refresh.run();
        });
        button(m,col,text==null?"生成日结草稿":"重新生成草稿",()->generate(m,day,()->{if(col.isAttachedToWindow())refresh.run();}));
    }
    static void generate(Main m,String day,Runnable refresh){
        AssistReceiver.WORK.execute(()->{
            try{
                DigestMemory.generate(m,day,true);
                m.runOnUiThread(()->{if(!m.isDestroyed()&&!m.isFinishing())refresh.run();});
            }catch(Exception e){m.runOnUiThread(()->m.note("无法整理日结，原记录未修改"));}
        });
    }
    static void accept(Main m,Intent i){
        if(i==null || m.page==null)return;
        if(Intent.ACTION_SEND.equals(i.getAction()) && "text/plain".equals(i.getType())){
            i.setAction(null);
            try{
                CharSequence raw=i.getCharSequenceExtra(Intent.EXTRA_TEXT);i.removeExtra(Intent.EXTRA_TEXT);
                if(raw!=null && raw.length()<=12000){
                    String value=DigestMemory.clean(raw.toString(),500);m.page.post(()->capture(m,value));
                }else m.note("请分享不超过 12000 字的文字");
            }catch(Exception e){m.note("无法读取分享内容");}
            return;
        }
        String id=i.getStringExtra("suggestion");int choice=i.getIntExtra("choice",-1);
        i.removeExtra("suggestion");i.removeExtra("choice");
        if(id==null || !AssistReceiver.enabled(m))return;
        m.page.post(()->{
            try{
                SharedPreferences db=AssistReceiver.history(m);
                if(!id.equals(db.getString("active","")))return;
                JSONObject ev=new JSONObject(db.getString("event:"+id,"{}"));
                if(choice<0){
                    AlertDialog menu=CraftViews.createGlassMenu(m,m.th,m.liquidGlass,"选择这次操作",
                        AssistReceiver.actions(ev.getString("kind")),-1,k->perform(m,id,ev,k));
                    m.registerDialog(menu);menu.show();
                }else perform(m,id,ev,choice);
            }catch(Exception e){m.note("建议已失效");}
        });
    }
    static void perform(Main m,String id,JSONObject event,int k){
        if(k<0 || k>1)return;
        try{
            String day=event.getString("date"),taskId=event.getString("id"),kind=event.getString("kind");
            long age=System.currentTimeMillis()-event.getLong("at");
            if(!AssistReceiver.enabled(m)||!day.equals(Store.todayDate())||age<0||age>=7200000){m.note("建议已过期");return;}
            String action=kind.equals("night")?(k==0?"digest":"mute"):kind.equals("morning")?(k==0?"today":"plan")
                    :k==0?"focus":kind.equals("scroll")?"skip":"move";
            JSONObject task=null;
            if(!taskId.isEmpty()){
                task=new JSONObject(Alarms.db(m).getString(taskId,"{}"));
                if(task.optBoolean("done") || !taskId.equals(task.optString("id")) || task.optLong("end")!=event.optLong("end")
                    || !task.optString("plannedDate").equals(event.optString("plannedDate"))){
                    m.note("任务已变化，未执行旧建议");return;
                }
            }
            if("risk".equals(kind)){
                if(task==null || task.optLong("end")<=System.currentTimeMillis()){m.note("截止时间已过");return;}
                for(JSONObject s:Store.loadSessions(m))if(taskId.equals(s.optString("taskId"))&&s.optInt("durationSec")>0){
                    m.note("这项任务已有专注记录");return;
                }
            }
            if(!AssistReceiver.respond(m,id,action))return;
            switch(action){
                case "today":
                    SharedPreferences db=Alarms.db(m);
                    SharedPreferences.Editor w=db.edit();
                    for(JSONObject t:TaskQueue.load(m,false)){
                        if(taskId.equals(t.optString("id")))t.put("focused",true).put("plannedDate",day);
                        else if(t.optBoolean("focused"))t.put("focused",false);
                        else continue;
                        w.putString(t.getString("id"),t.toString());
                    }
                    if(!w.commit())throw new JSONException("保存失败");
                    GrowWidget.refreshAll(m);m.tab=0;m.home();m.note("已设为今日重点");break;
                case "focus":m.launchFocus(new JSONObject(task.toString()).put("focusMins",15),0);break;
                case "move":m.suggestTomorrow(task);break;
                case "plan":PlanCenter.open(m,0);break;
                case "digest":generate(m,day,()->memory(m,day));break;
                case "mute":
                    Calendar t=Calendar.getInstance();t.add(Calendar.DATE,1);
                    int end=AssistReceiver.prefs(m).getInt("until",420);
                    t.set(Calendar.HOUR_OF_DAY,end/60);t.set(Calendar.MINUTE,end%60);
                    AssistReceiver.prefs(m).edit().putLong("mute",t.getTimeInMillis()).apply();m.note("已静音至 "+time(end));break;
                case "skip":AssistReceiver.history(m).edit().putString("skip",day).apply();m.note("今天不再提醒连续用机");break;
            }
        }catch(Exception ex){m.note("操作未完成，请检查最新记录");}
    }
    static void capture(Main m,String value){
        LinearLayout col=new LinearLayout(m);
        AlertDialog d=sheet(m,col);
        String day=Store.todayDate();
        m.text(col,"收集到今天",19,m.INK,true);
        m.text(col,"仅保存确认的文字，不访问链接。最多 500 字。",13,m.SUB,false);
        EditText field=new EditText(m);field.setTextColor(m.INK);field.setMinLines(3);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        field.setText(value);col.addView(field,m.vParams(6,6));
        button(m,col,"收进用机记录",()->{
            try{
                if(!UsageWindow.append(m,day,field.getText().toString())){m.note("内容为空、重复或日期变化");return;}
                d.dismiss();m.home();m.note("已收进今天的有价值内容");
            }catch(Exception e){m.note("保存失败");}
        });
        button(m,col,"转为待办草稿",()->{d.dismiss();m.createFromQuickEntry(field.getText().toString().trim(),null);});
        button(m,col,"继续写手记",()->{
            try{JSONObject seed=new JSONObject().put("date",day).put("taskId","capture_"+UUID.randomUUID()).put("body",field.getText().toString());
                d.dismiss();m.showExpDialog(seed);}catch(Exception ignored){}
        });
        d.show();
    }

    static void quickVoice(Main m){
        if(Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(m))voice(m);
        else{m.note("设备不支持离线语音，可直接输入");capture(m,"");}
    }
    static void voice(Main m){
        if(Build.VERSION.SDK_INT<31 || m.recorder!=null)return;
        if(m.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
            m.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},643);return;
        }
        try{
            SpeechRecognizer r=SpeechRecognizer.createOnDeviceSpeechRecognizer(m);
            m.recorder=r;
            r.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){m.note("请说话 · 仅本机识别");}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float n){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onEvent(int n,Bundle b){}
                public void onPartialResults(Bundle b){}
                public void onError(int error){r.destroy();m.recorder=null;m.note("本机语音不可用，请输入文字");}
                public void onResults(Bundle b){
                    r.destroy();m.recorder=null;
                    ArrayList<String> lines=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(!m.isDestroyed() && lines!=null && !lines.isEmpty())capture(m,lines.get(0));
                }
            });
            r.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true));
        }catch(Exception e){if(m.recorder!=null)m.recorder.destroy();m.recorder=null;m.note("请检查设备是否安装离线语言包");}
    }
}
