package app.yingbing.pad;

import java.util.Locale;

/**
 * Device-independent layout. All coordinates are fractions of the full display.
 * Radii are fractions of the shorter side. No Android dependencies.
 */
final class Layout {
    static final int LS=0, RS=1, A=2, B=3, X=4, Y=5, LB=6, RB=7, LT=8, RT=9,
            L3=10, R3=11, START=12, SELECT=13, UP=14, LEFT=15, DOWN=16, RIGHT=17;
    static final int COUNT = 18;
    static final String[] NAMES = {
        "LS", "RS", "A", "B", "X", "Y", "LB", "RB", "LT", "RT",
        "L3", "R3", "开始", "选择", "↑", "←", "↓", "→"
    };
    static final int STICK=0, CAMERA=1;
    final float[] x=new float[COUNT], y=new float[COUNT];
    final boolean[] active=new boolean[COUNT];
    final boolean[] tap=new boolean[COUNT];
    final boolean wide;
    float leftRadius=.130f, rightRadius=.115f, dead=.16f, speed=1.0f;
    int rightMode=STICK;
    boolean flipY, dpadStick=true, swapAxes;

    Layout(boolean landscape) {
        wide=landscape;
        if (wide) {
            place(LS,.176f,.691f); place(RS,.630f,.617f);
            place(A,.830f,.791f); place(B,.904f,.646f);
            place(X,.756f,.646f); place(Y,.830f,.501f);
            place(LB,.145f,.208f); place(RB,.855f,.208f);
            place(LT,.064f,.365f); place(RT,.936f,.365f);
            place(L3,.315f,.834f); place(R3,.654f,.859f);
            place(START,.575f,.215f); place(SELECT,.425f,.215f);
            place(UP,.376f,.465f); place(DOWN,.376f,.735f);
            place(LEFT,.308f,.600f); place(RIGHT,.444f,.600f);
        } else {
            place(LS,.234f,.746f); place(RS,.679f,.497f);
            place(A,.759f,.848f); place(B,.896f,.764f);
            place(X,.622f,.764f); place(Y,.759f,.680f);
            place(LB,.177f,.181f); place(RB,.823f,.181f);
            place(LT,.095f,.305f); place(RT,.905f,.305f);
            place(L3,.427f,.844f); place(R3,.816f,.594f);
            place(START,.605f,.166f); place(SELECT,.395f,.166f);
            place(UP,.237f,.419f); place(LEFT,.110f,.493f);
            place(DOWN,.237f,.567f); place(RIGHT,.364f,.493f);
        }
        for(int i=0;i<=RT;i++) active[i]=true;
    }

    Layout(Layout src) {
        this(src.wide);
        for(int i=0;i<COUNT;i++){
            place(i,src.x[i],src.y[i]);
            active[i]=src.active[i]; tap[i]=src.tap[i];
        }
        leftRadius=src.leftRadius; rightRadius=src.rightRadius; dead=src.dead; speed=src.speed;
        flipY=src.flipY; rightMode=src.rightMode; dpadStick=src.dpadStick; swapAxes=src.swapAxes;
    }

    static float bound(float value, float lo, float hi) {
        return Float.isFinite(value) ? Math.max(lo, Math.min(hi,value)) : lo;
    }
    void place(int i,float xx,float yy){
        x[i]=bound(xx,.004f,.996f); y[i]=bound(yy,.004f,.996f);
    }
    boolean visible(int i) { return active[i] && (i<UP || !dpadStick); }
    int count() { int n=0; for(int i=0;i<COUNT;i++) if(visible(i)) n++; return n; }
    float radius(int i){return i==LS?leftRadius:rightRadius;}
    String title(int i){
        if(i==LS) return "左摇杆";
        if(i==RS) return rightMode==CAMERA?"右摇杆 · 视角":"右摇杆";
        if(i>=UP) return "方向 "+NAMES[i];
        return NAMES[i];
    }
    String details(int i){
        if(i<2) return Math.round(100*radius(i))+"%";
        return tap[i]?"点按":"跟手";
    }

    // A versioned, strictly sized local format. Old or damaged data falls back to the preset.
    String encode(){
        StringBuilder b=new StringBuilder("2;");
        b.append(leftRadius).append(';').append(rightRadius).append(';').append(dead).append(';');
        b.append(speed).append(';').append(rightMode).append(';').append(flipY?1:0).append(';');
        b.append(dpadStick?1:0).append(';').append(swapAxes?1:0);
        for(int i=0;i<COUNT;i++) b.append(';').append(x[i]).append(';').append(y[i])
                .append(';').append(active[i]?1:0).append(';').append(tap[i]?1:0);
        return b.toString();
    }
    private static float numeric(String s,float min,float max) {
        float n=Float.parseFloat(s);
        if(!Float.isFinite(n) || n<min || n>max) throw new IllegalArgumentException();
        return n;
    }
    private static boolean bool(String s){
        if(!"0".equals(s) && !"1".equals(s)) throw new IllegalArgumentException();
        return "1".equals(s);
    }
    static Layout decode(String s,boolean wide) {
        if(s==null || s.length()>4096) return new Layout(wide);
        try {
            String[] a=s.split(";",-1);
            if(a.length!=9+COUNT*4 || !"2".equals(a[0])) return new Layout(wide);
            Layout p=new Layout(wide);
            p.leftRadius=numeric(a[1],.04f,.32f);
            p.rightRadius=numeric(a[2],.04f,.32f);
            p.dead=numeric(a[3],.02f,.5f);
            p.speed=numeric(a[4],.2f,3.0f);
            p.rightMode=bool(a[5])?CAMERA:STICK;
            p.flipY=bool(a[6]); p.dpadStick=bool(a[7]); p.swapAxes=bool(a[8]);
            int k=9;
            for(int i=0;i<COUNT;i++) {
                p.place(i,numeric(a[k++],0,1),numeric(a[k++],0,1));
                p.active[i]=bool(a[k++]); p.tap[i]=bool(a[k++]);
            }
            return p;
        } catch(IllegalArgumentException badData) {return new Layout(wide);}
    }
}
