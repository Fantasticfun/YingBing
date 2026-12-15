package app.yingbing.pad;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/*
 * Adapted from zxt-dev/KeyMapper TouchEngine.kt, copyright (c) 2026 zxt-dev (MIT).
 * See LICENSE in this source tree and the notice embedded in the APK.
 *
 * A contact lives until Android acknowledges its final segment. A rapid second
 * press can therefore wait behind a pending release without replacing its ID.
 * Model is independent from Android to allow deterministic regression tests.
 */
final class Contacts<T> {
    static final class Finger<T> {
        final int id,originX,originY;
        int lastX,lastY,x,y;
        boolean up,sent,overflow;
        boolean singleTap;
        long releaseAfter;
        int press;
        T previous;
        Finger(int id,int x,int y){
            this.id=id; originX=lastX=this.x=x; originY=lastY=this.y=y;
        }
    }
    static final class Segment<T> {
        final Finger<T> f;
        final int x,y,start;
        final boolean finish;
        T stroke;
        Segment(Finger<T> finger,int offset){
            f=finger; x=f.x; y=f.y; finish=f.up; start=offset;
        }
    }
    private final List<Finger<T>> fingers=new ArrayList<>();
    private final int max;
    private int issued;
    private boolean busy;
    Contacts(int max){this.max=max;}
    int size(){return fingers.size();}
    private Finger<T> find(int id){
        for(Finger<T> f:fingers) if(f.id==id && !f.up) return f;
        return null;
    }
    Finger<T> down(int id,int x,int y){
        Finger<T> hit=find(id);
        if(hit!=null){hit.x=x;hit.y=y;return hit;}
        if(fingers.size()>=max*2) return null;
        Finger<T> f=new Finger<>(id,x,y);
        fingers.add(f);
        return f;
    }
    void move(int id,int x,int y){
        Finger<T> f=find(id); if(f!=null){f.x=x;f.y=y;}
    }
    void up(int id){Finger<T> f=find(id); if(f!=null) f.up=true;}
    void releaseAll(){
        Iterator<Finger<T>> iter=fingers.iterator();
        while(iter.hasNext()){
            Finger<T> f=iter.next();
            if(f.previous==null && !f.sent) iter.remove();
            else {f.up=true;f.releaseAfter=0;if(!f.sent){f.x=f.lastX; f.y=f.lastY;}}
        }
    }

    List<Segment<T>> plan(){
        if(busy || fingers.isEmpty()) return null;
        boolean continuing=false,change=false;
        int reserved=0;
        boolean overflowHeld=false,overflowEnding=false;
        for(Finger<T> f:fingers) if(f.previous!=null){
            continuing=true; reserved++;
            if(f.overflow){if(f.up) overflowEnding=true;else overflowHeld=true;}
            change|=f.up || f.lastX!=f.x || f.lastY!=f.y;
        }
        if(!continuing) issued=0;
        int ids=0;
        List<Segment<T>> frame=new ArrayList<>(max);
        for(Finger<T> f:fingers) if(f.previous!=null){
            frame.add(new Segment<>(f,0));
            ids|=1<<f.id;
        }
        for(Finger<T> f:fingers){
            if(f.previous!=null || (ids&(1<<f.id))!=0 || frame.size()>=max) continue;
            // On Android 14 the first instant of a continuation must contain
            // only contacts that already existed. Add any new finger at +1 ms.
            frame.add(new Segment<>(f,continuing?1:0)); ids|=1<<f.id;
            change=true;
        }
        // A stationary continuation produces no MotionEvent on AOSP and is
        // reported as cancelled. Leave it down until an actual change arrives.
        if(!change) return null;
        // AOSP remembers assigned IDs until the last UP, and reuses ID 10
        // after reaching that value. A single new contact can reuse it safely
        // when the previous holder has ended. This preserves a long stick hold.
        int starting=frame.size()-reserved;
        int newOverflow=Math.max(0,starting-Math.max(0,10-issued));
        if(overflowEnding && newOverflow==1 && !overflowHeld){
            frame.subList(reserved,frame.size()).clear();
        } else if(continuing && newOverflow+(overflowHeld?1:0)>1){
            ArrayList<Finger<T>> again=new ArrayList<>();
            frame.clear();
            for(Finger<T> f:fingers) if(f.previous!=null){
                if(!f.up){
                    Finger<T> restart=new Finger<>(f.id,f.originX,f.originY);
                    restart.x=f.x;restart.y=f.y;again.add(restart);
                }
                f.up=true;
                frame.add(new Segment<>(f,0));
            }
            fingers.addAll(again);
        }
        for(Segment<T> s:frame){
            s.f.sent=true;
            if(s.f.previous==null)s.f.overflow=issued++>=10;
        }
        busy=true;
        return frame;
    }
    void complete(List<Segment<T>> frame){
        for(Segment<T> s:frame){
            Finger<T> f=s.f; f.sent=false;
            if(s.finish) fingers.remove(f);
            else {f.lastX=s.x;f.lastY=s.y;f.previous=s.stroke;}
        }
        busy=false;
    }
    void cancel(){busy=false; fingers.clear(); issued=0;}
}
