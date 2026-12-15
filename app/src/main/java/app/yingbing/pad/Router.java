package app.yingbing.pad;

import static app.yingbing.pad.Layout.*;

/** Pure mapping logic shared by physical controller input and the local test pad. */
final class Router {
    interface Touch {
        void down(int id,int x,int y);
        void move(int id,int x,int y);
        void up(int id);
        void tap(int id,int x,int y);
        void releaseAll();
    }
    final Layout layout;
    final int width,height;
    final PadState state = new PadState();
    boolean faceTap,hatFaces;
    private final Touch out;
    private final float shortSide;
    private final boolean[] down=new boolean[COUNT];
    private float vx,vy,camX,camY;
    private long lastFrame;
    Router(Layout layout,int w,int h,Touch out){
        this.layout=layout;
        width=w; height=h; shortSide=Math.min(w,h); this.out=out;
    }
    private int x(float v){return Math.round(bound(v,1,width-2));}
    private int y(float v){return Math.round(bound(v,1,height-2));}
    private int cx(int i){return x(layout.x[i]*width);}
    private int cy(int i){return y(layout.y[i]*height);}

    int destination(int i){
        if(hatFaces)switch(i){
            case UP:return Y;
            case DOWN:return A;
            case LEFT:return X;
            case RIGHT:return B;
        }
        return i;
    }
    private boolean held(int i){
        if(!hatFaces)return state.held(i);
        if(i>=UP)return false;
        if(state.held(i))return true;
        switch(i){
            case A:return state.held(DOWN);
            case B:return state.held(RIGHT);
            case X:return state.held(LEFT);
            case Y:return state.held(UP);
            default:return false;
        }
    }
    boolean maps(int i){
        i=destination(i);
        return i>=0 && i<COUNT && (i>=UP && layout.dpadStick?layout.active[LS]:layout.visible(i));
    }
    void reset(){
        state.clear();
        for(int i=0;i<COUNT;i++) down[i]=false;
        vx=vy=0; lastFrame=0;
        out.releaseAll();
    }
    void update(){
        for(int i=A;i<COUNT;i++){
            if (!layout.visible(i) || held(i)==down[i]) continue;
            down[i]=held(i);
            if(layout.tap[i] || (faceTap && i>=A && i<=Y)){
                if(down[i]) out.tap(i,cx(i),cy(i));
            } else if(down[i]) out.down(i,cx(i),cy(i));
            else out.up(i);
        }
        boolean hat=!hatFaces && layout.dpadStick && (state.dx()!=0 || state.dy()!=0);
        stick(LS,hat?state.dx():state.lx,hat?state.dy():state.ly);
        stick(RS,state.rx,layout.flipY?-state.ry:state.ry);
    }
    private void stick(int id,float rawX,float rawY){
        if(!layout.active[id]) return;
        float s=PadState.scale(rawX,rawY,layout.dead);
        boolean camera=id==RS && layout.rightMode==CAMERA;
        if(s==0){
            if(down[id]){out.up(id);down[id]=false;}
            if(camera){vx=vy=0; lastFrame=0;}
            return;
        }
        float dx=rawX*s,dy=rawY*s;
        if(!down[id]){
            down[id]=true;
            out.down(id,cx(id),cy(id));
            if(camera) {camX=cx(id);camY=cy(id);}
        }
        if(camera){vx=dx;vy=dy;return;}
        float r=shortSide*layout.radius(id);
        out.move(id,x(cx(id)+r*dx),y(cy(id)+r*dy));
    }
    boolean busy(){return state.bits()!=0||down[LS]||down[RS];}
    boolean movingCamera(){return vx!=0 || vy!=0;}
    void frame(long nowMillis){
        if(!movingCamera()) return;
        float dt=lastFrame==0?.016f:bound((nowMillis-lastFrame)/1000f,0,.05f);
        lastFrame=nowMillis;
        float dist=shortSide*layout.speed*dt*1.08f;
        float nx=camX+vx*dist,ny=camY+vy*dist;
        float dx=nx-cx(RS),dy=ny-cy(RS);
        float r=layout.rightRadius*shortSide;
        if(nx<2||ny<2||nx>=width-2||ny>=height-2||dx*dx+dy*dy>r*r){
            out.up(RS);
            camX=cx(RS); camY=cy(RS);
            out.down(RS,(int)camX,(int)camY);
        } else {
            camX=nx; camY=ny;
            out.move(RS,x(camX),y(camY));
        }
    }
}
