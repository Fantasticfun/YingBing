package app.yingbing.pad;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;

final class Ui {
    static final int W=-1,H=-2;
    static final int PAPER=0xfff3f6fb, INK=0xff15253b, SUB=0xff5a6a80, WHITE=0xffffffff,
            GREEN=0xff006f60, MINT=0xff5cf2c8, WASH=0xffdff7ef, NIGHT=0xff101e36,
            PALE=0xffe8edf5, LITE=0xffecf1f8, LINE=0xffdfe6f0, RED=0xffaa353a;
    static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static int sp(Context c,int n){return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,n,c.getResources().getDisplayMetrics()));}
    static GradientDrawable box(Context c,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;
    }
    static GradientDrawable outlined(Context c,int color,int border,int radius){
        GradientDrawable d=box(c,color,radius); d.setStroke(Math.max(1,dp(c,.8f)),border);return d;
    }
    static void ripple(View v,int bg,int radius){
        Context c=v.getContext();
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x268dc8bd),box(c,bg,radius),box(c,WHITE,radius)));
    }
    static void pad(View v,int x,int y){
        Context c=v.getContext();v.setPadding(dp(c,x),dp(c,y),dp(c,x),dp(c,y));
    }
    static TextView text(Context c,String s,float size,int color,boolean bold){
        TextView t=new TextView(c);
        t.setText(s);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(c,2),1.02f);
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        return t;
    }
    static TextView one(TextView t){t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);return t;}
    static TextView button(Context c,String label,int bg,int fg,View.OnClickListener click){
        TextView b=text(c,label,15,fg,true);
        b.setGravity(Gravity.CENTER); pad(b,12,10); b.setMinHeight(dp(c,48));
        b.setFocusable(true); b.setClickable(true); ripple(b,bg,15);
        b.setOnClickListener(click);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo n){
                super.onInitializeAccessibilityNodeInfo(v,n);n.setClassName("android.widget.Button");
            }
        });
        return b;
    }
    static TextView compact(Context c,String label,int bg,int fg,View.OnClickListener click){
        TextView b=button(c,label,bg,fg,click);b.setTextSize(13);pad(b,11,7);b.setMinHeight(dp(c,38));return b;
    }
    static TextView badge(Context c,String label,int bg,int fg){
        TextView b=one(text(c,label,12,fg,true));
        pad(b,10,5);b.setBackground(box(c,bg,12));b.setGravity(Gravity.CENTER);return b;
    }
    static LinearLayout row(Context c){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    static LinearLayout col(Context c){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    static LinearLayout card(Context c){
        LinearLayout l=col(c);l.setBackground(outlined(c,WHITE,0xffe7ecf4,22));pad(l,17,17);return l;
    }
    static void add(LinearLayout parent,View v,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(W,H);
        lp.topMargin=dp(parent.getContext(),gap);parent.addView(v,lp);
    }
    static void flex(LinearLayout parent,View v,float weight,int left){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,H,weight);
        lp.leftMargin=dp(parent.getContext(),left);parent.addView(v,lp);
    }
    static void block(LinearLayout parent,View v,int size,int left){
        int s=dp(parent.getContext(),size);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(s,s);
        lp.leftMargin=dp(parent.getContext(),left);parent.addView(v,lp);
    }
    static View space(Context c,int w,int h){
        View v=new View(c);v.setLayoutParams(new LinearLayout.LayoutParams(dp(c,w),dp(c,h)));return v;
    }
    static void line(LinearLayout parent,int gap){
        View divider=new View(parent.getContext());divider.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(W,Math.max(1,dp(parent.getContext(),.7f)));
        lp.topMargin=dp(parent.getContext(),gap);parent.addView(divider,lp);
    }
    static void edges(Activity a,View v,boolean dark){
        a.getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController ctrl=a.getWindow().getDecorView().getWindowInsetsController();
        int light=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(ctrl!=null) ctrl.setSystemBarsAppearance(dark?0:light,light);
        v.setOnApplyWindowInsetsListener((view,insets)->{
            Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
    }
    static void fullScreen(Activity a){
        a.getWindow().setDecorFitsSystemWindows(false);
        a.getWindow().getAttributes().layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        WindowInsetsController ctrl=a.getWindow().getDecorView().getWindowInsetsController();
        if(ctrl!=null){
            ctrl.setSystemBarsAppearance(0,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            ctrl.hide(WindowInsets.Type.systemBars());
        }
    }
    static LinearLayout page(Activity a){
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setBackgroundColor(PAPER);
        scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        FrameLayout center=new FrameLayout(a);scroll.addView(center,new ScrollView.LayoutParams(W,H));
        LinearLayout content=col(a);
        int max=dp(a,620);
        int width=a.getResources().getDisplayMetrics().widthPixels>max?max:W;
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(width,H,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        center.addView(content,p);
        content.setPadding(dp(a,18),dp(a,14),dp(a,18),dp(a,26));
        edges(a,scroll,false);a.setContentView(scroll);
        return content;
    }
    static LinearLayout title(Activity a,LinearLayout content,String name){
        LinearLayout top=row(a);
        TextView back=compact(a,"‹  返回",WHITE,GREEN,v->a.finish());
        top.addView(back);flex(top,text(a,name,21,INK,true),1,14);
        add(content,top,2);return top;
    }
    static void toast(Context c,String s){Toast.makeText(c,s,Toast.LENGTH_SHORT).show();}
    static void open(Context c,Intent intent){
        try{c.startActivity(intent);}catch(RuntimeException ex){toast(c,"无法打开，请从系统设置进入。");}
    }
    static class Glyph extends View {
        static final int LOGO=0, GAME=1, CHECK=2, GRID=3, DOT=4, TARGET=5, PLUS=6;
        final int icon,fg;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(Context c,int icon,int fg,int bg,int radius){
            super(c);this.icon=icon;this.fg=fg;setBackground(box(c,bg,radius));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float scale=Math.min(getWidth(),getHeight())/40f;
            c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);
            p.setColor(fg);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.1f);p.setStrokeCap(Paint.Cap.ROUND);
            if(icon==LOGO || icon==GAME){
                Path shape=new Path();
                shape.moveTo(-7,-7);shape.cubicTo(-12,-7,-12,-1,-13,5);shape.cubicTo(-13,10,-9,10,-6,6);
                shape.lineTo(-4,4);shape.lineTo(4,4);shape.lineTo(6,6);shape.cubicTo(9,10,13,10,13,5);
                shape.cubicTo(12,-1,12,-7,7,-7);shape.close();
                if(icon==LOGO) {p.setStyle(Paint.Style.FILL);c.drawPath(shape,p);p.setColor(NIGHT);}
                else c.drawPath(shape,p);
                p.setStrokeWidth(2);c.drawLine(-8,-1,-3,-1,p);c.drawLine(-5.5f,-3.5f,-5.5f,1.5f,p);
                p.setStyle(Paint.Style.FILL);c.drawCircle(4.6f,.2f,1.4f,p);c.drawCircle(8,-2.8f,1.4f,p);
            } else if(icon==CHECK){
                c.drawCircle(0,0,10,p);c.drawLine(-4,0,-1,3,p);c.drawLine(-1,3,5,-4,p);
            } else if(icon==GRID){
                for(int x=-9;x<=2;x+=11) for(int y=-9;y<=2;y+=11)c.drawRoundRect(x,y,x+7,y+7,1.4f,1.4f,p);
            } else if(icon==TARGET){
                c.drawCircle(0,0,9,p);c.drawCircle(0,0,3,p);
                for(int i=0;i<4;i++){c.drawLine(0,8,0,12,p);c.rotate(90);}
            } else if(icon==PLUS){
                c.drawLine(0,-8,0,8,p);c.drawLine(-8,0,8,0,p);
            } else {p.setStyle(Paint.Style.FILL);c.drawCircle(0,0,6,p);}
            c.restore();
        }
    }
}
