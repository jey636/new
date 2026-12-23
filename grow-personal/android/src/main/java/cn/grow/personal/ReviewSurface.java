package cn.grow.personal;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.util.*;

final class ReviewSurface {
    static String list(JSONObject u,String key) {
        JSONArray a=u.optJSONArray(key);
        List<String> labels=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length();i++)labels.add(a.optString(i));
        return TextUtils.join("、",labels);
    }
    static String pct(JSONObject u,String key){
        return u.has(key)?u.optString(key)+"%":"—";
    }
    static void topApps(Main m,String day,Runnable refresh){
        JSONObject u=PhoneUsage.read(m,day);
        LinearLayout col=new LinearLayout(m);
        AlertDialog sheet=AssistPanel.sheet(m,col);
        m.text(col,day+"   用机",19,m.INK,true);
        m.text(col,(u.has("totalMinutes")?u.optString("totalMinutes")+" 分钟":"总时长未记录")
            +"  ·  有效 "+pct(u,"productivePct")+"  ·  刷屏 "+pct(u,"leisurePct"),14,m.SUB,false);
        JSONArray a=u.optJSONArray("topApps");
        if(a!=null && a.length()>0){
            for(int i=0;i<Math.min(5,a.length());i++)m.text(col,(i+1)+"    "+a.optString(i),15,m.INK,false).setLayoutParams(m.vParams(10,0));
        }else m.text(col,"还没有应用记录",14,m.SUB,false);
        AssistPanel.button(m,col,"记录或修改用机",()->{sheet.dismiss();PhoneUsage.edit(m,day,refresh);});
        AssistPanel.button(m,col,"查看双轨复盘",()->{sheet.dismiss();AssistPanel.memory(m,day);});
        sheet.show();
    }
    static void brief(Main m,LinearLayout paper,JSONObject t,int minutes){
        String day=Store.todayDate();
        LinearLayout row=new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        paper.addView(row,m.vParams(0,2));
        boolean am=Calendar.getInstance().get(Calendar.HOUR_OF_DAY)<12;
        TextView line=m.text(row,(am?"早安 · 先做 ":"建议保留 ")+minutes+" 分钟",12,m.SUB,true);
        line.setSingleLine(true);line.setEllipsize(TextUtils.TruncateAt.END);
        line.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        line.setOnClickListener(v->PlanCenter.open(m,0,day));
        line.setMinHeight(m.dp(42));line.setGravity(Gravity.CENTER_VERTICAL);
        if(!am)AssistReceiver.WORK.execute(()->{
            try{
                ScheduleConflict.Report report=ScheduleConflict.checkExistingTask(m,t);
                if(report!=null&&report.hasConflicts())m.runOnUiThread(()->{
                    if(line.isAttachedToWindow()){
                        line.setText("排期冲突 "+report.conflicts.size()+" 处  ›");line.setTextColor(m.AMBER_INK);
                        line.setOnClickListener(v->PlanCenter.open(m,0,Store.dateOf(report.startMs)));
                    }
                });
            }catch(Exception ignored){}
        });
        JSONObject u=PhoneUsage.read(m,day);
        LinearLayout pill=new LinearLayout(m);
        pill.setGravity(Gravity.CENTER_VERTICAL);pill.setMinimumHeight(m.dp(44));
        row.addView(pill,new LinearLayout.LayoutParams(-2,-2));
        boolean dark=android.graphics.Color.luminance(m.ELEVATED)<0.45f;
        for(int i=0;i<2;i++){
            String title=i==0?"有效 "+pct(u,"productivePct"):"刷屏 "+pct(u,"leisurePct");
            TextView chip=m.text(pill,title,11,i==0?(dark?0xffaeebc5:0xff155538):m.AMBER_INK,true);
            chip.setBackground(m.round(i==0?(dark?0xff184534:0xffdff2e6):m.AMBER_BG,0,12));
            chip.setPadding(m.dp(6),m.dp(5),m.dp(6),m.dp(5));
        }
        pill.setContentDescription("查看今日常用应用，有效 "+pct(u,"productivePct")+"，刷屏 "+pct(u,"leisurePct"));
        pill.setOnClickListener(v->topApps(m,day,m::home));
    }

    static void timeline(Main m,LinearLayout parent,String day){
        JSONObject usage=PhoneUsage.read(m,day);
        JSONArray hours=usage.optJSONArray("leisureByHour");
        Map<Integer,List<String>> lines=new TreeMap<>();
        JSONArray blocks=Store.loadDailyPlan(m,day).optJSONArray("blocks");
        for(int i=0;blocks!=null && i<blocks.length();i++){
            JSONObject b=blocks.optJSONObject(i);
            if(b==null)continue;
            int start=b.optInt("startMin");
            lines.computeIfAbsent(start/60,k->new ArrayList<>()).add(Store.formatMinOfDay(start)+"–"+
                Store.formatMinOfDay(b.optInt("endMin"))+"  "+b.optString("title"));
        }
        int total=0;
        for(JSONObject s:Store.loadSessions(m))if(day.equals(s.optString("date"))){
            int seconds=Math.max(0,s.optInt("durationSec"));
            total+=seconds;
            long start=s.optLong("startMs");
            int hour=-1;
            if(start>0 && day.equals(Store.dateOf(start))){
                Calendar cal=Calendar.getInstance();cal.setTimeInMillis(start);hour=cal.get(Calendar.HOUR_OF_DAY);
            }
            lines.computeIfAbsent(hour,k->new ArrayList<>()).add(s.optString("taskTitle","专注")+" · "+Store.formatSeconds(seconds));
        }
        if(hours!=null)for(int i=0;i<24;i++)if(hours.optInt(i)>0)lines.computeIfAbsent(i,k->new ArrayList<>());
        m.text(parent,"专注 "+Store.formatSeconds(total)+"    ·    用机 "+(usage.has("totalMinutes")?usage.optString("totalMinutes")+" 分钟":"未记录"),14,m.SUB,false);
        pair(m,parent,"计划与实际专注","娱乐 / 社交",true);
        if(lines.isEmpty())pair(m,parent,"暂无计划或专注",hours==null?"无分时数据":"暂无记录",false);
        for(Map.Entry<Integer,List<String>> e:lines.entrySet()){
            int h=e.getKey();
            String left=(h<0?"未分时":Store.formatMinOfDay(h*60))+"   "+TextUtils.join("\n",e.getValue());
            int value=hours==null||h<0?0:hours.optInt(h);
            pair(m,parent,left,value>0?value+" 分钟":"—",false);
        }
        if(hours==null && !lines.isEmpty())m.text(parent,"当天没有分时用机记录",12,m.SUB,false);
        String tags=list(usage,"triggers");
        m.text(parent,"有效 "+pct(usage,"productivePct")+"    刷屏 "+pct(usage,"leisurePct")+(tags.isEmpty()?"":"\n触发点  "+tags),14,m.INK,false);
        if(!usage.optString("valuableNotes").isEmpty())m.text(parent,"收集  "+usage.optString("valuableNotes"),14,m.SUB,false);
        m.text(parent,"AI 日结  ·  独立保存",16,m.INK,true).setLayoutParams(m.vParams(16,6));
    }
    static void pair(Main m,LinearLayout col,String left,String right,boolean heading){
        LinearLayout row=new LinearLayout(m);
        row.setPadding(m.dp(9),m.dp(7),m.dp(9),m.dp(7));
        row.setBackground(m.round(m.RECESSED,0,10));col.addView(row,m.vParams(4,4));
        m.text(row,left,13,m.INK,heading).setLayoutParams(new LinearLayout.LayoutParams(0,-2,2));
        TextView value=m.text(row,right,13,m.AMBER_INK,heading);
        value.setGravity(Gravity.END);
        value.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
    }
    static void propose(Main m,JSONObject task,String target){
        try{
            String day=Store.todayDate(),source=task.optString("plannedDate");
            if(target.equals(source)){m.note("已在该日计划中");return;}
            JSONObject draft=new JSONObject().put("id",UUID.randomUUID().toString()).put("date",day)
                .put("kind","reschedule").put("taskId",task.getString("id")).put("title",task.getString("title"))
                .put("fromDate",source).put("newDate",target).put("status","pending");
            SharedPreferences queue=ReviewBackup.queue(m);
            for(String key:queue.getAll().keySet()){
                JSONObject prev=new JSONObject(queue.getString(key,"{}"));
                if(task.optString("id").equals(prev.optString("taskId"))&&target.equals(prev.optString("newDate"))
                    &&source.equals(prev.optString("fromDate"))&&"reschedule".equals(prev.optString("kind"))){pending(m);return;}
            }
            if(!queue.edit().putString(draft.getString("id"),draft.toString()).commit())throw new JSONException("保存失败");
            pending(m);
        }catch(Exception e){m.note("未能保存建议");}
    }
    static void pending(Main m){
        LinearLayout col=new LinearLayout(m);
        AlertDialog d=AssistPanel.sheet(m,col);
        m.text(col,"待确认建议",19,m.INK,true);
        SharedPreferences queue=ReviewBackup.queue(m);
        if(queue.getAll().isEmpty())m.text(col,"没有待确认建议",14,m.SUB,false);
        for(String id:new TreeSet<>(queue.getAll().keySet()))try{
            String snapshot=queue.getString(id,"");
            JSONObject row=new JSONObject(snapshot);
            String taskId=row.optString("taskId"),date=row.optString("newDate"),today=Store.todayDate();
            JSONObject task=new JSONObject(Alarms.db(m).getString(taskId,"{}"));
            String title=task.optString("title",row.optString("title",row.optString("kind")));
            m.text(col,title,16,m.INK,true).setLayoutParams(m.vParams(14,4));
            if("reschedule".equals(row.optString("kind")) && !taskId.isEmpty() && taskId.equals(task.optString("id")) &&
                !task.optBoolean("done") && row.has("fromDate") && task.optString("plannedDate").equals(row.optString("fromDate"))
                && (today.equals(date)||DayPlan.tomorrow(today).equals(date))){
                String old=row.optString("fromDate");
                m.text(col,(old.isEmpty()?"未排期":old)+"  →  "+date+"\n只改计划日，截止提醒不变",13,m.SUB,false);
                AssistPanel.button(m,col,"确认改期",()->{
                    try{
                        if(!snapshot.equals(queue.getString(id,null)))throw new JSONException("过期");
                        TaskQueue.applyPlan(m,today,Collections.singletonList(task),Collections.singletonMap(taskId,date));
                        queue.edit().remove(id).apply();d.dismiss();m.home();m.note("已安排到 "+date);
                    }catch(Exception e){m.note("待办已变化，请重新确认");}
                });
            }else m.text(col,"请在原记录中核对，此项不会自动执行",13,m.SUB,false);
            AssistPanel.button(m,col,"忽略这条建议",()->{queue.edit().remove(id).apply();d.dismiss();pending(m);});
        }catch(Exception ignored){}
        d.show();
    }
}
