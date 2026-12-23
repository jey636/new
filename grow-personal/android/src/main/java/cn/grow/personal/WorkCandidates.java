package cn.grow.personal;

import android.content.Context;
import java.util.*;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.json.JSONException;

/** Local evidence only. A suggestion is never a ledger entry. */
final class WorkCandidates {
    private static final Pattern BLOCKED=Pattern.compile("卡住|卡壳|受阻|返工|反复核对");

    static final class Pick {
        final String stage, late;
        final Set<String> days=new HashSet<>();
        boolean blocked;
        Pick(String stage,String late){this.stage=stage;this.late=late;}
        int score(){return (blocked?1:0)+(late.isEmpty()?0:1)+(days.size()>=2?1:0);}
        String reason(){
            ArrayList<String> why=new ArrayList<>();
            if(blocked)why.add("手记含卡点词");
            if(!late.isEmpty())why.add("原计划 "+late);
            if(days.size()>=2)why.add(days.size()+" 天有专注");
            return String.join(" · ",why);
        }
    }

    static List<Pick> find(Context c,String today) throws JSONException {
        Set<String> recent=new HashSet<>();
        for(int n=0;n<7;n++)recent.add(Store.shiftDate(today,-n));
        Map<String,Pick> byId=new HashMap<>();
        for(JSONObject task:TaskQueue.load(c,false)){
            String day=task.optString("plannedDate");
            byId.put(task.optString("id"),new Pick(task.optString("title"),
                recent.contains(day)&&!today.equals(day)?day:""));
        }
        for(JSONObject s:Store.loadSessions(c)){
            Pick item=byId.get(s.optString("taskId"));
            String day=s.optString("date");
            if(item!=null && recent.contains(day) && s.optLong("durationSec")>0)item.days.add(day);
        }
        for(JSONObject j:Store.loadExperiences(c)){
            Pick item=byId.get(j.optString("taskId"));
            if(item==null || item.blocked || !recent.contains(j.optString("date")))continue;
            if(j.optBoolean("isDraft") || j.optBoolean("draft") || !j.optBoolean("saved",true)
                || "草稿".equals(j.optString("status")) || "draft".equalsIgnoreCase(j.optString("status")))continue;
            item.blocked=BLOCKED.matcher(j.optString("body")).find();
        }
        Set<String> known=new HashSet<>();
        for(JSONObject it:Store.loadWorkAudit(c))
            if(recent.contains(it.optString("date")))known.add(DigestMemory.clean(it.optString("stage"),100));
        ArrayList<Pick> ranked=new ArrayList<>();
        for(Pick p:byId.values())if(p.score()>0)ranked.add(p);
        ranked.sort(Comparator.comparingInt(Pick::score).reversed()
            .thenComparingInt(p->-p.days.size()).thenComparing(p->p.stage));
        ArrayList<Pick> out=new ArrayList<>();
        for(Pick p:ranked){
            String safe=DigestMemory.clean(p.stage,100);
            if(safe.isEmpty() || !known.add(safe))continue;
            Pick clean=new Pick(safe,p.late);
            clean.blocked=p.blocked;
            clean.days.addAll(p.days);
            out.add(clean);
            if(out.size()==3)break;
        }
        return out;
    }
}
