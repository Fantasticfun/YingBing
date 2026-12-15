package app.yingbing.pad;

import static app.yingbing.pad.Layout.*;

/** Merges hat, keys and analog triggers without generating duplicate presses. */
final class PadState {
    private int keys, axes;
    float lx,ly,rx,ry,lt,rt;

    int bits(){return keys | axes;}
    boolean held(int i){return (bits() & (1<<i))!=0;}
    boolean physicalKey(int i){return (keys & (1<<i))!=0;}
    void key(int i,boolean down) {
        if (i<0 || i>=COUNT) return;
        if(down) keys|=1<<i;
        else keys&=~(1<<i);
    }
    int dx(){return (held(RIGHT)?1:0)-(held(LEFT)?1:0);}
    int dy(){return (held(DOWN)?1:0)-(held(UP)?1:0);}
    private void axis(int i,boolean on){if(on) axes|=1<<i; else axes&=~(1<<i);}
    private float signed(float f){return Float.isFinite(f)?bound(f,-1,1):0;}
    void axes(float x,float y,float z,float rz,float hx,float hy,float l,float r) {
        lx=signed(x); ly=signed(y); rx=signed(z); ry=signed(rz);
        lt=bound(l,0,1); rt=bound(r,0,1);
        axis(LEFT,hx<-.5f); axis(RIGHT,hx>.5f); axis(UP,hy<-.5f); axis(DOWN,hy>.5f);
        axis(LT,lt>=(((axes&(1<<LT))!=0)?.28f:.5f));
        axis(RT,rt>=(((axes&(1<<RT))!=0)?.28f:.5f));
    }
    void clear(){keys=axes=0; lx=ly=rx=ry=lt=rt=0;}

    // Radial dead zone preserves direction, even on a square physical stick.
    static float scale(float x,float y,float dead){
        double h=Math.sqrt(x*x+y*y);
        if(!(h>dead)) return 0;
        return (float)((Math.min(1,h)-dead)/((1-dead)*h));
    }
}
