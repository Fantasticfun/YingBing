package app.yingbing.pad;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import static app.yingbing.pad.Ui.*;
import static app.yingbing.pad.Layout.*;

/** The same controller drawing is a live display in the hardware tester. */
final class PadArt extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body=new Path();
    private final PadState state;
    private final boolean decorative;
    private final Shader shell;
    PadArt(Context c, PadState state){
        super(c);this.state=state;decorative=state==null;
        body.moveTo(78,38);
        body.cubicTo(55,34,42,47,32,73);
        body.cubicTo(19,110,9,157,21,176);
        body.cubicTo(34,198,53,186,66,168);
        body.lineTo(90,135);body.cubicTo(107,144,123,140,135,133);
        body.lineTo(185,133);body.cubicTo(197,140,213,144,230,135);
        body.lineTo(254,168);body.cubicTo(267,186,286,198,299,176);
        body.cubicTo(311,157,301,110,288,73);
        body.cubicTo(278,47,265,34,242,38);
        body.cubicTo(192,47,128,47,78,38);body.close();
        shell=new LinearGradient(60,30,168,193,0xfffcffff,0xffb6c8e2,Shader.TileMode.CLAMP);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private boolean on(int i){return state!=null && state.held(i);}
    private void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void circle(Canvas c,float x,float y,float r,int color){fill(color);c.drawCircle(x,y,r,p);}
    private void rect(Canvas c,float x,float y,float w,float h,float r,int color){
        fill(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void caption(Canvas c,String s,float x,float y,int size,int color){
        fill(color);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(s,x,y-(p.descent()+p.ascent())/2,p);
    }
    private void stick(Canvas c,float x,float y,float dx,float dy,int key){
        boolean moving=dx*dx+dy*dy>.025f;
        circle(c,x,y,24,0xffa2b2cc);
        circle(c,x,y,22,0xff273d5a);
        float u=x+dx*11,v=y+dy*11;
        circle(c,u,v+2,17,0xff06182a);
        circle(c,u,v,17,moving||on(key)?MINT:0xff576e8a);
        circle(c,u,v,14,0xff243750);
        p.setStyle(Paint.Style.STROKE);p.setColor(moving?MINT:0xff445c76);p.setStrokeWidth(1.5f);
        c.drawCircle(u,v,11,p);
    }
    private void key(Canvas c,int i,int x,int y,int accent){
        boolean down=on(i);
        circle(c,x,y+1.4f,11.7f,0xff728cad);
        circle(c,x,y,10.5f,down?MINT:NIGHT);
        if(decorative)circle(c,x,y,4.7f,accent);
        else caption(c,NAMES[i],x,y,12,down?NIGHT:accent);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        c.save();c.translate(getWidth()/2f,getHeight()/2f);
        float factor=Math.min(getWidth()/320f,getHeight()/(decorative?202f:208f));
        c.scale(factor,factor);
        if(decorative)c.rotate(-13);
        c.translate(-160,-104);
        if(decorative){
            circle(c,160,104,99,0x0e72e7dc);circle(c,160,104,81,0x1263edcb);
            p.setStyle(Paint.Style.STROKE);p.setColor(0x306ddcc1);p.setStrokeWidth(1.5f);
            c.drawCircle(160,104,95,p);
        }
        for(int side=0;side<2;side++){
            int shoulder=side==0?LB:RB,trigger=side==0?LT:RT;
            int x=side==0?53:217;
            rect(c,x+6,18,38,26,10,on(trigger)?MINT:0xff526b8c);
            rect(c,x,28,50,27,11,on(shoulder)?MINT:0xff7892b0);
            if(!decorative){
                float v=side==0?state.lt:state.rt;
                rect(c,x+3,9,44,4,2,0xff3f5572);rect(c,x+3,9,44*v,4,2,MINT);
            }
        }
        c.save();c.translate(0,6);fill(0xff6e85a3);c.drawPath(body,p);c.restore();
        p.setShader(shell);c.drawPath(body,p);p.setShader(null);
        rect(c,127,51,66,6,3,0xff819ab7);rect(c,137,52,46,3,1.5f,0xff33d5b2);
        rect(c,123,67,15,7,3,on(SELECT)?GREEN:0xff526a86);
        rect(c,182,67,15,7,3,on(START)?GREEN:0xff526a86);
        circle(c,160,77,10,NIGHT);circle(c,160,77,5,0xff56e9c3);
        stick(c,75,78,decorative?-.2f:state.lx,decorative?.13f:state.ly,L3);
        stick(c,207,114,decorative?.2f:state.rx,decorative?-.17f:state.ry,R3);
        rect(c,104,97,14,42,3,NIGHT);rect(c,90,111,42,14,3,NIGHT);
        if(on(UP))rect(c,106,99,10,12,2,MINT);
        if(on(DOWN))rect(c,106,125,10,12,2,MINT);
        if(on(LEFT))rect(c,92,113,12,10,2,MINT);
        if(on(RIGHT))rect(c,118,113,12,10,2,MINT);
        circle(c,111,118,4,0xff405776);
        key(c,Layout.Y,249,55,0xffffdc87);key(c,Layout.X,227,77,0xff85c2ff);
        key(c,B,271,77,0xffff98a2);key(c,A,249,99,MINT);
        c.restore();
    }
}
