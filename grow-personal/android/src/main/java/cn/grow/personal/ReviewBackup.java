package cn.grow.personal;

import android.content.*;
import org.json.*;
import java.io.IOException;
import java.util.*;

final class ReviewBackup {
    static SharedPreferences queue(Context c){return c.getSharedPreferences("ai_action_queue",0);}
    static SharedPreferences weeks(Context c){return c.getSharedPreferences("ai_digest_weeks",0);}
    static SharedPreferences table(Context c,int section){
        return section==0?DigestMemory.saved(c):section==1?weeks(c):queue(c);
    }
    static String key(JSONObject row,int section){
        return row.optString(section==2?"id":"date");
    }
    static JSONObject normalize(JSONObject raw,boolean action) throws Exception {
        if(raw==null)throw new IOException("建议或日结格式无效");
        JSONObject item=new JSONObject(raw.toString());
        String date=item.optString("date",item.optString("day"));
        if(!Store.validPlanDate(date))throw new IOException("日结或建议日期无效");
        item.put("date",date);
        if(action){
            if(!(item.opt("id") instanceof String) || item.optString("id").trim().isEmpty() || !Arrays.asList("reschedule","split","ledger").contains(item.optString("kind")))
                throw new IOException("无法识别建议类型");
            return item.put("status","pending");
        }
        String period=item.optString("period","day");
        if(!period.equals("day")&&!period.equals("week"))throw new IOException("日结周期无效");
        item.put("period",period);
        for(String[] pair:new String[][]{{"done","completed"},{"open","pending"},{"focusSeconds","seconds"}}){
            Object v=item.has(pair[0])?item.opt(pair[0]):item.opt(pair[1]);
            if(v!=null && (!(v instanceof Number)||((Number)v).doubleValue()<0||((Number)v).doubleValue()!=((Number)v).intValue()))
                throw new IOException("日结统计无效");
            item.put(pair[0],v==null?0:v);
        }
        if(!item.has("usage"))item.put("usage",new JSONObject());
        if(!item.has("actions"))item.put("actions",new JSONArray());
        if(!item.has("steps"))item.put("steps",new JSONArray());
        if(item.optJSONObject("usage")==null || item.optJSONArray("actions")==null || item.optJSONArray("steps")==null)
            throw new IOException("日结内容无效");
        return item;
    }
    static JSONArray export(Context c,boolean action) throws Exception {
        JSONArray out=new JSONArray();
        for(int i=action?2:0;i<=(action?2:1);i++){
            SharedPreferences db=table(c,i);
            for(String key:new TreeSet<>(db.getAll().keySet())){
                JSONObject row=normalize(new JSONObject(db.getString(key,"")),action);
                if(!action)row.put("period",i==0?"day":"week");
                out.put(row);
            }
        }
        return out;
    }
    final List<Map<String,String>> additions=Arrays.asList(new LinkedHashMap<>(),new LinkedHashMap<>(),new LinkedHashMap<>());
    int skipped;
    boolean present;
    void inspect(Context c,JSONObject doc) throws Exception {
        for(String name:new String[]{"aiDigests","aiActionQueue"}){
            JSONArray rows=doc.optJSONArray(name);
            if(rows==null)continue;
            present=true;
            for(int i=0;i<rows.length();i++){
                boolean action=name.equals("aiActionQueue");
                JSONObject row=normalize(rows.optJSONObject(i),action);
                int section=action?2:row.optString("period").equals("week")?1:0;
                String key=key(row,section);
                Map<String,String> batch=additions.get(section);
                if(table(c,section).contains(key)||batch.containsKey(key)){skipped++;continue;}
                batch.put(key,row.toString());
            }
        }
    }
    String preview(){
        return present?"• 已确认日结与周报 "+(additions.get(0).size()+additions.get(1).size())+" 条 · 待审批建议 "+additions.get(2).size()+" 条（跳过 "+skipped+" 条）\n":"";
    }
    void commit(Context c) throws IOException {
        for(int i=0;i<3;i++){
            if(additions.get(i).isEmpty())continue;
            SharedPreferences db=table(c,i);
            SharedPreferences.Editor out=db.edit();
            for(Map.Entry<String,String> row:additions.get(i).entrySet())
                if(!db.contains(row.getKey()))out.putString(row.getKey(),row.getValue());
            if(!out.commit())throw new IOException("日结或建议保存失败");
        }
    }
}
