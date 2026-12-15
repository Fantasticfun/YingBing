package app.yingbing.pad;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import static app.yingbing.pad.Ui.*;

/** Uses the accessibility service's own window token. No SYSTEM_ALERT_WINDOW. */
final class Overlay {
    private final PadService svc;
    private final WindowManager windows;
    private final Context themed;
    private View current;
    private View pending;
    private Marks marks;
    private float edge=0f,vertical=.47f;

    Overlay(PadService s){
        svc=s;windows=s.getSystemService(WindowManager.class);
        themed=new ContextThemeWrapper(s,R.style.AppTheme);
    }
    Rect bounds(){
        Rect currentBounds=windows.getCurrentWindowMetrics().getBounds();
        Rect maximum=windows.getMaximumWindowMetrics().getBounds();
        Rect area=currentBounds.isEmpty()?maximum:currentBounds;
        // Work in logical screen pixels when rotation signals disagree.
        if(!maximum.isEmpty() && !currentBounds.isEmpty()
                && (maximum.width()>maximum.height())!=(currentBounds.width()>currentBounds.height())){
            android.graphics.Point logical=new android.graphics.Point();
            windows.getDefaultDisplay().getRealSize(logical);
            if(logical.x>0&&logical.y>0)return new Rect(0,0,logical.x,logical.y);
        }
        return new Rect(0,0,area.width(),area.height());
    }
    private WindowManager.LayoutParams params(int w,int h){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        p.setFitInsetsTypes(0);
        p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setTitle("映柄 · 游戏布局");
        return p;
    }
    void hide(){
        pending=null;
        if(marks!=null){
            View old=marks;marks=null;
            try{windows.removeViewImmediate(old);}catch(IllegalArgumentException ignored){}
        }
        if(current==null)return;
        View old=current;current=null;
        try{windows.removeViewImmediate(old);}catch(IllegalArgumentException ignored){}
    }
    private void show(View v,WindowManager.LayoutParams p){
        hide();
        try{
            windows.addView(v,p);current=v;
        } catch(RuntimeException ex){
            if(v instanceof Handle){svc.handleDetached();return;}
            svc.stopSession();toast(svc,"系统未能显示映射工具，已停止本次映射。");
        }
    }
    boolean handleVisible(Rect bounds){
        if(!(current instanceof Handle) || !current.isAttachedToWindow() ||
                current.getWindowVisibility()!=View.VISIBLE || !current.isShown() ||
                current.getAlpha()<.3f || !(current.getLayoutParams() instanceof WindowManager.LayoutParams) ||
                ((WindowManager.LayoutParams)current.getLayoutParams()).alpha<.3f)return false;
        int[] xy=new int[2];current.getLocationOnScreen(xy);
        return current.getWidth()>0 && current.getHeight()>0 &&
                Rect.intersects(bounds,new Rect(xy[0],xy[1],xy[0]+current.getWidth(),xy[1]+current.getHeight()));
    }
    boolean hasControllerFocus(){return current instanceof Handle && current.hasWindowFocus();}
    boolean waitingVisible(){return pending!=null&&pending==current&&pending.isAttachedToWindow()&&pending.isShown();}
    void clearWaiting(){if(pending!=null&&pending==current)hide();}
    void waiting(boolean expanded){
        Context c=themed;
        Rect b=bounds();
        int size=dp(c,44);
        WindowManager.LayoutParams p=params(expanded?Math.min(dp(c,320),b.width()-dp(c,28)):size,expanded?H:size);
        p.setTitle("映柄 · 等待游戏");
        p.gravity=Gravity.CENTER_VERTICAL|Gravity.LEFT;p.x=dp(c,9);
        if(!expanded){
            TextView icon=compact(c,"等",NIGHT,0xffffd279,v->svc.waitingMenu(true));
            icon.setTextSize(18);pad(icon,0,0);icon.setContentDescription("等待游戏，点开查看");
            p.y=-Math.min(dp(c,65),b.height()/5);
            show(icon,p);
        }else{
            LinearLayout box=card(c);
            LinearLayout head=row(c);
            flex(head,text(c,"等待游戏",17,INK,true),1,0);
            head.addView(compact(c,"收起",LITE,GREEN,v->svc.waitingMenu(false)));add(box,head,0);
            add(box,text(c,"还没收到所选游戏的前台信号。请收起面板，轻点游戏内的按钮。确认前不接收手柄或发送触摸。",13,SUB,false),8);
            add(box,compact(c,"用悬浮接收重试",GREEN,WHITE,v->svc.retryLaunch(true)),9);
            LinearLayout actions=row(c);
            flex(actions,compact(c,"重新进入",WASH,GREEN,v->svc.retryLaunch(false)),1,0);
            flex(actions,compact(c,"结束映射",LITE,RED,v->svc.stopSession()),1,7);
            add(box,actions,6);
            ScrollView scroll=new ScrollView(c);scroll.addView(box,new ScrollView.LayoutParams(W,H));show(scroll,p);
        }
        pending=current;
    }
    void feedback(int button,int result){
        if(current instanceof Handle)((Handle)current).flash(button,result);
        if(marks!=null)marks.flash(button,result);
    }
    private int color(int state){
        return state==PadService.DONE?MINT:state==PadService.PENDING?0xffffd279:0xffff9191;
    }
    private final class Handle extends Ui.Glyph {
        private final boolean capture;
        private int key=-1,state;
        private final Runnable clear=()->{key=-1;invalidate();};
        Handle(Context c,boolean capture,boolean paused){
            super(c,Ui.Glyph.LOGO,paused?0xffffc574:MINT,NIGHT,21);
            this.capture=capture;
        }
        void flash(int id,int result){
            state=result;key=id;
            removeCallbacks(clear);postDelayed(clear,result==PadService.FAILED?1150:650);
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas){
            if(key==-1){super.onDraw(canvas);return;}
            float cx=getWidth()*.5f,cy=getHeight()*.5f;
            String label=key<0?"?":Layout.NAMES[key];
            p.setStyle(Paint.Style.FILL);p.setColor(color(state));
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(getWidth()*(label.length()>1?.34f:.5f));
            canvas.drawText(label,cx,cy-(p.ascent()+p.descent())*.5f,p);
        }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
            return (capture && svc.fromWindow(e)) || super.dispatchGenericMotionEvent(e);
        }
        @Override public boolean dispatchKeyEventPreIme(KeyEvent e){
            return (capture && svc.fromWindow(e)) || super.dispatchKeyEventPreIme(e);
        }
        @Override public boolean dispatchKeyEvent(KeyEvent e){
            if(capture && svc.fromWindow(e))return true;
            if(capture && e.getKeyCode()==KeyEvent.KEYCODE_BACK){
                if(e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled())svc.showMenu();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
        @Override public void onWindowFocusChanged(boolean hasFocus){
            super.onWindowFocusChanged(hasFocus);
            if(capture && current==this)svc.controllerFocus(hasFocus);
        }
        @Override protected void onWindowVisibilityChanged(int visibility){
            super.onWindowVisibilityChanged(visibility);
            if(visibility!=VISIBLE && current==this)svc.handleDetached();
        }
        @Override protected void onDetachedFromWindow(){
            removeCallbacks(clear);
            super.onDetachedFromWindow();
            if(current==this)svc.handleDetached();
        }
    }
    /** Optional pass-through layer. Coordinates match the router, including
     * letterboxing or display insets applied to this diagnostic window. */
    private final class Marks extends View {
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] origin=new int[2];
        private int key=-1,state;
        private final Runnable clear=()->{key=-1;invalidate();};
        Marks(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void flash(int id,int result){
            key=id;state=result;removeCallbacks(clear);postDelayed(clear,640);invalidate();
        }
        @Override protected void onDetachedFromWindow(){removeCallbacks(clear);super.onDetachedFromWindow();}
        @Override protected void onDraw(Canvas canvas){
            Layout layout=svc.activeLayout();
            if(layout==null)return;
            getLocationOnScreen(origin);Rect b=svc.mappedBounds();
            float r=dp(themed,14);
            ink.setTextAlign(Paint.Align.CENTER);ink.setTypeface(Typeface.DEFAULT_BOLD);
            ink.setTextSize(dp(themed,11));
            for(int i=Layout.A;i<=Layout.Y;i++)if(layout.visible(i)){
                float x=Math.round(b.width()*layout.x[i])-origin[0],y=Math.round(b.height()*layout.y[i])-origin[1];
                int tint=key==i?color(state):0xcce8f5fc;
                ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(dp(themed,key==i?3f:1.3f));
                ink.setColor(tint);canvas.drawCircle(x,y,r,ink);
                ink.setStyle(Paint.Style.FILL);canvas.drawCircle(x,y,dp(themed,2),ink);
                float labelY=y>r*2.6f?y-r*1.7f:y+r*1.7f;
                ink.setColor(0xe7101e36);canvas.drawCircle(x,labelY,r*.67f,ink);
                ink.setColor(tint);canvas.drawText(Layout.NAMES[i],x,labelY-(ink.ascent()+ink.descent())*.5f,ink);
            }
        }
    }
    private void move(View v,WindowManager.LayoutParams p){
        if(v==current && v.isAttachedToWindow()){
            try{windows.updateViewLayout(v,p);}catch(IllegalArgumentException ignored){}
        }
    }
    void bubble(boolean paused){
        Context c=themed;
        int size=dp(c,42),margin=dp(c,5);
        Rect b=bounds();
        WindowManager.LayoutParams p=params(size,size);
        int maxX=Math.max(margin,b.width()-size-margin);
        int maxY=Math.max(margin,b.height()-size-margin);
        Dock start=Dock.find(svc.activeLayout(),b.width(),b.height(),size,margin,edge!=0,vertical);
        p.x=start.x;p.y=start.y;
        boolean capture=svc.usingWindow() && !paused;
        if(capture) {
            p.flags&=~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            p.flags|=WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
            p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
        }
        // Only the visible handle requests focus in window mode. The rest of
        // the screen remains touchable. No invisible keyboard or extra service.
        Handle icon=new Handle(c,capture,paused);
        icon.setContentDescription(paused?"映柄，已暂停":"映柄，"+svc.modeName());
        icon.setFocusable(capture);
        icon.setFocusableInTouchMode(capture);
        icon.setBackground(outlined(c,0xef10213b,paused?0xffffc574:MINT,23));
        icon.setAlpha(.9f);
        icon.setOnClickListener(v->svc.showMenu());
        icon.setOnTouchListener(new View.OnTouchListener(){
            float startX,startY;
            int left,top;
            boolean moved;
            final int slop=ViewConfiguration.get(c).getScaledTouchSlop();
            @Override public boolean onTouch(View view,MotionEvent e){
                float dx=e.getRawX()-startX,dy=e.getRawY()-startY;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        left=p.x;top=p.y;startX=e.getRawX();startY=e.getRawY();moved=false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(dx)+Math.abs(dy)>slop)moved=true;
                        if(moved){
                            p.x=Math.max(margin,Math.min(maxX,left+Math.round(dx)));
                            p.y=Math.max(margin,Math.min(maxY,top+Math.round(dy)));
                            move(view,p);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(!moved){view.performClick();return true;}
                        edge=p.x>maxX/2f?1:0;
                        vertical=(p.y-margin)/(float)Math.max(1,maxY-margin);
                        Dock place=Dock.find(svc.activeLayout(),b.width(),b.height(),size,margin,edge!=0,vertical);
                        p.x=place.x;p.y=place.y;
                        move(view,p);
                        return true;
                }
                return true;
            }
        });
        show(icon,p);
        if(current!=icon)return;
        if(capture)icon.requestFocus();
        if(!paused && svc.marked()){
            WindowManager.LayoutParams lp=params(W,W);
            lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.setTitle("映柄 · 按键落点");
            try{
                Marks view=new Marks(c);windows.addView(view,lp);marks=view;
            }catch(RuntimeException failed){toast(svc,"系统未能显示落点，手柄小球仍可使用");}
        }
    }
    void menu(boolean paused){
        Context c=themed;
        FrameLayout shade=new FrameLayout(c);shade.setBackgroundColor(0x80071323);
        shade.setOnClickListener(v->svc.closeMenu(false));
        LinearLayout panel=card(c);panel.setClickable(true);pad(panel,15,9);
        LinearLayout h=row(c);flex(h,text(c,"映柄",20,INK,true),1,0);
        h.addView(badge(c,paused?"已暂停":svc.modeName(),WASH,GREEN));add(panel,h,0);
        add(panel,text(c,svc.status(),12,SUB,false),3);
        add(panel,text(c,"本局四键次数    "+svc.faceSummary(),12,GREEN,true),3);
        if(svc.activeLayout()!=null && svc.activeLayout().wide){
            LinearLayout top=row(c);
            flex(top,compact(c,"编辑布局",GREEN,WHITE,v->svc.edit()),1,0);
            flex(top,compact(c,"横屏按键识别",WASH,GREEN,v->svc.inputPanel()),1.15f,7);
            add(panel,top,6);
        }else add(panel,compact(c,"编辑布局",GREEN,WHITE,v->svc.edit()),10);
        LinearLayout tools=row(c);
        flex(tools,compact(c,svc.faceTap()?"ABXY  ·  单次点按":"ABXY  ·  随布局",svc.faceTap()?WASH:LITE,GREEN,v->svc.toggleFaceTap()),1.25f,0);
        flex(tools,compact(c,svc.marked()?"隐藏落点":"显示落点",svc.marked()?WASH:LITE,GREEN,v->svc.toggleMarks()),1,7);
        add(panel,tools,5);
        LinearLayout actions=row(c);
        flex(actions,compact(c,paused?"继续映射":"暂停映射",PALE,INK,v->svc.closeMenu(true)),1,0);
        flex(actions,compact(c,"结束映射",0xfffce8e9,RED,v->svc.stopSession()),1,9);
        add(panel,actions,5);
        add(panel,compact(c,svc.usingWindow()?"改用系统接收  ·  游戏失焦时用":"改用悬浮接收  ·  摇杆断触时用",LITE,GREEN,v->svc.changeMode()),5);
        LinearLayout recovery=row(c);
        flex(recovery,compact(c,"恢复输入",WASH,GREEN,v->svc.reconnectInput()),1,0);
        flex(recovery,compact(c,"收起",WHITE,SUB,v->svc.closeMenu(false)),1,7);
        add(panel,recovery,4);
        ScrollView scroll=new ScrollView(c);scroll.addView(panel,new ScrollView.LayoutParams(W,H));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.min(dp(c,336),bounds().width()-dp(c,26)),H,Gravity.CENTER);
        lp.topMargin=lp.bottomMargin=dp(c,5);shade.addView(scroll,lp);
        show(shade,params(W,W));
    }
    void inputPanel(String map,boolean direct,boolean directions){
        KeyPanel view=new KeyPanel(themed,svc,map,direct,directions);
        WindowManager.LayoutParams p=params(W,W);
        p.flags&=~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        p.flags|=WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
        p.setTitle("映柄 · 横屏手柄按键识别");
        show(view,p);if(current==view)view.requestFocus();
    }
    void editor(Layout layout){
        show(new Editor(themed,layout,svc.mappedBounds(),svc::endEditor),params(W,W));
    }
}
