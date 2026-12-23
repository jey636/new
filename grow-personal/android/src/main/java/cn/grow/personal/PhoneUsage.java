package cn.grow.personal;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class PhoneUsage {
    private static final String[] FIELDS={"totalMinutes","productivePct","leisurePct","topApps","valuableNotes","triggers"};
    static final String COPY="复制 AI 复盘包", EXPORT="导出清洗轻量 JSON";
    static final int REQUEST=107;

    static void toast(Main m,String message){Toast.makeText(m,message,Toast.LENGTH_LONG).show();}

    static void output(Main m,int mode,String day,Uri uri){
        if(!Store.validPlanDate(day)){toast(m,"请检查记录日期");return;}
        new Thread(()->{
            try {
                AiBridge bridge=new AiBridge();
                JSONObject doc=Store.backupData(m,null);
                String text=uri==null?bridge.pack(doc,mode,day):bridge.cleanBackupForAI(doc).toString();
                if(uri!=null){
                    try(OutputStream out=m.getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        out.write(text.getBytes("UTF-8"));
                    }
                }
                m.runOnUiThread(()->{
                    if(m.isDestroyed())return;
                    if(uri==null){
                        android.content.ClipboardManager cb=m.getSystemService(android.content.ClipboardManager.class);
                        if(cb==null){toast(m,"剪贴板不可用");return;}
                        try{cb.setPrimaryClip(ClipData.newPlainText("AI 复盘",text));}
                        catch(RuntimeException e){toast(m,"复制失败，可尝试导出文件");return;}
                    }
                    toast(m,(uri==null?"已复制":"已导出")+" · 已剥离 "+bridge.stripped+" 项");
                });
            }catch(Exception e){m.runOnUiThread(()->toast(m,"整理失败，请检查已保存的数据和存储空间"));}
        },"local-review").start();
    }

    static void copy(Main m,String day){
        AlertDialog menu=CraftViews.createGlassMenu(m,m.th,m.liquidGlass,"仅复制已保存的记录",AiBridge.MODES,-1,
            i->{if(i>=0 && i<3)output(m,i,day,null);});
        m.registerDialog(menu);
        menu.show();
    }

    static void export(Main m){
        try{
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE,"grow-ai-"+Store.todayDate()+".json");
            m.startActivityForResult(intent,REQUEST);
        }catch(Exception e){toast(m,"无法打开文件保存器");}
    }

    static void reviewCard(Main m,LinearLayout parent,EditText date){
        LinearLayout card=new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(m.round(m.RECESSED,0,16));
        card.setPadding(m.dp(8),m.dp(6),m.dp(8),m.dp(6));
        parent.addView(card,m.vParams(0,10));
        Button record=m.styledButton(card,"用机记录",m.ACCENT_SOFT,m.ACCENT,0,12,8,12,null);
        record.setLayoutParams(m.vParams(0,4));
        Runnable sync=()->{
            String day=date.getText().toString().trim();
            JSONObject item=read(m,day);
            record.setText("用机记录    "+(item.has("totalMinutes")?item.optString("totalMinutes")+" 分钟":item.has("date")?"已记录":"添加")+"   ›");
        };
        sync.run();
        date.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){sync.run();}
        });
        record.setOnClickListener(v->edit(m,date.getText().toString().trim(),sync));
        AssistPanel.button(m,card,"专注 × 用机    双轨复盘与 AI 日结  ›",()->{
            String selected=date.getText().toString().trim();
            if(Store.validPlanDate(selected))AssistPanel.memory(m,selected);
            else toast(m,"请检查复盘日期");
        });
        LinearLayout row=new LinearLayout(m);
        card.addView(row,m.vParams(0,0));
        m.styledButton(row,COPY,m.RECESSED,m.INK,0,10,3,12,v->copy(m,date.getText().toString().trim()))
            .setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        m.styledButton(row,EXPORT,m.RECESSED,m.INK,0,10,3,12,v->export(m))
            .setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
    }

    static JSONObject read(Main m,String date){
        try{return new JSONObject(Store.usageDb(m).getString(date,"{}"));}
        catch(Exception e){return new JSONObject();}
    }

    static void render(Main m){
        String selected=ReviewSurface.selectedDay(m);
        m.text(m.page,TabAnalytics.dateHeading(selected),18,m.INK,true);
        AssistPanel.button(m,m.page,AssistReceiver.enabled(m)?"主动助手  ·  已开启":"主动助手  ·  设置提醒",()->AssistPanel.options(m));
        AssistPanel.button(m,m.page,"日结草稿与近况",()->AssistPanel.memory(m,selected));
        String today=Store.todayDate();
        m.styledButton(m.page,"记录用机  ·  "+selected,m.ACCENT,m.ON_ACCENT,0,14,12,14,v->edit(m,selected,m::home))
            .setLayoutParams(m.vParams(14,10));
        m.styledButton(m.page,"补录其他日期",m.RECESSED,m.INK,0,12,10,12,v->{
            Calendar now=Calendar.getInstance();
            new android.app.DatePickerDialog(m,(picker,y,month,d)->edit(m,String.format(Locale.US,"%04d-%02d-%02d",y,month+1,d),m::home),
                now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH)).show();
        }).setLayoutParams(m.vParams(0,12));
        m.styledButton(m.page,"写当日复盘",m.ACCENT_SOFT,m.ACCENT,0,12,10,12,v->TabAnalytics.openDailyReflection(m,selected))
            .setLayoutParams(m.vParams(0,12));
        m.text(m.page,"近 7 天",16,m.INK,true);
        for(int i=0;i<7;i++){
            String date=Store.shiftDate(today,-i);
            JSONObject u=read(m,date);
            String label=date.substring(5)+"   "+(u.has("totalMinutes")?u.optString("totalMinutes")+" 分钟":u.has("date")?"已记录":"＋");
            if(u.has("productivePct"))label+="   有效 "+u.optString("productivePct")+"%";
            if(u.has("leisurePct"))label+="   刷屏 "+u.optString("leisurePct")+"%";
            Button b=m.styledButton(m.page,label,m.RECESSED,m.INK,0,12,12,14,v->edit(m,date,m::home));
            b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            b.setLayoutParams(m.vParams(6,0));
        }
    }

    private static List<String> parts(String s){
        Set<String> items=new LinkedHashSet<>();
        for(String name:s.split("[,，、;；\\n]"))if(!name.trim().isEmpty())items.add(name.trim());
        return new ArrayList<>(items);
    }

    static void edit(Main m,String date,Runnable done){
        if(!Store.validPlanDate(date)){toast(m,"请检查日期");return;}
        JSONObject before=read(m,date);
        LinearLayout box=new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(16),m.dp(10),m.dp(16),m.dp(12));
        ScrollView scroll=new ScrollView(m);
        scroll.addView(box);
        AlertDialog dlg=CraftViews.createGlassSheet(m,m.th,m.liquidGlass,scroll,true,true);
        m.text(box,"用机记录    "+date,18,m.INK,true);
        String[] hints={"总分钟","有效 %","刷屏 %","常用应用，逗号分隔","有价值的内容","触发点，可多选或输入"};
        EditText[] fields=new EditText[6];
        LinearLayout nums=new LinearLayout(m);
        box.addView(nums,m.vParams(10,0));
        for(int i=0;i<fields.length;i++){
            EditText e=fields[i]=new EditText(m);
            e.setContentDescription(hints[i]);e.setHint(hints[i]);e.setHintTextColor(m.SUB);
            e.setTextColor(m.INK);e.setTextSize(14*m.fontScale);
            String k=FIELDS[i];
            JSONArray a=before.optJSONArray(k);
            if(a==null)e.setText(before.optString(k,""));
            else{
                List<String> names=new ArrayList<>();
                for(int j=0;j<a.length();j++)names.add(a.optString(j));
                e.setText(TextUtils.join("、",names));
            }
            if(i<3){
                e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                LinearLayout col=new LinearLayout(m);
                col.setOrientation(LinearLayout.VERTICAL);
                nums.addView(col,new LinearLayout.LayoutParams(0,-2,1));
                m.text(col,hints[i],12,m.SUB,true);
                e.setHint("—");
                col.addView(e,m.vParams(0,0));
            }else box.addView(e,m.vParams(4,0));
        }
        LinearLayout tags=new LinearLayout(m);
        HorizontalScrollView strip=new HorizontalScrollView(m);
        strip.addView(tags);
        box.addView(strip,m.vParams(6,10));
        for(String label:new String[]{"睡前","通知","等候","疲惫","无聊","推荐流"}){
            Button tag=m.styledButton(tags,label,m.RECESSED,m.INK,0,12,13,10,v->{
                List<String> selected=parts(fields[5].getText().toString());
                if(!selected.remove(label))selected.add(label);
                fields[5].setText(TextUtils.join("、",selected));
            });
            tag.setMinimumHeight(m.dp(44));
        }
        m.styledButton(box,"保存用机记录",m.ACCENT,m.ON_ACCENT,0,14,12,14,v->{
            try{
                JSONObject out=new JSONObject().put("date",date);
                for(int i=0;i<fields.length;i++){
                    String value=fields[i].getText().toString().trim();
                    if(!value.isEmpty())out.put(FIELDS[i],i==3||i==5?new JSONArray(parts(value)):value);
                }
                if(out.length()==1){toast(m,"未填写，原记录保持不变");return;}
                if(before.has("leisureByHour"))out.put("leisureByHour",before.getJSONArray("leisureByHour"));
                String saved=Store.phoneRecord(out).toString();
                synchronized(UsageWindow.class){
                    if(!before.toString().equals(read(m,date).toString())){toast(m,"记录已变化，请重新打开");return;}
                    if(!Store.usageDb(m).edit().putString(date,saved).commit())throw new IOException();
                }
                GrowWidget.refreshAll(m);dlg.dismiss();done.run();
            }catch(Exception e){toast(m,"未保存。分钟应为 0–1440，占比之和不超过 100%");}
        }).setLayoutParams(m.vParams(0,0));
        m.registerDialog(dlg);dlg.show();
    }
}
