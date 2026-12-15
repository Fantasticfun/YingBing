package app.yingbing.pad;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static app.yingbing.pad.Ui.*;

public final class MainActivity extends Activity implements InputManager.InputDeviceListener {
    private Prefs prefs;
    private InputManager input;
    private boolean resumed,ready;
    private TextView padName,padConnection;
    private Runnable pendingLaunch;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable observe=new Runnable(){
        @Override public void run(){
            if(!resumed)return;
            if(ready!=(PadService.current()!=null))render();
            ui.postDelayed(this,650);
        }
    };

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);prefs=new Prefs(this);input=getSystemService(InputManager.class);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        PadService s=PadService.current();
        if(s!=null)s.stopSession();
        input.registerInputDeviceListener(this,ui);
        render();ui.postDelayed(observe,500);
    }
    @Override protected void onPause(){
        if(pendingLaunch!=null){
            ui.removeCallbacks(pendingLaunch);pendingLaunch=null;
            PadService s=PadService.current();if(s!=null)s.stopSession();
        }
        resumed=false;ui.removeCallbacks(observe);input.unregisterInputDeviceListener(this);super.onPause();
    }
    private void render(){
        ready=PadService.current()!=null;
        boolean done=prefs.initialized() && ready;
        LinearLayout page=page(this);
        LinearLayout nav=row(this);
        block(nav,new Glyph(this,Glyph.LOGO,MINT,NIGHT,13),40,0);
        flex(nav,text(this,"映柄",23,INK,true),1,10);
        nav.addView(compact(this,"使用说明",WHITE,GREEN,v->startActivity(new Intent(this,HelpActivity.class))));
        add(page,nav,0);
        add(page,hero(),16);
        if(done) {
            LinearLayout status=row(this);
            pad(status,12,8);ripple(status,WASH,15);
            block(status,new Glyph(this,Glyph.CHECK,GREEN,0,0),31,0);
            flex(status,text(this,"初始化完成",14,GREEN,true),1,5);
            status.addView(text(this,"服务设置  ›",13,GREEN,false));
            status.setOnClickListener(v->settings());
            add(page,status,13);
        } else {
            LinearLayout setup=card(this);
            LinearLayout line=row(this);
            flex(line,text(this,prefs.initialized()?"连接映射服务":"首次使用",18,INK,true),1,0);
            line.addView(badge(this,"安卓 14+",LITE,SUB));
            add(setup,line,0);
            add(setup,text(this,"创建默认键位，并打开系统无障碍设置。请手动开启「映柄 · 手柄映射」，再返回这里。",14,SUB,false),9);
            add(setup,button(this,prefs.initialized()?"开启无障碍服务":"一键初始化",GREEN,WHITE,v->initialize()),14);
            add(setup,text(this,"启动后按前台应用匹配手柄输入，模拟触控。无需联网、Root 或调试。",12,SUB,false),10);
            if (prefs.initialized()){
                TextView help=compact(this,"开关变灰？查看应用信息",LITE,GREEN,v->open(this,
                        new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
                add(setup,help,8);
                add(setup,text(this,"仅在信任安装包时，在应用信息的更多菜单中允许受限制的设置。不同系统的入口可能有差异。",12,SUB,false),6);
            }
            add(page,setup,13);
        }
        add(page,game(done),13);
        add(page,practice(done),13);
        TextView foot=text(this,"布局只保存在本机  ·  请遵守游戏的外设规则",12,SUB,false);
        foot.setGravity(Gravity.CENTER);add(page,foot,18);
        updatePad();
    }
    private LinearLayout hero(){
        LinearLayout hero=row(this);pad(hero,17,9);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff142441,0xff11213b,0xff144449});
        gradient.setCornerRadius(dp(this,23));hero.setBackground(gradient);
        LinearLayout words=col(this);pad(words,0,7);
        padConnection=one(text(this,"手柄状态",12,MINT,true));
        padName=one(text(this,"等待连接",19,WHITE,true));
        add(words,padConnection,0);add(words,padName,5);
        TextView test=compact(this,"检测手柄  ›",0x29ffffff,WHITE,v->tester());
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(H,H);tp.topMargin=dp(this,13);
        words.addView(test,tp);flex(hero,words,1.07f,0);
        PadArt art=new PadArt(this,null);art.setOnClickListener(v->tester());
        hero.addView(art,new LinearLayout.LayoutParams(0,dp(this,122),1f));
        return hero;
    }
    private LinearLayout game(boolean done){
        String pkg=prefs.selected();
        boolean chosen=Prefs.allowed(this,pkg);
        LinearLayout panel=card(this);
        LinearLayout title=row(this);
        flex(title,text(this,"我的游戏",18,INK,true),1,0);
        title.addView(compact(this,chosen?"切换游戏":"选择游戏",LITE,GREEN,v->pick()));
        add(panel,title,0);
        if(chosen) {
            LinearLayout app=row(this);
            PackageManager pm=getPackageManager();
            try{
                ApplicationInfo ai=pm.getApplicationInfo(pkg,0);
                ImageView icon=new ImageView(this);icon.setImageDrawable(ai.loadIcon(pm));
                block(app,icon,43,0);
                LinearLayout label=col(this);
                add(label,one(text(this,ai.loadLabel(pm).toString(),16,INK,true)),0);
                boolean has=prefs.configured(pkg,true)||prefs.configured(pkg,false);
                add(label,text(this,has?"已保存专属布局":"使用默认布局",12,SUB,false),4);
                flex(app,label,1,12);
            } catch(PackageManager.NameNotFoundException ignored){}
            app.setOnClickListener(v->pick());
            add(panel,app,10);
            LinearLayout actions=row(this);
            flex(actions,button(this,"预调布局",PALE,INK,v->preview()),.85f,0);
            flex(actions,button(this,done?"启动映射":"初始化并授权",GREEN,WHITE,v->{
                if(done)launchGame(pkg);else initialize();
            }),1.25f,9);
            add(panel,actions,15);
            add(panel,text(this,"偶尔漏键时，点游戏里的小球 → 恢复输入。小球显示「等」时，请先点一下游戏界面。",13,SUB,false),10);
            line(panel,13);
            boolean window=prefs.windowMode(pkg);
            LinearLayout mode=row(this);
            flex(mode,text(this,"手柄输入",14,INK,true),1,0);
            mode.addView(compact(this,prefs.direct(pkg)?"横屏直收  ›":window?"悬浮接收  ›":"系统接收  ›",LITE,GREEN,v->chooseMode(pkg)));
            add(panel,mode,10);
            LinearLayout land=row(this);
            flex(land,text(this,"横屏按键",14,INK,true),1,0);
            String extra=prefs.direct(pkg)?(prefs.directions(pkg)?"直收 + 十字键":"窗口直收"):
                    prefs.directions(pkg)?"十字键代替":"设置";
            land.addView(compact(this,extra+"  ›",prefs.direct(pkg)||prefs.directions(pkg)?WASH:LITE,GREEN,v->chooseLand(pkg)));
            add(panel,land,6);
            LinearLayout clicks=row(this);
            flex(clicks,text(this,"ABXY 触摸方式",14,INK,true),1,0);
            boolean single=prefs.faceTap(pkg);
            clicks.addView(compact(this,single?"单次点按  ›":"随布局  ›",single?WASH:LITE,GREEN,v->chooseTap(pkg)));
            add(panel,clicks,6);
        } else {
            TextView tip=text(this,"选好游戏后，横屏和竖屏布局会分别保存。",14,SUB,false);
            tip.setOnClickListener(v->pick());add(panel,tip,10);
        }
        return panel;
    }
    private LinearLayout practice(boolean done){
        LinearLayout box=row(this);ripple(box,WHITE,20);pad(box,16,15);
        block(box,new Glyph(this,Glyph.TARGET,GREEN,WASH,15),43,0);
        LinearLayout words=col(this);
        add(words,text(this,"触控练习场",16,INK,true),0);
        add(words,text(this,done?"不用进游戏，实测拖动和多点触控":"授权后可自检，无需连接手柄",13,SUB,false),4);
        flex(box,words,1,12);
        box.addView(text(this,"›",23,GREEN,true));
        box.setOnClickListener(v->{if(done)startActivity(new Intent(this,PracticeActivity.class));else initialize();});
        return box;
    }
    private void initialize(){
        prefs.initialize();
        if(PadService.current()!=null){render();toast(this,"初始化完成，已保留原有布局");}
        else{render();settings();}
    }
    private void settings(){open(this,new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
    private void tester(){startActivity(new Intent(this,TesterActivity.class));}
    private void pick(){startActivity(new Intent(this,PickerActivity.class));}
    private void preview(){
        new android.app.AlertDialog.Builder(this).setTitle("选择预调方向")
            .setItems(new String[]{"横屏布局","竖屏布局"},(d,which)->startActivity(
                new Intent(this,PreviewActivity.class).putExtra("wide",which==0)))
            .setNegativeButton("取消",null).show();
    }
    private void chooseMode(String pkg){
        new android.app.AlertDialog.Builder(this).setTitle("手柄输入")
            .setMessage("悬浮接收同时用小球和系统接收按键，摇杆由小球接收。偶尔漏键时建议选它。\n\n系统接收保留游戏焦点，由系统转交按键和摇杆。\n\n选择后横竖屏都使用该模式，关闭横屏窗口直收。已识别的四键、十字键设置和布局不变。")
            .setPositiveButton("悬浮接收",(d,i)->{prefs.chooseReceiver(pkg,true);render();})
            .setNegativeButton("系统接收",(d,i)->{prefs.chooseReceiver(pkg,false);render();})
            .setNeutralButton("取消",null).show();
    }
    private void chooseLand(String pkg){
        boolean[] opt={prefs.direct(pkg),prefs.directions(pkg)};
        String[] labels={"横屏窗口直收\n只用小球收键，游戏暂停时请关闭","十字键代替 ABXY\n下 A、右 B、左 X、上 Y，保留左摇杆"};
        new android.app.AlertDialog.Builder(this).setTitle("仅用于当前游戏横屏")
            .setMultiChoiceItems(labels,opt,(d,i,on)->opt[i]=on)
            .setPositiveButton("保存",(d,i)->{prefs.saveInput(pkg,opt[0],opt[1],prefs.bindings(pkg));render();})
            .setNegativeButton("取消",null).show();
    }
    private void chooseTap(String pkg){
        new android.app.AlertDialog.Builder(this).setTitle("ABXY 触摸方式")
            .setMessage("随布局保留每个键的跟手或点按设置，适合长按和蓄力。\n\n单次点按将每次按下转换成一次 72 毫秒的完整点击，按住不连发。适合按键已识别但游戏没有响应时试用。\n\n只影响当前游戏已启用的 A、B、X、Y，切回即可恢复。")
            .setPositiveButton("单次点按",(d,i)->{prefs.faceTap(pkg,true);render();})
            .setNegativeButton("随布局",(d,i)->{prefs.faceTap(pkg,false);render();})
            .setNeutralButton("取消",null).show();
    }
    private void launchGame(String pkg){
        if(pendingLaunch!=null)return;
        PadService s=PadService.current();
        if(s==null){initialize();return;}
        if(!Prefs.allowed(this,pkg)){toast(this,"找不到游戏，请重新选择");render();return;}
        Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null){toast(this,"找不到游戏入口");return;}
        try{
            s.prepareLaunch(pkg);
            // A running game may announce focus only once. Give Android a
            // chance to propagate the newly requested event mask before launch.
            pendingLaunch=()->{
                pendingLaunch=null;
                if(!resumed || s!=PadService.current() || !s.awaiting(pkg) || !pkg.equals(prefs.selected())){
                    if(s.awaiting(pkg))s.stopSession();
                    return;
                }
                try{s.launchIssued(pkg);startActivity(launch);}
                catch(RuntimeException ex){s.stopSession();toast(this,"无法打开这款游戏，请重新选择");}
            };
            ui.postDelayed(pendingLaunch,120);
        }catch(RuntimeException ex){
            s.stopSession();toast(this,"无法打开这款游戏，请重新选择");
        }
    }
    private void updatePad(){
        if(padName==null)return;
        ArrayList<InputDevice> devices=Controllers.connected(this);
        boolean empty=devices.isEmpty();
        padName.setText(empty?"未连接手柄":devices.get(0).getName());
        padConnection.setText(empty?"蓝牙  /  USB":"●  已连接  ·  "+devices.size()+" 个手柄");
    }
    @Override public void onInputDeviceAdded(int id){updatePad();}
    @Override public void onInputDeviceChanged(int id){updatePad();}
    @Override public void onInputDeviceRemoved(int id){updatePad();}
}
