package app.yingbing.pad;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;
import static app.yingbing.pad.Ui.*;

public final class TesterActivity extends Activity implements InputManager.InputDeviceListener {
    private final PadState state=new PadState();
    private TextView name,buttons,sticks,triggers,raw;
    private PadArt art;
    private InputManager manager;
    private boolean alternate;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);manager=getSystemService(InputManager.class);
        LinearLayout page=page(this),nav=title(this,page,"检测手柄");
        boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        nav.addView(compact(this,wide?"转为竖屏":"转为横屏",WHITE,GREEN,v->
                setRequestedOrientation(wide?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)));
        LinearLayout shade=col(this);pad(shade,15,wide?10:17);shade.setBackground(box(this,NIGHT,23));
        name=one(text(this,"",14,MINT,true));name.setGravity(Gravity.CENTER);add(shade,name,1);
        raw=one(text(this,"按键后显示键码和扫描码",13,LITE,false));raw.setGravity(Gravity.CENTER);add(shade,raw,5);
        art=new PadArt(this,state);
        shade.addView(art,new LinearLayout.LayoutParams(W,dp(this,wide?104:202)));
        buttons=text(this,"",16,WHITE,true);buttons.setGravity(Gravity.CENTER);add(shade,buttons,4);
        add(page,shade,wide?8:17);
        LinearLayout panel=card(this);
        add(panel,text(this,"摇杆与扳机",17,INK,true),0);
        sticks=text(this,"",15,SUB,false);triggers=text(this,"",15,SUB,false);
        add(panel,sticks,12);add(panel,triggers,9);
        line(panel,14);
        CheckBox alt=new CheckBox(this);alt.setText("测试备用右摇杆轴  RX / RY");alt.setTextColor(INK);alt.setTextSize(14);
        alt.setOnCheckedChangeListener((v,on)->{alternate=on;state.clear();update();});add(panel,alt,6);
        add(panel,text(this,"默认自动识别 Z / RZ 或 RX / RY。若只有备用轴有反应，请在游戏布局的「参数」中选择备用轴。",13,SUB,false),6);
        add(page,panel,13);
        add(page,button(this,"打开蓝牙设置",GREEN,WHITE,v->open(this,new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))),16);
        add(page,text(this,"无需无障碍权限。请使用安卓手柄模式连接蓝牙或 USB 手柄。若只能输入字母，请先切换手柄模式。",13,SUB,false),11);
    }
    @Override protected void onResume(){super.onResume();manager.registerInputDeviceListener(this,null);refresh();}
    @Override protected void onPause(){manager.unregisterInputDeviceListener(this);state.clear();super.onPause();}
    private void refresh(){
        ArrayList<InputDevice> pads=Controllers.connected(this);
        name.setText(pads.isEmpty()?"等待连接手柄":pads.get(0).getName());update();
    }
    private void update(){
        StringBuilder b=new StringBuilder();
        for(int i=Layout.A;i<Layout.COUNT;i++)if(state.held(i)){
            if(b.length()>0)b.append("  +  ");b.append(Layout.NAMES[i]);
        }
        buttons.setText(b.length()==0?"按键或拨动摇杆试试":b.toString());
        sticks.setText(String.format(Locale.ROOT,"左摇杆    X  %+.2f      Y  %+.2f\n右摇杆    X  %+.2f      Y  %+.2f",
                state.lx,state.ly,state.rx,state.ry));
        triggers.setText("左扳机   "+Math.round(state.lt*100)+"%       右扳机   "+Math.round(state.rt*100)+"%");
        art.invalidate();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(art!=null && e.getAction()!=KeyEvent.ACTION_MULTIPLE && Controllers.controllerEvent(e)){
            int i=Controllers.decode(e);
            boolean down=e.getAction()==KeyEvent.ACTION_DOWN&&!e.isCanceled();
            if(down)raw.setText((i>=0?Layout.NAMES[i]:"未识别")+"  ·  "+Controllers.codes(e));
            if(i>=0){state.key(i,down);update();return true;}
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(art!=null && Controllers.axes(e)){
            Controllers.read(e,state,alternate);update();return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    @Override public void onInputDeviceAdded(int id){refresh();}
    @Override public void onInputDeviceChanged(int id){refresh();}
    @Override public void onInputDeviceRemoved(int id){state.clear();refresh();}
}
