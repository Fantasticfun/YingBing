package app.yingbing.pad;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import static app.yingbing.pad.Ui.*;
import static app.yingbing.pad.Layout.*;

/** Shared between the full-screen preview and the on-game accessibility overlay. */
final class Editor extends FrameLayout {
    interface Finish {void close(Layout saved);}
    interface NumberChange {void change(int value);}
    interface Toggle {void set(boolean on);}
    private final Context c;
    private final boolean overGame;
    private final Rect display;
    private final int[] origin=new int[2];
    private final Finish finish;
    private final Board board;
    private Layout layout;
    private final LinearLayout bar;
    private final TextView hint;
    private FrameLayout panel;
    private boolean bottom;
    private int selected=-1;
    private int insetTop,insetBottom,insetLeft,insetRight;
    private final Runnable fade=()->hideHint();

    Editor(Context c,Layout data,boolean game,Finish finish){
        this(c,data,game?c.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds():null,finish);
    }
    Editor(Context c,Layout data,Rect bounds,Finish finish){
        super(c);this.c=c;layout=data;overGame=bounds!=null;this.finish=finish;
        display=overGame?new Rect(bounds):null;
        setBackgroundColor(overGame?0x41061325:NIGHT);
        board=new Board(c); addView(board,new FrameLayout.LayoutParams(W,W));
        bar=row(c);bar.setBackground(outlined(c,0xf313233b,0x56536b8a,20));pad(bar,5,5);
        bar.addView(tool("取消",v->finish.close(null)));
        bar.addView(tool("按键",v->buttons()));
        bar.addView(tool("参数",v->parameters()));
        TextView flip=tool("⇅",v->{bottom=!bottom;arrange();});
        flip.setContentDescription("移动工具栏到另一侧");bar.addView(flip);
        TextView save=compact(c,"保存",MINT,NIGHT,v->{
            if(layout.count()==0){showHint("请先在「按键」中启用至少一个键位");return;}
            finish.close(layout);
        });
        pad(save,13,8);bar.addView(save);addView(bar);
        hint=text(c,"",12,WHITE,true);hint.setBackground(box(c,0xea13253e,12));pad(hint,12,7);
        hint.setGravity(Gravity.CENTER);addView(hint);
        setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            insetTop=i.top;insetBottom=i.bottom;insetLeft=i.left;insetRight=i.right;
            arrange();return insets;
        });
        arrange();
        showHint((data.wide?"横屏":"竖屏")+"  ·  拖动定位，轻点修改，⇅ 移动工具栏");
    }

    private TextView tool(String s,OnClickListener listener){
        TextView t=compact(c,s,0,WHITE,listener);pad(t,10,7);t.setMinWidth(dp(c,42));return t;
    }
    private void arrange(){
        int g=bottom?Gravity.BOTTOM:Gravity.TOP,other=bottom?Gravity.TOP:Gravity.BOTTOM;
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(H,H,Gravity.CENTER_HORIZONTAL|g);
        p.setMargins(insetLeft+dp(c,4),insetTop+dp(c,7),insetRight+dp(c,4),insetBottom+dp(c,7));
        bar.setLayoutParams(p);
        p=new FrameLayout.LayoutParams(H,H,Gravity.CENTER_HORIZONTAL|other);
        p.setMargins(insetLeft+dp(c,5),insetTop+dp(c,9),insetRight+dp(c,5),insetBottom+dp(c,9));
        hint.setLayoutParams(p);
    }
    private void showHint(String s){
        hint.setVisibility(VISIBLE);hint.setText(s);
        removeCallbacks(fade);postDelayed(fade,3300);
    }
    private void hideHint(){hint.setVisibility(GONE);}
    private void closePanel(){
        if(panel!=null){removeView(panel);panel=null;board.invalidate();}
    }
    void back(){if(panel!=null)closePanel();else finish.close(null);}

    private LinearLayout sheet(String title){
        closePanel();hideHint();
        panel=new FrameLayout(c);panel.setBackgroundColor(0x6f061527);panel.setOnClickListener(v->closePanel());
        LinearLayout outer=card(c);pad(outer,15,13);outer.setClickable(true);
        LinearLayout top=row(c);flex(top,text(c,title,18,INK,true),1,0);
        top.addView(compact(c,"完成",WASH,GREEN,v->closePanel()));add(outer,top,0);
        ScrollView scroll=new ScrollView(c);LinearLayout inner=col(c);scroll.addView(inner);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(W,H);lp.topMargin=dp(c,8);
        outer.addView(scroll,lp);
        int max=Math.max(dp(c,226),getWidth()-insetLeft-insetRight-dp(c,24));
        FrameLayout.LayoutParams param=new FrameLayout.LayoutParams(Math.min(dp(c,376),max),H,Gravity.CENTER);
        param.setMargins(insetLeft+dp(c,7),insetTop+dp(c,8),insetRight+dp(c,7),insetBottom+dp(c,8));
        panel.addView(outer,param);addView(panel,new FrameLayout.LayoutParams(W,W));
        return inner;
    }
    private void buttons(){
        LinearLayout l=sheet("管理按键");
        add(l,text(c,"高亮表示已启用。轻点切换，返回布局后可拖动位置。",13,SUB,false),1);
        int[][] lines={{LS,RS,L3,R3},{A,B,Layout.X,Layout.Y},{LB,RB,LT,RT},{START,SELECT},{UP,LEFT,DOWN,RIGHT}};
        for(int[] ids:lines){
            if(ids[0]==UP){
                toggle(l,"十字键控制左摇杆",layout.dpadStick,value->{
                    layout.dpadStick=value;
                    if(!value){
                        boolean any=false;
                        for(int i=UP;i<COUNT;i++)any|=layout.active[i];
                        if(!any)for(int i=UP;i<COUNT;i++)layout.active[i]=true;
                    }
                    buttons();
                });
                if(layout.dpadStick)continue;
            }
            LinearLayout r=row(c);
            for(int i:ids){
                boolean enabled=layout.active[i];
                TextView b=compact(c,NAMES[i],enabled?GREEN:PALE,enabled?WHITE:SUB,v->{
                    layout.active[i]=!layout.active[i];selected=i;
                    ripple(v,layout.active[i]?GREEN:PALE,13);
                    ((TextView)v).setTextColor(layout.active[i]?WHITE:SUB);
                    v.setContentDescription(NAMES[i]+(layout.active[i]?" 已开启":" 已关闭"));
                    board.invalidate();
                });
                b.setContentDescription(NAMES[i]+(enabled?" 已开启":" 已关闭"));
                pad(b,4,8);flex(r,b,1,i==ids[0]?0:7);
            }
            add(l,r,8);
        }
    }
    private void toggle(LinearLayout l,String title,boolean current,Toggle changed){
        Switch option=new Switch(c);
        option.setText(title);option.setTextSize(14);option.setTextColor(INK);option.setChecked(current);
        option.setShowText(false);option.setMinHeight(dp(c,43));option.setSwitchPadding(dp(c,8));
        option.setOnCheckedChangeListener((v,value)->{changed.set(value);board.invalidate();});add(l,option,6);
    }
    private void slider(LinearLayout l,String label,int min,int max,int current,String unit,NumberChange changed){
        TextView name=text(c,label+"   "+current+unit,14,INK,true);add(l,name,10);
        SeekBar s=new SeekBar(c);s.setMax(max-min);s.setProgress(current-min);s.setMinimumHeight(dp(c,37));
        s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                name.setText(label+"   "+(min+value)+unit);changed.change(min+value);board.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        });add(l,s,0);
    }
    private void parameters(){
        LinearLayout l=sheet("摇杆参数");
        slider(l,"左摇杆半径",4,30,Math.round(layout.leftRadius*100),"%",v->layout.leftRadius=v/100f);
        slider(l,"右摇杆半径",4,30,Math.round(layout.rightRadius*100),"%",v->layout.rightRadius=v/100f);
        slider(l,"摇杆死区",2,45,Math.round(layout.dead*100),"%",v->layout.dead=v/100f);
        toggle(l,"右摇杆连续滑动视角",layout.rightMode==CAMERA,v->layout.rightMode=v?CAMERA:STICK);
        add(l,text(c,"默认在圆圈内拖动。开启后，持续推杆会分段滑动，适合旋转视角。",12,SUB,false),0);
        slider(l,"连续滑动速度",20,260,Math.round(layout.speed*100),"%",v->layout.speed=v/100f);
        toggle(l,"右摇杆反转上下",layout.flipY,v->layout.flipY=v);
        toggle(l,"备用右摇杆轴  RX / RY",layout.swapAxes,v->layout.swapAxes=v);
        line(l,8);
        add(l,compact(c,"恢复本方向默认布局",LITE,RED,v->{
            layout=new Layout(layout.wide);selected=-1;closePanel();showHint("已恢复预设，点「取消」可放弃修改");
        }),12);
    }
    // Accessibility touch coordinates are screen-relative, even if a vendor
    // applies insets to the editor. Preview deliberately uses its local bounds.
    private int planeWidth(){return display!=null?display.width():getWidth();}
    private int planeHeight(){return display!=null?display.height():getHeight();}
    private float localX(int i){return layout.x[i]*planeWidth()-origin[0];}
    private float localY(int i){return layout.y[i]*planeHeight()-origin[1];}
    private String coordinates(int i){
        return NAMES[i]+"    X  "+Math.round(layout.x[i]*planeWidth())+"    Y  "+Math.round(layout.y[i]*planeHeight());
    }
    private void options(int i){
        LinearLayout l=sheet(layout.title(i));
        TextView coords=text(c,coordinates(i),14,SUB,true);add(l,coords,3);
        LinearLayout r=row(c);int[][] delta={{-1,0},{0,-1},{0,1},{1,0}};
        String[] arrows={"←","↑","↓","→"};
        for(int j=0;j<4;j++){
            int[] d=delta[j];
            TextView nudge=compact(c,arrows[j],LITE,INK,v->{
                layout.place(i,layout.x[i]+d[0]/(float)planeWidth(),layout.y[i]+d[1]/(float)planeHeight());
                coords.setText(coordinates(i));board.invalidate();
            });
            nudge.setTextSize(18);flex(r,nudge,1,j==0?0:7);
        }
        add(l,r,12);add(l,text(c,"每次微调 1 像素",12,SUB,false),6);
        if(i==LS||i==RS){
            slider(l,"摇杆半径",4,30,Math.round(layout.radius(i)*100),"%",value->{
                if(i==LS)layout.leftRadius=value/100f;else layout.rightRadius=value/100f;
            });
            if(i==RS)toggle(l,"连续滑动视角",layout.rightMode==CAMERA,v->layout.rightMode=v?CAMERA:STICK);
        }else{
            toggle(l,"只点按一次",layout.tap[i],v->layout.tap[i]=v);
            add(l,text(c,"关闭时支持长按，开启时只点按一次。"+(i>=A&&i<=Layout.Y?"若首页 ABXY 设为单次点按，四个键均只点按一次。":""),13,SUB,false),3);
        }
        add(l,compact(c,"停用此键",0xfffce9ec,RED,v->{layout.active[i]=false;selected=-1;closePanel();}),13);
    }

    final class Board extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int slop;
        private float startX,startY,offsetX,offsetY;
        private int held=-1;
        private boolean moved;
        Board(Context c){
            super(c);slop=ViewConfiguration.get(c).getScaledTouchSlop();
            setContentDescription("拖动按键设置触点，轻点调整单键");
        }
        private float unit(){return Math.min(planeWidth(),planeHeight());}
        private float size(){return Math.max(dp(c,14),Math.min(dp(c,23),unit()*.056f));}
        @Override protected void onDraw(Canvas canvas){
            if(overGame)getLocationOnScreen(origin);
            int w=getWidth(),h=getHeight();
            if(!overGame){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(0x114fdbdf);
                int step=dp(c,32);
                for(int x=w/2%step;x<w;x+=step)canvas.drawLine(x,0,x,h,paint);
                for(int y=h/2%step;y<h;y+=step)canvas.drawLine(0,y,w,y,paint);
                paint.setStyle(Paint.Style.FILL);paint.setColor(0x8cbbd1ee);paint.setTextSize(sp(c,13));
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(layout.wide?"横屏预调":"竖屏预调",w*.5f,h*.34f,paint);
            }
            for(int i=0;i<COUNT;i++)if(layout.visible(i)&&i!=selected)drawControl(canvas,i);
            if(selected>=0 && layout.visible(selected))drawControl(canvas,selected);
        }
        private void drawControl(Canvas canvas,int i){
            float x=localX(i),y=localY(i),r=size();
            int color=i==RS?0xffa6c8ff:MINT;
            if(i==held && moved){
                paint.setStyle(Paint.Style.STROKE);paint.setColor(0xb4ffffff);paint.setStrokeWidth(dp(c,.6f));
                canvas.drawLine(x,0,x,getHeight(),paint);canvas.drawLine(0,y,getWidth(),y,paint);
            }
            if(i<2){
                float reach=unit()*layout.radius(i);
                paint.setStyle(Paint.Style.FILL);paint.setColor(0x303acdae);canvas.drawCircle(x,y,reach,paint);
                paint.setColor(color);paint.setStrokeWidth(dp(c,1.4f));paint.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(x,y,reach,paint);
            }
            paint.setColor(i==selected?color:0xe011223d);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(c,1.7f));paint.setColor(i==selected?WHITE:color);
            canvas.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.FILL);paint.setTextSize(Math.min(r*.78f,sp(c,15)));
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(i==selected?NIGHT:WHITE);
            canvas.drawText(NAMES[i],x,y-(paint.descent()+paint.ascent())*.5f,paint);
            if(i>=A && layout.tap[i])canvas.drawCircle(x,y+r*.68f,dp(c,1.5f),paint);
        }
        private int hit(float x,float y){
            int id=-1;float best=Math.max(size()+dp(c,6),dp(c,22));
            for(int i=0;i<COUNT;i++)if(layout.visible(i)){
                float d=(float)Math.hypot(localX(i)-x,localY(i)-y);
                if(d<best){id=i;best=d;}
            }
            return id;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(overGame)getLocationOnScreen(origin);
            float x=e.getX(),y=e.getY();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    held=hit(x,y);selected=held;startX=x;startY=y;moved=false;
                    if(held>=0){offsetX=localX(held)-x;offsetY=localY(held)-y;}
                    invalidate();return true;
                case MotionEvent.ACTION_MOVE:
                    if(held<0)return true;
                    if(Math.hypot(startX-x,startY-y)>slop)moved=true;
                    if(moved){
                        float edge=dp(c,5);
                        layout.place(held,(origin[0]+bound(x+offsetX,edge,getWidth()-edge))/planeWidth(),
                                (origin[1]+bound(y+offsetY,edge,getHeight()-edge))/planeHeight());
                        showHint(coordinates(held));invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if(held>=0 && !moved)options(held);
                    held=-1;invalidate();return true;
                case MotionEvent.ACTION_CANCEL:
                    held=-1;invalidate();return true;
            }
            return true;
        }
    }
}
