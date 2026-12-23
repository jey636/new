package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class AssistReceiver extends BroadcastReceiver {
    static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    static volatile boolean focusing;
    static final String CHANNEL="grow_suggestions";
    static final int NOTICE=8376;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("assist_preferences",0);}
    static SharedPreferences history(Context c){return c.getSharedPreferences("ai_nudges",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static boolean collects(Context c){return enabled(c)&&prefs(c).getBoolean("usage",false)&&UsageWindow.allowed(c);}
    static void schedule(Context c){
        try{
            AlarmManager a=c.getSystemService(AlarmManager.class);
            if(a==null)return;
            PendingIntent p=PendingIntent.getBroadcast(c,618,new Intent(c,AssistReceiver.class).setAction("inspect"),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if(enabled(c))a.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+60000,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES,p);
            else a.cancel(p);
        }catch(RuntimeException ignored){}
    }
    @Override public void onReceive(Context context,Intent intent){
        Context c=context.getApplicationContext();
        if(!enabled(c))return;
        if("dismiss".equals(intent.getAction())){respond(c,intent.getStringExtra("ticket"),"dismiss");return;}
        if(!"inspect".equals(intent.getAction()))return;
        PendingResult job=goAsync();
        WORK.execute(()->{try{inspect(c);}catch(Exception ignored){}finally{job.finish();}});
    }
    static void kick(Context context){
        Context c=context.getApplicationContext();
        if(enabled(c))WORK.execute(()->{try{inspect(c);}catch(Exception ignored){}});
    }
    static int feedback(Context c,String kind,boolean negative,long now){
        int count=0;
        for(Map.Entry<String,?> e:history(c).getAll().entrySet()){
            if(!e.getKey().startsWith("event:"))continue;
            try{
                JSONObject log=new JSONObject(e.getValue().toString());
                if(now-log.getLong("at")>=604800000L || (!kind.isEmpty()&&!kind.equals(log.optString("kind"))))continue;
                String action=log.optString("response");
                if(action.isEmpty() || action.equals("off"))continue;
                if(negative==Arrays.asList("mute","dismiss","skip").contains(action))count++;
            }catch(Exception ignored){}
        }
        return count;
    }
    static synchronized boolean respond(Context c,String ticket,String action){
        if(ticket==null || !ticket.equals(history(c).getString("active","")))return false;
        try{
            JSONObject event=new JSONObject(history(c).getString("event:"+ticket,"{}"));
            if(!history(c).edit().remove("active").putString("event:"+ticket,event.put("response",action).toString()).commit())return false;
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            if(nm!=null)nm.cancel(NOTICE);
            return true;
        }catch(Exception e){return false;}
    }
    static boolean quiet(Context c,int t,long now){
        SharedPreferences p=prefs(c);
        return !enabled(c)||focusing||now<p.getLong("mute",0)||NudgePolicy.quiet(t,p.getInt("from",1410),p.getInt("until",420));
    }
    static boolean ready(Context c,String kind,long now){
        return NudgePolicy.ready(now,history(c).getLong("last:"+kind,0),feedback(c,kind,true,now));
    }
    static int minute(){
        Calendar t=Calendar.getInstance();
        return t.get(Calendar.HOUR_OF_DAY)*60+t.get(Calendar.MINUTE);
    }
    static void inspect(Context c) throws Exception {
        long now=System.currentTimeMillis();
        String day=Store.todayDate();
        int time=minute();
        if(!enabled(c))return;
        PowerManager power=c.getSystemService(PowerManager.class);
        BatteryManager battery=c.getSystemService(BatteryManager.class);
        KeyguardManager lock=c.getSystemService(KeyguardManager.class);
        boolean interactive=power!=null && power.isInteractive() && lock!=null && !lock.isKeyguardLocked();
        UsageWindow sample=null;
        if(time>=1350 && collects(c) && !day.equals(prefs(c).getString("captured",""))){
            sample=UsageWindow.read(c,now);
            if(sample.observed && collects(c)){
                sample.store(c,day);
                prefs(c).edit().putString("captured",day).apply();
            }
        }
        if(!focusing && NudgePolicy.digest(time,battery!=null&&battery.isCharging(),power!=null&&!power.isInteractive(),
                DigestMemory.saved(c).contains(day)||DigestMemory.drafts(c).contains(day)) && enabled(c))DigestMemory.generate(c,day,false);
        if(!interactive || quiet(c,time,now))return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm==null || !nm.areNotificationsEnabled() || nm.getCurrentInterruptionFilter()==NotificationManager.INTERRUPTION_FILTER_NONE)return;
        SharedPreferences log=history(c);
        if(now-log.getLong("last",0)<(log.contains("active")?7200000:900000))return;
        JSONObject first=null,priority=null,due=null;
        Set<String> worked=null;
        for(JSONObject t:TaskQueue.load(c,false)){
            long end=t.optLong("end");
            boolean deadline=t.optBoolean("hasDeadline",t.optJSONArray("leads")!=null&&t.optJSONArray("leads").length()>0);
            String plan=t.optString("plannedDate");
            boolean today=day.equals(plan)||deadline&&day.equals(Store.dateOf(end));
            if(first==null && (today || !plan.isEmpty()&&plan.compareTo(day)<0))first=t;
            if(priority==null && (today||plan.isEmpty()) && (t.optBoolean("focused")||today&&t.optInt("sortOrder",-1)==0))priority=t;
            if(deadline && NudgePolicy.risk(end-now,0) && (due==null||end<due.optLong("end"))){
                if(worked==null){
                    worked=new HashSet<>();
                    for(JSONObject s:Store.loadSessions(c))if(s.optInt("durationSec")>0)worked.add(s.optString("taskId"));
                }
                if(!worked.contains(t.optString("id")))due=t;
            }
        }
        String kind,title,body;JSONObject target;
        int start=prefs(c).getInt("morning",420);
        if(due!=null && ready(c,"risk",now)){
            kind="risk";target=due;title="截止前还没有专注记录";
            long left=(due.optLong("end")-now+59999)/60000;
            body="还剩 "+left+" 分钟。"+(left<due.optInt("focusMins",25)?"少于计划的一轮，可调整排期。":"可以先做 15 分钟。");
        }else if(time>=start && time<start+120 && (priority!=null||first!=null)
                && !day.equals(log.getString("morning","")) && ready(c,"morning",now)){
            kind="morning";title="今天先做这一件";target=priority==null?first:priority;
            body="今天安排了 "+Store.loadDailyPlan(c,day).getJSONArray("blocks").length()+" 个时间块。";
        }else{
            if(!collects(c) || priority==null && time<1380)return;
            if(sample==null)sample=UsageWindow.read(c,now);
            if(NudgePolicy.night(time,sample.late,sample.switches) && ready(c,"night",now)){
                kind="night";title="准备收尾吗？";target=null;
                body="23 点后已使用约 "+sample.late/60000+" 分钟。可以先看日结草稿。";
            }else if(NudgePolicy.scrolling(sample.continuous,priority!=null,feedback(c,"scroll",true,now))
                    && !day.equals(log.getString("skip","")) && ready(c,"scroll",now)){
                kind="scroll";title="回到今天的重点？";target=priority;
                body="社交或娱乐应用已连续使用 "+sample.continuous/60000+" 分钟。";
            }else return;
        }
        if(target!=null)body=DigestMemory.clean(target.optString("title"),40)+" · "+body;
        post(c,nm,kind,target,title,body,now,day);
    }

    static String[] actions(String kind){
        switch(kind){
            case "night":return new String[]{"生成日结","静音到早晨"};
            case "morning":return new String[]{"设为今日重点","调整计划"};
            case "scroll":return new String[]{"专注 15 分钟","今天忽略此类"};
            default:return new String[]{"专注 15 分钟","预览顺延到明天"};
        }
    }
    private static PendingIntent open(Context c,String token,int choice){
        Intent i=new Intent(c,Main.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.parse("grow://suggestion/"+token+"/"+choice)).putExtra("suggestion",token).putExtra("choice",choice);
        return PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static synchronized void post(Context c,NotificationManager nm,String kind,JSONObject task,String title,String body,long now,String day) throws Exception {
        SharedPreferences db=history(c);
        if(quiet(c,minute(),now))return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"主动建议",NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel channel=nm.getNotificationChannel(CHANNEL);
        if(channel==null || channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
        String id=UUID.randomUUID().toString();
        JSONObject event=new JSONObject().put("kind",kind).put("at",now).put("date",day)
                .put("id",task==null?"":task.optString("id")).put("end",task==null?0:task.optLong("end"))
                .put("plannedDate",task==null?"":task.optString("plannedDate"));
        Intent dismiss=new Intent(c,AssistReceiver.class).setAction("dismiss").putExtra("ticket",id).setData(Uri.parse("grow://dismiss/"+id));
        Notification.Builder b=new Notification.Builder(c,CHANNEL).setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body)).setSmallIcon(R.drawable.ic_notify_sprout)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setTimeoutAfter(7200000)
                .setContentIntent(open(c,id,-1)).setDeleteIntent(PendingIntent.getBroadcast(c,0,dismiss,
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        String[] a=actions(kind);
        for(int k=0;k<a.length;k++)b.addAction(new Notification.Action.Builder(R.drawable.ic_notify_sprout,a[k],open(c,id,k)).build());
        SharedPreferences.Editor w=db.edit().putString("active",id).putString("event:"+id,event.toString())
                .putLong("last",now).putLong("last:"+kind,now);
        if(kind.equals("morning"))w.putString("morning",day);
        for(Map.Entry<String,?> item:db.getAll().entrySet())if(item.getKey().startsWith("event:")){
            try{if(now-new JSONObject(item.getValue().toString()).getLong("at")>2592000000L)w.remove(item.getKey());}
            catch(Exception e){w.remove(item.getKey());}
        }
        if(!w.commit())return;
        try{nm.notify(NOTICE,b.build());}
        catch(RuntimeException ex){db.edit().remove("active").remove("last").remove("last:"+kind).remove("event:"+id).apply();}
    }
}
