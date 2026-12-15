package app.yingbing.pad;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.accessibilityservice.GestureDescription.StrokeDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.List;

/**
 * Java port of the multi-finger dispatch scheme in zxt-dev/KeyMapper, MIT.
 * Copyright (c) 2026 zxt-dev. Changes include ordered continuation, backpressure,
 * per-contact timing, and a quiescent state for stationary fingers.
 */
final class TouchEngine implements Router.Touch {
    // A short physical press still needs to span a game input sample.
    private static final int MIN_BUTTON_MS=52, ONE_TAP_MS=72;
    interface Result {void receive(int press,boolean success);}
    private final Result result;
    private int ticket;
    private final AccessibilityService service;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Contacts<StrokeDescription> contacts=
            new Contacts<>(Math.min(10,GestureDescription.getMaxStrokeCount()));
    private boolean scheduled;
    private int generation;
    private final Runnable onCancel;
    private final Runnable timeout=()->failed();
    TouchEngine(AccessibilityService service,Runnable onCancel){
        this(service,onCancel,null);
    }
    TouchEngine(AccessibilityService service,Runnable onCancel,Result result){
        this.service=service;this.onCancel=onCancel;this.result=result;
    }
    void tagNextPress(int sequence){ticket=sequence;}
    private void begin(int id,int x,int y,boolean single){
        if(single)contacts.up(id);
        Contacts.Finger<StrokeDescription> f=contacts.down(id,x,y);
        if(id>=Layout.A){
            if(f!=null)f.press=ticket;
            else if(result!=null && ticket!=0)result.receive(ticket,false);
            ticket=0;
        }
        if(f==null)return;
        // One self-contained stroke does not depend on a second dispatch to
        // end a short click. Other held fingers still get continued normally.
        if(single){f.singleTap=true;contacts.up(id);}
        schedule();
    }
    @Override public void down(int id,int x,int y){begin(id,x,y,false);}
    @Override public void move(int id,int x,int y){contacts.move(id,x,y);schedule();}
    @Override public void up(int id){contacts.up(id);schedule();}
    @Override public void tap(int id,int x,int y){begin(id,x,y,true);}
    @Override public void releaseAll(){
        ticket=0;contacts.releaseAll();schedule();
    }
    private void schedule(){
        if(scheduled) return;
        scheduled=true; ui.post(this::pump);
    }
    private void failed(){
        ui.removeCallbacks(timeout); generation++;
        ticket=0;contacts.cancel();onCancel.run();
    }
    private void pump(){
        scheduled=false;
        List<Contacts.Segment<StrokeDescription>> frame=contacts.plan();
        if(frame==null) return;
        int serial=++generation;
        try{
            GestureDescription.Builder b=new GestureDescription.Builder();
            long now=SystemClock.uptimeMillis();
            for(Contacts.Segment<StrokeDescription> segment:frame){
                Contacts.Finger<StrokeDescription> p=segment.f;
                Path path=new Path(); path.moveTo(p.lastX,p.lastY);
                boolean moving=p.lastX!=segment.x || p.lastY!=segment.y;
                if(moving) path.lineTo(segment.x,segment.y);
                long duration=(segment.finish && p.previous==null)?32: (moving?14:9);
                if(p.id>=Layout.A){
                    if(p.previous==null)p.releaseAfter=now+MIN_BUTTON_MS;
                    if(segment.finish)duration=p.singleTap ? ONE_TAP_MS :
                            Math.max(duration,Math.min(MIN_BUTTON_MS,p.releaseAfter-now));
                }
                segment.stroke=p.previous==null ?
                    new StrokeDescription(path,segment.start,duration,!segment.finish) :
                    p.previous.continueStroke(path,0,duration,!segment.finish);
                b.addStroke(segment.stroke);
            }
            boolean ok=service.dispatchGesture(b.build(),new AccessibilityService.GestureResultCallback(){
                @Override public void onCompleted(GestureDescription gesture){
                    if(serial!=generation)return;
                    ui.removeCallbacks(timeout);
                    contacts.complete(frame);
                    if(result!=null)for(Contacts.Segment<StrokeDescription> s:frame){
                        if(s.f.press!=0&&s.finish)result.receive(s.f.press,true);
                    }
                    schedule();
                }
                @Override public void onCancelled(GestureDescription gesture){
                    if(serial==generation)failed();
                }
            },ui);
            if(!ok) failed(); else ui.postDelayed(timeout,1800);
        }catch(RuntimeException invalidGesture){failed();}
    }
}
