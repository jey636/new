package cn.grow.personal;

import android.content.*;
import java.util.*;
import org.json.*;

final class DigestMemory {
    static SharedPreferences drafts(Context c){return c.getSharedPreferences("ai_digest_drafts",0);}
    static SharedPreferences saved(Context c){return c.getSharedPreferences("ai_digests",0);}
    static String clean(String input,int max) throws JSONException {
        String text=new AiBridge().cleanBackupForAI(new JSONObject().put("content",input))
            .optString("content").replaceAll("[\\r\\n]+"," ").trim();
        return text.substring(0,Math.min(max,text.length()));
    }
    static synchronized void generate(Context c,String day,boolean manual) throws Exception {
        if(!manual && (drafts(c).contains(day)||saved(c).contains(day)))return;
        int done=0,open=0,seconds=0;
        JSONArray steps=new JSONArray(),actions=new JSONArray();
        for(JSONObject s:Store.loadSessions(c))if(day.equals(s.optString("date"))){
            int duration=Math.max(0,s.optInt("durationSec"));
            seconds+=duration;
            if(steps.length()<5)steps.put(new JSONObject().put("taskId",s.optString("taskId"))
                .put("progress",clean(s.optString("taskTitle"),60)+" · "+Store.formatSeconds(duration)));
        }
        for(JSONObject t:TaskQueue.load(c,true)){
            if(t.optBoolean("done")){
                if(t.optLong("completedAt")>0 && day.equals(Store.dateOf(t.optLong("completedAt"))))done++;
                continue;
            }
            String plan=t.optString("plannedDate");
            if(plan.isEmpty() && t.optBoolean("hasDeadline"))plan=Store.dateOf(t.optLong("end"));
            if(plan.isEmpty() || plan.compareTo(day)>0)continue;
            open++;
            if(actions.length()==0)actions.put("先给「"+clean(t.optString("title"),55)+"」留 15 分钟");
        }
        actions.put("睡前 30 分钟停用娱乐应用");
        JSONObject usage=new AiBridge().cleanBackupForAI(new JSONObject(Store.usageDb(c).getString(day,"{}")));
        JSONObject draft=new JSONObject().put("date",day).put("done",done).put("open",open)
            .put("focusSeconds",seconds).put("steps",steps).put("usage",usage).put("actions",actions);
        if(!drafts(c).edit().putString(day,draft.toString()).commit())throw new JSONException("未写入");
    }
    static synchronized boolean confirm(Context c,String day,String snapshot){
        if(!snapshot.equals(drafts(c).getString(day,null)))return false;
        if(!saved(c).edit().putString(day,snapshot).commit())return false;
        drafts(c).edit().remove(day).commit();
        return true;
    }
    static String show(JSONObject d) throws JSONException {
        JSONObject u=d.getJSONObject("usage");
        StringBuilder b=new StringBuilder("完成 "+d.getInt("done")+" 项 · 待办 "+d.getInt("open")+" 项\n专注 "+Store.formatSeconds(d.getInt("focusSeconds")));
        if(u.has("totalMinutes"))b.append(" · 用机 ").append(u.getInt("totalMinutes")).append(" 分");
        if(u.has("productivePct"))b.append(" · 有效 ").append(u.get("productivePct")).append("%");
        if(u.has("leisurePct"))b.append(" · 刷屏 ").append(u.get("leisurePct")).append("%");
        if(!d.optString("summary").trim().isEmpty())b.append("\n").append(d.optString("summary"));
        if(u.has("triggers"))b.append("\n触发点  ").append(u.getJSONArray("triggers").join("、").replace("\"",""));
        if(u.has("valuableNotes"))b.append("\n收集  ").append(u.getString("valuableNotes"));
        JSONArray steps=d.getJSONArray("steps"),actions=d.getJSONArray("actions");
        for(int i=0;i<steps.length();i++)b.append("\n· ").append(steps.getJSONObject(i).getString("progress"));
        JSONArray progress=d.optJSONArray("progress");
        if(steps.length()==0 && progress!=null)for(int i=0;i<Math.min(progress.length(),5);i++){
            JSONObject s=progress.optJSONObject(i);
            if(s!=null)b.append("\n· ").append(s.optString("title")).append(" · ").append(Store.formatSeconds(s.optInt("seconds")));
        }
        for(int i=0;i<actions.length();i++)b.append("\n明日  ").append(actions.getString(i));
        return b.toString();
    }
    static String rollup(Context c,int days){
        int done=0,seconds=0,rows=0,total=0,measured=0;
        Map<String,Integer> tags=new TreeMap<>();
        String today=Store.todayDate();
        for(int i=0;i<days;i++)try{
            String raw=saved(c).getString(Store.shiftDate(today,-i),null);
            if(raw==null)continue;
            JSONObject d=new JSONObject(raw),u=d.getJSONObject("usage");
            rows++;done+=d.getInt("done");seconds+=d.getInt("focusSeconds");
            if(u.has("totalMinutes")){measured++;total+=u.getInt("totalMinutes");}
            JSONArray a=u.optJSONArray("triggers");
            if(a!=null)for(int k=0;k<a.length();k++){
                String tag=a.getString(k);tags.put(tag,tags.getOrDefault(tag,0)+1);
            }
        }catch(Exception ignored){}
        if(rows==0)return "近 "+days+" 天还没有确认的日结";
        String line="近 "+days+" 天 · 已确认 "+rows+" 天 · 完成 "+done+" 项 · 专注 "+Store.formatSeconds(seconds);
        if(measured>0)line+=" · 日均用机 "+Math.round((float)total/measured)+" 分（"+measured+" 天）";
        if(!tags.isEmpty())line+="\n常见触发点  "+Collections.max(tags.entrySet(),Map.Entry.comparingByValue()).getKey();
        return line;
    }
}
