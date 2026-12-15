package app.yingbing.pad;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.Collator;
import static app.yingbing.pad.Ui.*;

public final class PickerActivity extends Activity {
    private static final class Entry {
        final ApplicationInfo info;
        final String label,pkg;
        final boolean game;
        Entry(ApplicationInfo ai,String label){
            info=ai;this.label=label;pkg=ai.packageName;game=ai.category==ApplicationInfo.CATEGORY_GAME;
        }
    }
    private final List<Entry> all=new ArrayList<>(), filtered=new ArrayList<>();
    private final Map<String,Drawable> icons=new LinkedHashMap<String,Drawable>(){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Drawable> e){return size()>56;}
    };
    private final ListAdapterImpl adapter=new ListAdapterImpl();
    private TextView status;
    private EditText search;
    private boolean loaded;
    private String current;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        current=new Prefs(this).selected();
        LinearLayout root=col(this);edges(this,root,false);root.setBackgroundColor(PAPER);
        LinearLayout content=col(this);pad(content,18,14);title(this,content,"选择游戏");
        search=new EditText(this);
        search.setHint("搜索名称或包名");search.setTextSize(16);search.setSingleLine(true);
        search.setTextColor(INK);search.setHintTextColor(SUB);search.setBackground(outlined(this,WHITE,LINE,16));
        pad(search,14,13);
        add(content,search,16);
        status=text(this,"正在读取可启动的应用…",13,SUB,false);add(content,status,11);
        add(root,content,0);
        ListView items=new ListView(this);items.setDividerHeight(0);items.setAdapter(adapter);
        items.setClipToPadding(false);items.setPadding(dp(this,13),0,dp(this,13),dp(this,14));
        root.addView(items,new LinearLayout.LayoutParams(W,0,1));setContentView(root);
        items.setOnItemClickListener((v,view,pos,id)->{
            Entry e=filtered.get(pos);
            if(!Prefs.allowed(this,e.pkg)){toast(this,"此应用无法映射");return;}
            new Prefs(this).select(e.pkg);finish();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int len,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
            public void afterTextChanged(Editable s){}
        });
        new Thread(this::query,"GameList").start();
    }
    private void query(){
        List<Entry> out=new ArrayList<>();
        try{
            PackageManager pm=getPackageManager();
            HashSet<String> seen=new HashSet<>();
            Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for(ResolveInfo r:pm.queryIntentActivities(intent,0)){
                ApplicationInfo info=r.activityInfo.applicationInfo;
                if(!seen.add(info.packageName) || !Prefs.allowed(this,info.packageName))continue;
                String label=r.loadLabel(pm).toString().replace('\n',' ').trim();
                out.add(new Entry(info,label));
            }
            Collator collator=Collator.getInstance(Locale.CHINA);
            out.sort((a,b)->{
                if(a.pkg.equals(current)!=b.pkg.equals(current)) return a.pkg.equals(current)?-1:1;
                if(a.game!=b.game)return a.game?-1:1;
                return collator.compare(a.label,b.label);
            });
        }catch(RuntimeException ignored){}
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            loaded=true;all.addAll(out);filter();
        });
    }
    private void filter(){
        if(!loaded)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        filtered.clear();
        for(Entry e:all)if(q.isEmpty() || e.label.toLowerCase(Locale.ROOT).contains(q) ||
                                 e.pkg.toLowerCase(Locale.ROOT).contains(q))filtered.add(e);
        status.setText(filtered.isEmpty()?"找不到匹配的应用":"共 "+filtered.size()+" 个应用  ·  仅选择需要映射的游戏");
        adapter.notifyDataSetChanged();
    }
    private final class ListAdapterImpl extends BaseAdapter {
        @Override public int getCount(){return filtered.size();}
        @Override public Object getItem(int pos){return filtered.get(pos);}
        @Override public long getItemId(int pos){return pos;}
        @Override public View getView(int pos,View recycled,ViewGroup parent){
            Activity a=PickerActivity.this;Entry e=filtered.get(pos);
            LinearLayout line=row(a);pad(line,12,12);
            line.setBackground(box(a,e.pkg.equals(current)?WASH:0,16));
            ImageView icon=new ImageView(a);
            Drawable d=icons.get(e.pkg);
            if(d==null){d=e.info.loadIcon(getPackageManager());if(d!=null)icons.put(e.pkg,d);}
            icon.setImageDrawable(d);block(line,icon,40,0);
            LinearLayout words=col(a);
            add(words,one(text(a,e.label,16,INK,true)),0);add(words,one(text(a,e.pkg,12,SUB,false)),4);
            flex(line,words,1,12);
            if(e.pkg.equals(current))line.addView(badge(a,"已选",WHITE,GREEN));
            else if(e.game)line.addView(badge(a,"游戏",WASH,GREEN));
            return line;
        }
    }
}
