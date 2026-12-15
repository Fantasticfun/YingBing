package app.yingbing.pad;

import java.util.*;
import static app.yingbing.pad.Layout.*;

/** Runs with a plain JDK, no Android SDK or network. */
public class CoreCheck {
    private static int checked;
    private static void ok(boolean b,String why){
        if(!b)throw new AssertionError(why);
        checked++;
    }
    static final class Out implements Router.Touch {
        int keys,downs,ups,taps,moves,x,y;
        int w,h;
        Out(int w,int h){this.w=w;this.h=h;}
        void point(int x,int y){
            ok(x>=0&&x<w&&y>=0&&y<h,"point outside screen");
            this.x=x;this.y=y;
        }
        public void down(int id,int x,int y){point(x,y);ok((keys&(1<<id))==0,"duplicate down");keys|=1<<id;downs++;}
        public void up(int id){ok((keys&(1<<id))!=0,"up without down");keys&=~(1<<id);ups++;}
        public void move(int id,int x,int y){point(x,y);ok((keys&(1<<id))!=0,"move without down");moves++;}
        public void tap(int id,int x,int y){point(x,y);taps++;}
        public void releaseAll(){keys=0;}
    }
    static void encoding(){
        for(boolean landscape:new boolean[]{false,true}){
            Layout l=new Layout(landscape);
            l.place(B,.23f,.45f);l.active[R3]=true;l.tap[X]=true;
            l.rightMode=CAMERA;l.dpadStick=false;l.speed=1.97f;l.swapAxes=true;
            String encoded=l.encode();
            ok(Layout.decode(encoded,landscape).encode().equals(encoded),"round trip");
            String defaults=new Layout(landscape).encode();
            for(String bad:new String[]{null,"","bad",encoded+";n",encoded.replace("1.97","NaN"),"2;1;4"}){
                ok(Layout.decode(bad,landscape).encode().equals(defaults),"unsafe layout loaded");
            }
        }
    }
    static void mergedInput(){
        PadState p=new PadState();
        p.axes(.09f,-.11f,0,0,1,-1,.9f,0);
        ok(p.held(UP)&&p.held(RIGHT)&&p.held(LT)&&!p.held(RT),"axis");
        p.key(LT,true);p.axes(0,0,0,0,0,0,0,0);
        ok(p.held(LT),"digital trigger");
        p.key(LT,false);ok(!p.held(LT),"trigger release");
        for(float f:new float[]{.51f,.41f,.30f,.29f}){
            p.axes(0,0,0,0,0,0,0,f);ok(p.held(RT),"trigger chatter");
        }
        p.axes(0,0,0,0,0,0,0,.20f);ok(!p.held(RT),"trigger off");
        ok(PadState.scale(.01f,.05f,.16f)==0,"dead zone");
        ok(Math.abs(PadState.scale(1,1,.16f)-.707107f)<.00001f,"diagonal");
        p.clear();ok(p.bits()==0,"reset");
        Out out=new Out(2200,1080);Router r=new Router(new Layout(true),out.w,out.h,out);
        r.state.key(UP,true);r.state.key(RIGHT,true);r.update();
        ok(out.keys==1,"digital stick");
        r.state.key(A,true);r.update();r.update();ok(out.downs==2,"repeat");
        r.layout.tap[B]=true;r.state.key(B,true);r.update();r.update();ok(out.taps==1,"tap");
        r.reset();ok(out.keys==0,"all contacts released");
    }
    static void backupFaceKeys(){
        int[] arrow={DOWN,RIGHT,LEFT,UP};
        for(int face=A;face<=Y;face++)for(boolean first:new boolean[]{false,true}){
            int direction=arrow[face-A];
            Out out=new Out(2800,1272);Router r=new Router(new Layout(true),out.w,out.h,out);
            r.hatFaces=true;
            r.state.key(first?direction:face,true);r.update();
            ok(out.keys==(1<<face) && out.downs==1,"wrong backup face");
            r.state.key(first?face:direction,true);r.update();
            r.state.key(first?direction:face,false);r.update();
            ok(out.keys==(1<<face) && out.downs==1 && out.ups==0,"same contact released too early");
            r.state.key(first?face:direction,false);r.update();
            ok(out.keys==0 && out.ups==1,"stuck after direction release");
            r.faceTap=true;
            r.state.key(direction,true);r.update();r.update();
            ok(out.taps==1 && out.keys==0,"direction should tap once");
            r.reset();r.layout.active[face]=false;
            ok(!r.maps(direction),"disabled face accepted");
            r.state.key(direction,true);r.update();ok(out.taps==1,"disabled face triggered");
        }
    }
    static void docking(){
        int[] widths={320,360,393,411,432,480,600,720,800};
        for(int shortSide:widths)for(float ratio:new float[]{1.333f,1.6f,1.777f,2f,2.16f,2.4f})
            for(boolean wide:new boolean[]{false,true}){
                int longSide=Math.round(shortSide*ratio);
                int w=wide?longSide:shortSide,h=wide?shortSide:longSide;
                Layout profile=new Layout(wide);
                for(int step=0;step<=20;step++)for(boolean right:new boolean[]{false,true}){
                    Dock d=Dock.find(profile,w,h,42,5,right,step*.05f);
                    ok(d.x>=0&&d.y>=0&&d.x+42<=w&&d.y+42<=h,"handle outside");
                    for(int key=0;key<COUNT;key++)if(profile.visible(key)){
                        float x=profile.x[key]*w,y=profile.y[key]*h;
                        ok(x<d.x||x>d.x+42||y<d.y||y>d.y+42,"handle covers mapping");
                    }
                }
            }
    }
    static void stress(){
        Random random=new Random(4607);
        for(int pass=0;pass<10;pass++){
            int w=pass%2==0?2400:1080,h=3480-w;
            Layout l=new Layout(w>h);l.dpadStick=pass%3==0;
            Arrays.fill(l.active,true);l.rightMode=pass%2;l.flipY=pass%3!=0;
            for(int i=0;i<COUNT;i++){l.place(i,random.nextFloat(),random.nextFloat());if(i>=2)l.tap[i]=random.nextBoolean();}
            Out out=new Out(w,h);Router r=new Router(l,w,h,out);
            for(int frame=0;frame<3000;frame++){
                int key=2+random.nextInt(COUNT-2);
                r.state.key(key,random.nextBoolean());
                r.state.axes(random.nextFloat()*2-1,random.nextFloat()*2-1,random.nextFloat()*2-1,
                        random.nextFloat()*2-1,random.nextInt(3)-1,random.nextInt(3)-1,
                        random.nextFloat(),random.nextFloat());
                r.update();r.frame(1+frame*16L);
                if(frame%112==0)r.reset();
            }
            r.reset();ok(out.keys==0,"stuck on random reset");
        }
    }
    public static void main(String[] args){
        encoding();mergedInput();backupFaceKeys();docking();stress();
        System.out.println("PASS  "+checked+" assertions, 30,000 input frames and 4,536 docking positions.");
    }
}
