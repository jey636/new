package cn.grow.personal;

import android.app.AppOpsManager;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.util.*;
import org.json.*;

final class UsageWindow {
    long continuous,lit,late;
    int switches;
    final long[] hourly=new long[24];
    private final Map<String,Boolean> categories=new HashMap<>();
    private void countLeisure(Context c,String pkg,long from,long until,Calendar clock){
        if(!categories.computeIfAbsent(pkg,name->leisure(c,name)))return;
        while(from<until){
            clock.setTimeInMillis(from);
            int hour=clock.get(Calendar.HOUR_OF_DAY);
            long next=from+3600000L-clock.get(Calendar.MINUTE)*60000L-clock.get(Calendar.SECOND)*1000L-clock.get(Calendar.MILLISECOND);
            long end=Math.min(until,next);
            hourly[hour]+=end-from;
            from=end;
        }
    }
    boolean observed;
    final Map<String,Long> totals=new HashMap<>();

    static boolean allowed(Context c){
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        return Build.VERSION.SDK_INT>=28 && ops!=null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    static boolean leisure(Context c,String pkg){
        if(pkg==null)return false;
        if(Arrays.asList("com.ss.android.ugc.aweme","com.xingin.xhs","tv.danmaku.bili","com.smile.gifmaker",
                "com.google.android.youtube","com.instagram.android","com.zhiliaoapp.musically","com.twitter.android").contains(pkg))return true;
        try{
            int k=c.getPackageManager().getApplicationInfo(pkg,0).category;
            return k==ApplicationInfo.CATEGORY_SOCIAL || k==ApplicationInfo.CATEGORY_VIDEO || k==ApplicationInfo.CATEGORY_GAME;
        }catch(Exception e){return false;}
    }
    static UsageWindow read(Context c,long now){
        UsageWindow out=new UsageWindow();
        UsageStatsManager mgr=c.getSystemService(UsageStatsManager.class);
        if(mgr==null || !allowed(c))return out;
        Calendar cal=Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
        long day=cal.getTimeInMillis(),prev=day,from=0;
        cal.set(Calendar.HOUR_OF_DAY,23);
        long night=cal.getTimeInMillis();
        UsageEvents events=mgr.queryEvents(day-3600000,now);
        if(events==null)return out;
        UsageEvents.Event e=new UsageEvents.Event();
        String active=null,last=null;
        boolean awake=false;
        while(true){
            boolean more=events.hasNextEvent() && events.getNextEvent(e);
            long t=more?Math.max(day,Math.min(now,e.getTimeStamp())):now;
            if(awake && t>prev){
                out.lit+=t-prev;
                out.late+=Math.max(0,t-Math.max(night,prev));
                if(active!=null){
                    out.totals.put(active,out.totals.getOrDefault(active,0L)+t-prev);
                    out.countLeisure(c,active,prev,t,cal);
                }
            }
            prev=t;
            if(!more)break;
            String pkg=e.getPackageName();
            switch(e.getEventType()){
                case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                case UsageEvents.Event.KEYGUARD_SHOWN:
                    awake=false;active=last=null;break;
                case UsageEvents.Event.SCREEN_INTERACTIVE:
                case UsageEvents.Event.KEYGUARD_HIDDEN:
                    awake=out.observed=true;break;
                case UsageEvents.Event.MOVE_TO_FOREGROUND:
                    awake=out.observed=true;
                    if(pkg!=null && !pkg.equals(active)){
                        if(t>=Math.max(night,now-900000)&&last!=null&&!last.equals(pkg))out.switches++;
                        active=last=pkg;from=t;
                    }
                    break;
                case UsageEvents.Event.MOVE_TO_BACKGROUND:
                    if(active!=null && active.equals(pkg))active=null;
                    break;
            }
        }
        if(awake && leisure(c,active))out.continuous=now-from;
        return out;
    }
    void store(Context c,String day) throws Exception {
        if(!observed || !day.equals(Store.todayDate()))return;
        JSONArray top=new JSONArray();
        List<String> names=new ArrayList<>(totals.keySet());
        names.sort((a,b)->Long.compare(totals.get(b),totals.get(a)));
        for(String pkg:names){
            if(top.length()==5)break;
            String label=pkg;
            try{
                PackageManager pm=c.getPackageManager();
                label=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();
            }catch(Exception ignored){}
            top.put(label+" · "+Math.max(1,Math.round(totals.get(pkg)/60000.0))+" 分");
        }
        synchronized(UsageWindow.class){
            SharedPreferences db=Store.usageDb(c);
            JSONObject row=new JSONObject(db.getString(day,"{}"));
            row.put("date",day);
            if(!row.has("totalMinutes"))row.put("totalMinutes",Math.min(1440,Math.round(lit/60000.0)));
            if(!row.has("topApps") || row.getJSONArray("topApps").length()==0)row.put("topApps",top);
            JSONArray hours=new JSONArray();
            for(int h=0;h<24;h++)hours.put(Math.min(60,Math.round(hourly[h]/60000.0)));
            if(!row.has("leisureByHour"))row.put("leisureByHour",hours);
            if(AssistReceiver.collects(c) && db.edit().putString(day,Store.phoneRecord(row).toString()).commit())GrowWidget.refreshAll(c);
        }
    }
    static synchronized boolean append(Context c,String day,String value) throws Exception {
        String line=DigestMemory.clean(value,500);
        if(line.isEmpty() || !day.equals(Store.todayDate()))return false;
        SharedPreferences db=Store.usageDb(c);
        JSONObject row=new JSONObject(db.getString(day,"{}")).put("date",day);
        String old=row.optString("valuableNotes");
        if(Arrays.asList(old.split("\\n")).contains(line))return false;
        row.put("valuableNotes",old.isEmpty()?line:old+"\n"+line);
        return db.edit().putString(day,Store.phoneRecord(row).toString()).commit();
    }
}
