package app.yingbing.pad;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import static app.yingbing.pad.Ui.*;
import static app.yingbing.pad.Layout.*;

/** Only counts touch events that actually arrived at the practice surface. */
public final class PracticeActivity extends Activity {
    private Field field;
    private TextView headline,detail,check;
    private boolean resumed,running;
    private int peak;
    private boolean movedLeft,movedRight,hitA,allUp;
    private PadService attached;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);fullScreen(this);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(NIGHT);
        field=new Field();root.addView(field,new FrameLayout.LayoutParams(W,W));
        LinearLayout top=row(this);top.setBackground(box(this,0xcf253854,18));pad(top,6,5);
        top.addView(compact(this,"‹  返回",0x18ffffff,WHITE,v->finish()));
        headline=text(this,"触控练习场",15,WHITE,true);headline.setGravity(Gravity.CENTER);pad(headline,13,0);
        top.addView(headline);
        check=compact(this,"运行自检",MINT,NIGHT,v->{
            if(attached==null){toast(this,"请先完成初始化并打开无障碍服务");return;}
            attached.demo(this);
        });top.addView(check);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(H,H,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        lp.topMargin=dp(this,7);root.addView(top,lp);
        detail=text(this,"拨动摇杆、按下按键，或点「运行自检」",13,0xffc5d7ec,false);
        detail.setGravity(Gravity.CENTER);detail.setMaxLines(3);pad(detail,6,4);
        FrameLayout.LayoutParams message=new FrameLayout.LayoutParams(H,H,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        message.topMargin=dp(this,65);root.addView(detail,message);
        setContentView(root);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus){fullScreen(this);attachIfReady();}else detach();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        return (attached!=null && attached.fromWindow(e)) || super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        return (attached!=null && attached.fromWindow(e)) || super.dispatchGenericMotionEvent(e);
    }
    @Override protected void onResume(){super.onResume();resumed=true;attachIfReady();}
    @Override protected void onPause(){resumed=false;detach();super.onPause();}
    private void attachIfReady(){
        if(!resumed||!hasWindowFocus()||attached!=null)return;
        attached=PadService.current();
        if(attached!=null)attached.practice(this);
        else {detail.setText("服务未连接，请返回首页重新初始化");check.setEnabled(false);}
    }
    private void detach(){if(attached!=null){attached.leavePractice(this);attached=null;}}
    void beginCheck(){
        running=true;peak=0;movedLeft=movedRight=hitA=allUp=false;
        check.setEnabled(false);check.setText("检测中");
        detail.setText("正在测试双摇杆和 A 键，请勿触碰屏幕");
    }
    void endCheck(boolean completed){
        if(!running)return;
        running=false;check.setText("重新自检");check.setEnabled(true);
        boolean pass=completed && movedLeft && movedRight && hitA && peak>=3 && allUp;
        headline.setText(pass?"自检通过":"自检未通过");
        if(pass)detail.setText("已收到两个摇杆拖动和 A 键，共 "+peak+" 个并发触点，均已抬起");
        else if(!completed)detail.setText("触控被中断，松开按键后请重试");
        else detail.setText("收到 "+peak+" 个并发触点。请检查无障碍服务后重试");
    }
    private final class Field extends View {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[] tx=new float[32],ty=new float[32];
        final boolean[] down=new boolean[32];
        final Layout land=new Layout(true),tall=new Layout(false);
        final boolean[] live=new boolean[COUNT];
        int fingers;
        Field(){super(PracticeActivity.this);setContentDescription("实测触点区域");}
        Layout scheme(){return getWidth()>=getHeight()?land:tall;}
        @Override public boolean onTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            java.util.Arrays.fill(down,false);java.util.Arrays.fill(live,false);
            fingers=0;
            if(action!=MotionEvent.ACTION_CANCEL && action!=MotionEvent.ACTION_UP){
                for(int i=0;i<event.getPointerCount();i++){
                    if(action==MotionEvent.ACTION_POINTER_UP && i==event.getActionIndex())continue;
                    int id=event.getPointerId(i);if(id<0||id>=down.length)continue;
                    down[id]=true;tx[id]=event.getX(i);ty[id]=event.getY(i);fingers++;
                }
            }
            Layout p=scheme();float unit=Math.min(getWidth(),getHeight());
            for(int j=0;j<down.length;j++)if(down[j]){
                for(int i=0;i<=RT;i++){
                    float distance=(float)Math.hypot(tx[j]-p.x[i]*getWidth(),ty[j]-p.y[i]*getHeight());
                    float hitRadius=i<2?unit*p.radius(i)+dp(getContext(),5):unit*.065f;
                    if(distance<=hitRadius){
                        live[i]=true;
                        if(running){
                            if(i==LS && distance>unit*.045f)movedLeft=true;
                            if(i==RS && distance>unit*.045f)movedRight=true;
                            if(i==A)hitA=true;
                        }
                    }
                }
            }
            if(running){
                peak=Math.max(peak,fingers);allUp=action==MotionEvent.ACTION_UP;
            }else{
                headline.setText(fingers>0?"触点  "+fingers:"触控练习场");
                if(fingers>0){
                    StringBuilder b=new StringBuilder();
                    for(int i=0;i<=RT;i++)if(live[i]){
                        if(b.length()>0)b.append("  +  ");b.append(NAMES[i]);
                    }
                    detail.setText(b.length()==0?"已收到触摸":b.toString());
                }
            }
            invalidate();return true;
        }
        private void circle(Canvas c,float x,float y,float radius,int color,boolean fill){
            pen.setColor(color);pen.setStyle(fill?Paint.Style.FILL:Paint.Style.STROKE);
            pen.setStrokeWidth(dp(getContext(),1.3f));c.drawCircle(x,y,radius,pen);
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();float u=Math.min(w,h);Layout p=scheme();
            pen.setStyle(Paint.Style.STROKE);pen.setColor(0x11bbd8f2);pen.setStrokeWidth(1);
            int step=dp(getContext(),31);
            for(int i=0;i<w;i+=step)c.drawLine(i,0,i,h,pen);
            for(int i=0;i<h;i+=step)c.drawLine(0,i,w,i,pen);
            pen.setTextAlign(Paint.Align.CENTER);pen.setTypeface(Typeface.DEFAULT_BOLD);
            for(int i=0;i<=RT;i++){
                float x=w*p.x[i],y=h*p.y[i];
                float r=i<2?u*p.radius(i):Math.min(dp(getContext(),24),u*.057f);
                int border=live[i]?MINT:0xff547291;
                circle(c,x,y,r,live[i]?0x502acba4:0xff1b3250,true);
                circle(c,x,y,r,border,false);
                if(i<2)circle(c,x,y,r*.53f,border,false);
                pen.setStyle(Paint.Style.FILL);pen.setTextSize(Math.min(sp(getContext(),14),u*.043f));
                pen.setColor(live[i]?MINT:0xffd0dff1);
                c.drawText(NAMES[i],x,y-(pen.ascent()+pen.descent())*.5f,pen);
            }
            for(int i=0;i<down.length;i++)if(down[i]){
                circle(c,tx[i],ty[i],dp(getContext(),15),0x805cf2c8,true);
                circle(c,tx[i],ty[i],dp(getContext(),9),MINT,true);
                circle(c,tx[i],ty[i],dp(getContext(),16),WHITE,false);
            }
        }
    }
}
