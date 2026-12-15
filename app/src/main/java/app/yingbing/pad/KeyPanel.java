package app.yingbing.pad;

import android.content.Context;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.HashMap;
import static app.yingbing.pad.Ui.*;

/** Foreground, opt-in gamepad test. Only controller events are considered.
 * Mapping is suspended while this window is displayed. */
final class KeyPanel extends FrameLayout {
    private final PadService svc;
    private final TextView live,help,learn,save,channel;
    private final TextView[] faces=new TextView[4];
    private final CheckBox direct,hat;
    private String saved;
    private FaceBinding current;
    private boolean teaching;
    private final HashMap<Long,Long> pressed=new HashMap<>();
    private int seen;
    private long listenFrom=SystemClock.uptimeMillis(),lastUp=-1,lastToken;
    private final Runnable timeout=this::explainSilence;

    KeyPanel(Context c,PadService service,String original,boolean onlyWindow,boolean directions){
        super(c);svc=service;saved=original;current=FaceBinding.decode(original);
        setBackgroundColor(0xb0040b1b);setFocusableInTouchMode(true);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setClickable(true);
        LinearLayout panel=card(c);pad(panel,14,10);
        LinearLayout heading=row(c);
        flex(heading,text(c,"横屏按键识别",18,INK,true),1,0);
        channel=badge(c,"暂停映射",LITE,SUB);heading.addView(channel);
        heading.addView(space(c,7,1));
        heading.addView(compact(c,"取消",LITE,SUB,v->finish(false)));
        heading.addView(space(c,7,1));
        save=compact(c,"保存",GREEN,WHITE,v->finish(true));heading.addView(save);
        add(panel,heading,0);
        live=text(c,"先试 A，再试 LB，对比这里收到的键码",14,MINT,true);
        pad(live,12,7);live.setBackground(box(c,NIGHT,12));add(panel,live,6);
        LinearLayout inputs=row(c);
        for(int i=0;i<4;i++){
            TextView face=text(c,"",13,INK,true);
            face.setGravity(Gravity.CENTER);face.setMinHeight(dp(c,34));
            faces[i]=face;flex(inputs,face,1,i==0?0:6);
        }
        add(panel,inputs,6);
        LinearLayout actions=row(c);
        learn=compact(c,"开始识别",WASH,GREEN,v->learnOrStop());
        flex(actions,learn,1,0);
        flex(actions,compact(c,"恢复默认识别",LITE,INK,v->{
            cancelWait();saved="";current=new FaceBinding();teaching=false;resetKeys();
            live.setText("保存后恢复默认识别，已摆好的键位不变");render();
        }),1,7);
        add(panel,actions,6);
        LinearLayout options=row(c);
        direct=check(c,"横屏窗口直收",onlyWindow);
        hat=check(c,"十字键代替 ABXY",directions);
        flex(options,direct,1,0);flex(options,hat,1,6);add(panel,options,3);
        help=text(c,"",12,SUB,false);add(panel,help,1);
        direct.setOnCheckedChangeListener((button,on)->render());
        hat.setOnCheckedChangeListener((button,on)->render());
        ScrollView scroll=new ScrollView(c);scroll.addView(panel,new ScrollView.LayoutParams(W,H));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(
                Math.min(dp(c,540),service.mappedBounds().width()-dp(c,30)),H,Gravity.CENTER);
        lp.topMargin=lp.bottomMargin=dp(c,8);addView(scroll,lp);
        render();
    }
    private CheckBox check(Context c,String name,boolean initial){
        CheckBox b=new CheckBox(c);b.setText(name);b.setChecked(initial);
        b.setTextSize(13);b.setTextColor(INK);b.setMinHeight(dp(c,36));return b;
    }
    private void render(){
        Context c=getContext();int n=current.size();
        for(int i=0;i<4;i++){
            boolean next=teaching&&n==i;
            String label=Layout.NAMES[Layout.A+i];
            String value=i<n?current.description(i):(next?"按此键":teaching?"等待":"默认");
            faces[i].setText(label+"  "+value);
            faces[i].setTextColor(next?WHITE:i<n?GREEN:INK);
            faces[i].setBackground(box(c,next?GREEN:i<n?WASH:LITE,10));
        }
        save.setEnabled(!teaching);save.setAlpha(teaching?.48f:1f);
        learn.setText(teaching?"停止识别":n==4?"重新识别":"开始识别");
        if(teaching)help.setText("依次按下并松开 A、B、X、Y。这里不触发游戏操作。可随时停止，保留原设置。");
        else if(current.hasReleases())help.setText("↑ 表示只收到了松开。保存后，这些键只在缺少按下事件时补一次点按。");
        else if(hat.isChecked())help.setText("下对应 A，右对应 B，左对应 X，上对应 Y。左摇杆仍可移动。关闭后恢复十字键原用途。");
        else if(direct.isChecked())help.setText("仅靠小球窗口收键，不请求系统按键过滤。进入游戏后若自动暂停，请关闭此项。");
        else help.setText("有键码但识别错误时点「开始识别」。若只有肩键有数字，可勾选十字键代替。设置仅用于本游戏横屏。");
    }
    private void learnOrStop(){
        cancelWait();resetKeys();
        if(teaching){
            current=FaceBinding.decode(saved);teaching=false;
            live.setText("已停止识别，未改动原有绑定");
        }else{
            current=new FaceBinding();teaching=true;
            live.setText("第 1 / 4 步　请按手柄上的 A");
            postDelayed(timeout,5000);
        }
        render();
    }
    private void cancelWait(){removeCallbacks(timeout);}
    private void explainSilence(){
        if(teaching)live.setText("仍在等待 "+Layout.NAMES[Layout.A+current.size()]+"。若 LB 有数字，可试另一种连接模式");
        else if(seen==0)live.setText("尚未收到手柄按键，请按一下 LB 对照");
    }
    private void finish(boolean commit){
        if(commit&&teaching)return;
        cancelWait();svc.finishInput(commit,direct.isChecked(),hat.isChecked(),saved);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(channel==null)return;
        channel.setText(focused?"窗口直收":"等待焦点");
        cancelWait();
        if(focused&&(teaching||seen==0))postDelayed(timeout,5000);
        resetKeys();
    }
    private void resetKeys(){
        pressed.clear();listenFrom=SystemClock.uptimeMillis();lastUp=-1;
    }
    @Override protected void onDetachedFromWindow(){cancelWait();super.onDetachedFromWindow();}
    private boolean inspect(KeyEvent e){
        if(!Controllers.controllerEvent(e))return false;
        int which=Controllers.decode(e);
        long token=((long)e.getKeyCode()<<32)|(e.getScanCode()&0xffffffffL);
        boolean onlyUp=e.getAction()==KeyEvent.ACTION_UP;
        if(onlyUp){
            boolean duplicate=lastToken==token&&lastUp==e.getEventTime();
            lastToken=token;lastUp=e.getEventTime();
            if(pressed.remove(token)!=null||duplicate||e.isCanceled()||e.getDownTime()<=listenFrom)return true;
        }else{
            if(e.getAction()!=KeyEvent.ACTION_DOWN||e.isCanceled())return true;
            Long old=pressed.get(token);
            if(old!=null&&(e.getRepeatCount()>0||e.getDownTime()<=old))return true;
            pressed.put(token,e.getDownTime());
        }
        seen++;cancelWait();
        String raw=Controllers.codes(e);
        if(!teaching){
            int resolved=current.resolve(e);
            String name=resolved<0?"未绑定":Layout.NAMES[resolved];
            live.setText((onlyUp?"只收到松开 ":"收到 ")+name+"　·　"+raw+"　·　第 "+seen+" 次");
            return true;
        }
        String issue=onlyUp?current.addRelease(e):current.add(e);
        if(issue!=null){
            live.setText((which<0?"":Layout.NAMES[which]+"　")+raw+"　"+issue);
        }else if(current.complete()){
            saved=current.encode();teaching=false;
            live.setText("四个键已识别，请点「保存」应用到横屏");
        }else{
            live.setText((onlyUp?"只收到松开 ":"已收到 ")+raw+"　下一键　"+Layout.NAMES[Layout.A+current.size()]);
        }
        if(teaching)postDelayed(timeout,5000);
        render();return true;
    }
    @Override public boolean dispatchKeyEventPreIme(KeyEvent e){
        return inspect(e)||super.dispatchKeyEventPreIme(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(inspect(e))return true;
        if(e.getKeyCode()==KeyEvent.KEYCODE_BACK){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())post(()->finish(false));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        return Controllers.axes(e)||super.dispatchGenericMotionEvent(e);
    }
}
