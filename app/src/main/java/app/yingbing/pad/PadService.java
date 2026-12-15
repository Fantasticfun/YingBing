package app.yingbing.pad;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;

/**
 * No root window, screenshot, text or node access. Only a target chosen by the
 * user can become active. While idle the service requests neither keys nor axes.
 */
public final class PadService extends AccessibilityService implements InputManager.InputDeviceListener, DisplayManager.DisplayListener {
    private static PadService instance;
    static PadService current(){return instance;}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Handler session=new Handler(Looper.getMainLooper());
    private final Handler demo=new Handler(Looper.getMainLooper());
    private String target;
    private boolean front,paused,menu,training,testing,cameraPending,connected,windowMode;
    private boolean launching,focusGrace,marked,sourceError,waitingForGame,preparing;
    private int retries,sequence,lastButton=-1,lastResult;
    private boolean systemKey;
    private boolean direct,extraFacePath;
    private FaceBinding bindings=new FaceBinding();
    private String rawKey="";
    private final long[] heldSince=new long[Layout.COUNT];
    private final int[] heldDevice=new int[Layout.COUNT];
    private int verifiedFaces;
    private final int[] faceCounts=new int[4];
    // An UP may only stand in for an absent DOWN if the user learned that
    // exact release. Keep a time boundary for each face key across callbacks.
    private final long[] lastRelease=new long[4];
    private String lastPoint="";
    static final int PENDING=1,DONE=2,FAILED=3,DISABLED=4;
    private final Runnable verifyHandle=this::checkHandle;
    private final Runnable verifyLaunch=this::checkLaunch;
    private final Runnable refocus=this::recoverWindowFocus;
    private final Runnable settle=this::settleReceiver;
    private String gameWindow="";
    private boolean faceSeen,windowChanged;
    private long settleUntil;
    private long lastRefocus;
    private final Runnable endGrace=()->{focusGrace=false;stopWaiting();configure();};
    private Router router;
    private TouchEngine engine;
    private Prefs prefs;
    private Overlay overlay;
    private PracticeActivity trainer;
    private InputManager devices;
    private DisplayManager screens;
    private long lastSizeCheck;
    private KeyguardManager locks;
    private int lastDevice=-1;
    private final Runnable expire=this::stopSession;
    private final Runnable rotation=this::resize;
    private final Runnable camera=new Runnable(){
        @Override public void run(){
            cameraPending=false;
            if(active() && router.movingCamera()){
                router.frame(SystemClock.uptimeMillis());
                scheduleCamera();
            }
        }
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))stopSession();
        }
    };
    @Override public void onServiceConnected(){
        super.onServiceConnected();
        if(connected)return;
        prefs=new Prefs(this);
        devices=getSystemService(InputManager.class);
        screens=getSystemService(DisplayManager.class);
        locks=getSystemService(KeyguardManager.class);
        overlay=new Overlay(this);
        engine=new TouchEngine(this,this::cancelled,this::pressResult);
        devices.registerInputDeviceListener(this,main);
        screens.registerDisplayListener(this,main);
        registerReceiver(screen,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
        connected=true;instance=this;
        configure();
    }
    private void cancelled(){
        if(lastResult==PENDING)pressResult(sequence,false);
        if(router!=null)router.reset();
        if(testing){endDemo(false);}
    }
    // Request only the sources needed right now. Android intercepts the entire
    // source once setMotionEventSources() is used, even if a handler ignores it.
    private void configure(){configure(false);}
    private void configure(boolean force){
        if(!connected)return;
        try{
            updateSources(true,force);
            if(!menu)sourceError=false;
        }catch(RuntimeException rejected){
            // An OEM can refuse the generic motion source. Do not tear down the
            // control surface in that case. Try just the key filter.
            sourceError=true;
            try{updateSources(false,true);}catch(RuntimeException ignored){}
        }
    }
    private void updateSources(boolean withJoystick,boolean force){
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null){
            info=new AccessibilityServiceInfo();
            info.feedbackType=AccessibilityServiceInfo.FEEDBACK_GENERIC;
        }
        int flags=info.flags & ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        int eventTypes=target==null?0:AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        // Some full-screen launchers only produce a focus event on the first
        // frame. This fallback is restricted to a user-initiated launch.
        if(launching||focusGrace)eventTypes|=AccessibilityEvent.TYPE_VIEW_FOCUSED|AccessibilityEvent.TYPE_VIEW_CLICKED;
        int motion=0;
        if(active() && !training && (!direct||extraFacePath))flags|=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        if(active() && !usingWindow() && withJoystick){
            Layout p=router.layout;
            if(router.hatFaces||p.active[Layout.LS]||p.active[Layout.RS]||p.active[Layout.LT]||p.active[Layout.RT]||
                    p.visible(Layout.UP)||p.visible(Layout.DOWN)||p.visible(Layout.LEFT)||p.visible(Layout.RIGHT))
                motion=InputDevice.SOURCE_JOYSTICK;
        }
        if(!force && flags==info.flags && eventTypes==info.eventTypes && motion==info.getMotionEventSources())return;
        info.flags=flags;info.eventTypes=eventTypes;info.setMotionEventSources(motion);
        setServiceInfo(info);
    }
    private boolean active(){return connected && target!=null && front && !paused && !menu && router!=null;}
    void arm(String pkg){
        stopSession();
        if(!Prefs.allowed(this,pkg))return;
        target=pkg;launching=true;windowMode=prefs.windowMode(pkg);configure();
        session.postDelayed(expire,30000);
    }
    void prepareLaunch(String pkg){
        arm(pkg);
        preparing=awaiting(pkg);
    }
    boolean awaiting(String pkg){return connected && launching && pkg.equals(target);}
    // Only the button that actually launches the selected game arms the
    // waiting UI. It neither subscribes to controllers nor enables touch.
    void launchIssued(String pkg){
        if(!connected||!pkg.equals(target)||training)return;
        preparing=false;
        settleUntil=SystemClock.uptimeMillis()+15000;
        if(front){scheduleSettle();return;}
        if(!awaiting(pkg))return;
        waitForGame();
    }
    private void waitForGame(){
        waitingForGame=true;
        session.removeCallbacks(verifyLaunch);session.postDelayed(verifyLaunch,1150);
    }
    private boolean canShowWaiting(){
        return connected && waitingForGame && (launching||focusGrace) && !front && target!=null && !training;
    }
    private void checkLaunch(){
        if(!canShowWaiting())return;
        if(locks.isKeyguardLocked()){stopSession();return;}
        configure();
        if(!overlay.waitingVisible())overlay.waiting(false);
        if(canShowWaiting())session.postDelayed(verifyLaunch,2400);
    }
    void waitingMenu(boolean open){
        if(canShowWaiting())overlay.waiting(open);
    }
    void retryLaunch(boolean floating){
        if(!canShowWaiting())return;
        String pkg=target;
        if(locks.isKeyguardLocked()||!Prefs.allowed(this,pkg)){stopSession();return;}
        Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null){stopSession();return;}
        if(floating)prefs.chooseReceiver(pkg,true);
        arm(pkg);
        if(!awaiting(pkg))return;
        try{
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            launchIssued(pkg);startActivity(launch);
        }catch(RuntimeException blocked){
            stopSession();Ui.toast(this,"请从映柄首页重新启动游戏。");
        }
    }
    private void stopWaiting(){
        session.removeCallbacks(verifyLaunch);waitingForGame=false;
        overlay.clearWaiting();
    }
    void practice(PracticeActivity a){
        stopSession();
        target=Prefs.TRAINING;training=true;trainer=a;windowMode=true;
        enter();
    }
    void leavePractice(PracticeActivity a){if(trainer==a)stopSession();}
    private void enter(){
        if(target==null||locks.isKeyguardLocked())return;
        if(front){if(!training && !menu)ensureSoon();return;}
        stopWaiting();launching=false;focusGrace=false;front=true;
        session.removeCallbacks(expire);session.removeCallbacks(endGrace);
        rebuild();
        if(!training)showHandle();else configure();
    }
    // A splash activity and the game surface can share one package. Recheck
    // after the last transition, while there is no input to interrupt. This is
    // bounded to user launches, not a periodic toggle of a working receiver.
    private void targetWindow(AccessibilityEvent e,String cl,boolean focus){
        boolean returning=!front;
        if(returning){faceSeen=false;windowChanged=false;gameWindow="";}
        if(!focus){
            String id=e.getWindowId()+"/"+cl;
            if(!gameWindow.isEmpty()&&!id.equals(gameWindow))windowChanged=true;
            gameWindow=id;
        }
        enter();
        if(returning||windowChanged)scheduleSettle();
    }
    private void scheduleSettle(){
        session.removeCallbacks(settle);
        if(active()&&!training&&!faceSeen&&SystemClock.uptimeMillis()<settleUntil)
            session.postDelayed(settle,720);
    }
    private void settleReceiver(){
        if(!active()||training||faceSeen||SystemClock.uptimeMillis()>settleUntil)return;
        if(locks.isKeyguardLocked()){stopSession();return;}
        Router current=router;
        ensureSize();
        if(!active()||router!=current)return;
        if(router.busy()){scheduleSettle();return;}
        boolean reattach=windowChanged||(usingWindow()&&!overlay.hasControllerFocus());
        windowChanged=false;
        if(reattach){
            lastRefocus=SystemClock.uptimeMillis();
            showHandle();
        }
        // Re-submit the final, unchanged sources once. Some frameworks report
        // the requested values before the game window has finished attaching.
        configure(true);
    }
    private void rebuild(){
        if(!front||target==null)return;
        rebuild(overlay.bounds());
    }
    private void rebuild(Rect r){
        resetInputs();
        sequence++;lastButton=-1;lastResult=0;lastPoint="";
        Layout p=prefs.layout(target,r.width()>=r.height());
        router=new Router(p,r.width(),r.height(),engine);
        router.faceTap=!training && prefs.faceTap(target);
        rawKey="";
        direct=p.wide&&!training&&prefs.direct(target);
        if(!direct)extraFacePath=false;
        router.hatFaces=p.wide&&!training&&prefs.directions(target);
        bindings=p.wide&&!training?FaceBinding.decode(prefs.bindings(target)):new FaceBinding();
    }
    private void showHandle(){
        if(!front||training||menu)return;
        java.util.Arrays.fill(lastRelease,SystemClock.uptimeMillis());
        session.removeCallbacks(verifyHandle);
        session.removeCallbacks(refocus);
        retries=0;
        attachHandle();
        // Always create the visible control before requesting system input.
        configure();
    }
    private void attachHandle(){
        overlay.bubble(paused);
        ensureSoon();
    }
    private void ensureSoon(){
        if(!front||training||menu)return;
        if(!session.hasCallbacks(verifyHandle))session.postDelayed(verifyHandle,retries==0?280:retries==1?650:1450);
    }
    void handleDetached(){
        if(!front||training||menu)return;
        session.removeCallbacks(verifyHandle);ensureSoon();
    }
    private void checkHandle(){
        if(!front||training||menu||router==null)return;
        if(locks.isKeyguardLocked()){stopSession();return;}
        Rect r=overlay.bounds();
        if(r.width()!=router.width || r.height()!=router.height){resize();return;}
        if(overlay.handleVisible(r)){
            retries=0;
            // A service can stay bound after its input sources are cleared.
            // Reconcile, but do not replace a working receiver or touch stream.
            if(!paused&&!sourceError)configure();
            if(front&&!menu)session.postDelayed(verifyHandle,2200);
            return;
        }
        if(retries++<4){attachHandle();return;}
        stopSession();
        Ui.toast(this,"未能显示手柄小球，已停止映射。请返回映柄重试。");
    }
    private void resetInputs(){
        session.removeCallbacks(camera);cameraPending=false;lastDevice=-1;
        java.util.Arrays.fill(heldSince,0);
        java.util.Arrays.fill(heldDevice,-1);verifiedFaces=0;
        java.util.Arrays.fill(lastRelease,SystemClock.uptimeMillis());
        if(router!=null)router.reset();
    }
    private void suspend(){
        stopWaiting();session.removeCallbacks(refocus);session.removeCallbacks(settle);
        front=false;menu=false;launching=false;focusGrace=false;preparing=false;direct=false;extraFacePath=false;rawKey="";
        session.removeCallbacks(endGrace);
        session.removeCallbacks(verifyHandle);session.removeCallbacks(rotation);
        sequence++;lastButton=-1;lastResult=0;lastPoint="";
        endDemo(false);
        resetInputs();
        router=null;
        overlay.hide();
        configure();
        session.removeCallbacks(expire);
        if(target!=null)session.postDelayed(expire,120000);
    }
    void stopSession(){
        if(!connected)return;
        session.removeCallbacksAndMessages(null);
        target=null;paused=false;marked=false;lastRefocus=0;
        settleUntil=0;gameWindow="";faceSeen=false;windowChanged=false;
        java.util.Arrays.fill(faceCounts,0);
        suspend();
        trainer=null;training=false;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(target==null || event==null || preparing)return;
        boolean focus=event.getEventType()==AccessibilityEvent.TYPE_VIEW_FOCUSED||
                event.getEventType()==AccessibilityEvent.TYPE_VIEW_CLICKED;
        if(focus ? ((!launching && !focusGrace) || training) : event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        if(event.getDisplayId()!=Display.DEFAULT_DISPLAY && event.getDisplayId()!=Display.INVALID_DISPLAY)return;
        CharSequence name=event.getPackageName();
        if(name==null)return;
        String pkg=name.toString();
        if(focus && !target.equals(pkg))return;
        if(pkg.equals(getPackageName())){
            // Non-focusable overlay windows can emit their own state events.
            // Normal app pages explicitly end sessions in onResume.
            if(training && trainer!=null && trainer.hasWindowFocus())enter();
            return;
        }
        String cl=String.valueOf(event.getClassName());
        // Toast events describe transient messages, not foreground changes.
        // OEM game assistants can use their own package for those events.
        if("android.widget.Toast".equals(cl)||"android.widget.Toast$TN".equals(cl))return;
        boolean panel=pkg.equals("com.android.systemui") || cl.startsWith("android.widget.")
                || cl.startsWith("android.view.");
        if(!training && target.equals(pkg)){
            targetWindow(event,cl,focus);
        } else if(front){
            suspend();
            // A short system or floating panel can return focus without a
            // second activity transition. Input stays OFF until the selected
            // game itself reports focus again. An app switch cancels this.
            if(!training && panel){
                focusGrace=true;configure();session.postDelayed(endGrace,5000);
                if(!faceSeen&&SystemClock.uptimeMillis()<settleUntil)waitForGame();
            }
        } else if(focusGrace&&!panel){
            session.removeCallbacks(endGrace);endGrace.run();
        } else if(waitingForGame&&!panel){
            // A different activity must never be covered by the waiting UI.
            stopWaiting();
        }
    }
    boolean usingWindow(){return direct||windowMode;}
    boolean direct(){return direct;}
    String modeName(){
        return extraFacePath?"四键双收":direct?"横屏直收":windowMode?"悬浮接收":"系统接收";
    }
    boolean directions(){return router!=null&&router.hatFaces;}
    String faceSummary(){
        return "A "+faceCounts[0]+"    B "+faceCounts[1]+"    X "+faceCounts[2]+"    Y "+faceCounts[3];
    }
    void inputPanel(){
        if(!front||!menu||training||router==null||!router.layout.wide)return;
        resetInputs();configure();
        overlay.inputPanel(bindings.encode(),direct,router.hatFaces);
    }
    void finishInput(boolean save,boolean windowOnly,boolean hat,String learned){
        if(!front||!menu||training||router==null||!router.layout.wide)return;
        if(save){
            extraFacePath=false;
            prefs.saveInput(target,windowOnly,hat,FaceBinding.decode(learned).encode());
            rebuild();
        }
        closeMenu(false);
        if(save)Ui.toast(this,hat?"已保存，十字键代替 ABXY":"已保存本游戏的横屏按键设置");
    }
    Layout activeLayout(){return router==null?null:router.layout;}
    Rect mappedBounds(){
        return router!=null?new Rect(0,0,router.width,router.height):overlay.bounds();
    }
    boolean faceTap(){return router!=null && router.faceTap;}
    void toggleFaceTap(){
        if(!front||training||!menu||router==null)return;
        router.faceTap=!router.faceTap;
        prefs.faceTap(target,router.faceTap);closeMenu(false);
        Ui.toast(this,faceTap()?"ABXY 已改为单次点按，按住不连发":"ABXY 已恢复原布局的触摸方式");
    }
    boolean marked(){return marked;}
    void toggleMarks(){
        if(!front||training||!menu)return;
        marked=!marked;closeMenu(false);
    }
    String status(){
        if(sourceError)return "系统拒绝了部分输入配置，可改用悬浮接收";
        if(lastButton<0)return rawKey.isEmpty()?"按下手柄键，小球会短暂显示键名":rawKey;
        String message=lastResult==DISABLED?"未启用":lastResult==FAILED?"触控中断":
                lastResult==DONE?"系统已派发":"已接收";
        return Layout.NAMES[lastButton]+" · "+(systemKey?"系统":"窗口")+" · "+message+lastPoint;
    }
    private void pressResult(int serial,boolean ok){
        if(serial!=sequence||lastButton<0||lastResult!=PENDING)return;
        lastResult=ok?DONE:FAILED;
        if(active()&&!training)overlay.feedback(lastButton,lastResult);
    }
    void changeMode(){
        if(!front || training || target==null)return;
        windowMode=!usingWindow();
        direct=false;extraFacePath=false;prefs.chooseReceiver(target,windowMode);
        closeMenu(false);
        Ui.toast(this,windowMode?"已切换至悬浮接收":"已切换至系统接收");
    }
    void controllerFocus(boolean focused){
        session.removeCallbacks(refocus);
        if(!focused && active() && usingWindow() && !training){
            resetInputs();
            if(lastRefocus==0||SystemClock.uptimeMillis()-lastRefocus>3500)
                session.postDelayed(refocus,460);
        }
    }
    private void recoverWindowFocus(){
        if(!active()||!usingWindow()||training||overlay.hasControllerFocus())return;
        if(locks.isKeyguardLocked()){stopSession();return;}
        lastRefocus=SystemClock.uptimeMillis();
        resetInputs();showHandle();
    }
    void reconnectInput(){
        if(!front||training||!menu||router==null)return;
        if(locks.isKeyguardLocked()){stopSession();return;}
        // Opening the menu already unsubscribed from keys and axes. Restore
        // both from the saved mode after clearing any partially held keys.
        resetInputs();sourceError=false;paused=false;
        // Keep a working stick and shoulders on the window. Only the four
        // face buttons may use the second path, and only for this session.
        extraFacePath=direct;
        session.removeCallbacks(settle);faceSeen=false;windowChanged=false;
        sequence++;lastButton=-1;lastResult=0;lastPoint="";
        rawKey="已恢复输入，请按 A 或 LB 测试";
        closeMenu(false);configure(true);
        if(front)Ui.toast(this,sourceError?"系统未接受输入设置，请改用悬浮接收":
                extraFacePath?"本局已为 ABXY 增加系统接收，其他键不变":"已重新申请手柄输入，布局不变");
    }
    boolean fromWindow(KeyEvent e){return usingWindow() && key(e,false);}
    boolean fromWindow(MotionEvent e){
        if(!usingWindow() || !active() || !Controllers.axes(e))return false;
        axes(e);return true;
    }
    @Override protected boolean onKeyEvent(KeyEvent e){
        if(training||!active())return false;
        if(direct){
            if(!extraFacePath||!Controllers.controllerEvent(e))return false;
            int face=bindings.resolve(e);
            if(face<Layout.A||face>Layout.Y)return false;
        }
        return key(e,true);
    }
    private boolean key(KeyEvent e,boolean system){
        if(!active() || !Controllers.controllerEvent(e))return false;
        if(testing)return true;
        boolean burst=e.getAction()==KeyEvent.ACTION_MULTIPLE;
        boolean down=(e.getAction()==KeyEvent.ACTION_DOWN||burst)&&!e.isCanceled();
        if(!training && (down||bindings.hasReleases()||verifiedFaces!=0))ensureSize();
        if(!active())return false;
        int i=bindings.resolve(e);
        if(i<0){
            if(down&&!training){
                sequence++;lastButton=-1;lastResult=0;rawKey="未识别 · "+Controllers.codes(e);
                overlay.feedback(-2,DISABLED);
            }
            return false;
        }
        boolean mapped=router.maps(i);
        boolean held=router.state.physicalKey(i);
        // A second path may deliver the previous press's UP after a new
        // DOWN. It cannot belong to the press that started after its timestamp.
        if(!down&&held && e.getEventTime()>0 && e.getEventTime()<heldSince[i])return mapped;
        if(!training && i>=Layout.A && i<=Layout.Y && e.getAction()==KeyEvent.ACTION_UP){
            int n=i-Layout.A;
            long boundary=lastRelease[n];
            lastRelease[n]=Math.max(boundary,e.getEventTime());
            if(held && !e.isCanceled() && e.getDeviceId()==heldDevice[i] && heldSince[i]==e.getDownTime()
                    && bindings.learnedRelease(e,i,true))verifiedFaces|=1<<n;
            if(!held && !e.isCanceled() && e.getDownTime()>boundary &&
                    e.getEventTime()>=e.getDownTime()){
                boolean verified=(verifiedFaces&(1<<n))!=0 && e.getEventTime()>e.getDownTime()
                        && SystemClock.uptimeMillis()-e.getEventTime()<=500;
                if(bindings.learnedRelease(e,i,verified)){
                    down=true;burst=true;
                }else if(router.layout.wide){
                    sequence++;lastButton=-1;lastResult=0;
                    rawKey="只收到 "+Layout.NAMES[i]+" 松开 · "+Controllers.codes(e);
                    overlay.feedback(-2,DISABLED);
                }
            }
        }
        // A single physical event may be offered by both the system filter
        // and the window. Dispatch only on a change of digital state.
        if(held==down){
            if(!down || burst || e.getDownTime()<=heldSince[i])return mapped;
            // A lost UP must not leave the next real press stuck. Calls from
            // pre-IME, regular dispatch and the filter have the same down time.
            router.state.key(i,false);router.update();
        }
        if(locks.isKeyguardLocked()){stopSession();return false;}
        if(down&&!training){
            if(i>=Layout.A&&i<=Layout.Y){
                faceCounts[i-Layout.A]++;faceSeen=true;session.removeCallbacks(settle);
            }
            signal(router.destination(i),mapped,system);
        }
        if(!mapped)return false;
        heldSince[i]=down?e.getDownTime():0;
        heldDevice[i]=down?e.getDeviceId():-1;
        lastDevice=e.getDeviceId();
        router.state.key(i,down);
        update();engine.tagNextPress(0);
        if(burst&&down){router.state.key(i,false);heldSince[i]=0;update();}
        return true;
    }
    private void signal(int i,boolean mapped,boolean system){
        if(i<Layout.A || i>Layout.SELECT)return;
        sequence++;systemKey=system;lastButton=i;
        lastResult=mapped?PENDING:DISABLED;
        Layout p=router.layout;
        lastPoint=mapped?"  "+Math.round(p.x[i]*router.width)+", "+Math.round(p.y[i]*router.height):"";
        overlay.feedback(i,lastResult);
        if(mapped)engine.tagNextPress(sequence);
    }
    @Override public void onMotionEvent(MotionEvent event){
        if(!usingWindow())axes(event);
    }
    private void axes(MotionEvent event){
        if(!active()||testing||!Controllers.axes(event))return;
        if(!training && SystemClock.uptimeMillis()-lastSizeCheck>=160)ensureSize();
        if(!active())return;
        lastDevice=event.getDeviceId();
        int before=router.state.bits();
        Controllers.read(event,router.state,router.layout.swapAxes);
        if(router.hatFaces){
            int justPressed=router.state.bits()&~before;
            for(int i=Layout.UP;i<=Layout.RIGHT;i++)if((justPressed&(1<<i))!=0){
                signal(router.destination(i),router.maps(i),!usingWindow());break;
            }
        }
        update();engine.tagNextPress(0);
    }
    private void update(){
        router.update();
        if(router.movingCamera())scheduleCamera();
    }
    private void scheduleCamera(){
        if(!cameraPending){cameraPending=true;session.postDelayed(camera,16);}
    }
    void showMenu(){
        if(!front||training)return;
        ensureSize();
        if(!front)return;
        session.removeCallbacks(verifyHandle);session.removeCallbacks(refocus);session.removeCallbacks(settle);
        menu=true;resetInputs();configure();
        overlay.menu(paused);
    }
    void closeMenu(boolean toggle){
        if(!front||training)return;
        menu=false;
        if(toggle)paused=!paused;
        showHandle();
    }
    void edit(){
        if(!front || training||router==null)return;
        ensureSize();
        if(!front||router==null)return;
        menu=true;resetInputs();configure();
        overlay.editor(new Layout(router.layout));
    }
    void endEditor(Layout edited){
        if(!front||training||target==null)return;
        if(edited!=null)prefs.save(target,edited);
        menu=false;rebuild();
        showHandle();
        if(edited!=null)Ui.toast(this,edited.wide?"横屏布局已保存":"竖屏布局已保存");
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        screenChanged();
    }
    @Override public void onDisplayAdded(int id){}
    @Override public void onDisplayRemoved(int id){if(id==Display.DEFAULT_DISPLAY && front)stopSession();}
    @Override public void onDisplayChanged(int id){if(id==Display.DEFAULT_DISPLAY)screenChanged();}
    private void screenChanged(){
        if(!front)return;
        session.removeCallbacks(rotation);session.post(rotation);
        session.postDelayed(rotation,180);session.postDelayed(rotation,650);
    }
    private void ensureSize(){
        if(!front||router==null||training)return;
        lastSizeCheck=SystemClock.uptimeMillis();
        Rect r=overlay.bounds();
        if(!r.isEmpty() && (r.width()!=router.width || r.height()!=router.height))resizeTo(r);
    }
    private void resize(){
        if(!front||router==null)return;
        Rect r=overlay.bounds();
        if(r.width()==router.width && r.height()==router.height){ensureSoon();return;}
        if(!r.isEmpty())resizeTo(r);
    }
    private void resizeTo(Rect r){
        if(router!=null&&router.layout.wide!=(r.width()>=r.height()))faceSeen=false;
        if(menu)Ui.toast(this,"屏幕方向已变化，请重新编辑当前布局");
        menu=false;endDemo(false);rebuild(r);
        if(!training){showHandle();scheduleSettle();}else configure();
    }
    void demo(PracticeActivity a){
        if(a!=trainer||!active()||!training||testing||!a.hasWindowFocus())return;
        resetInputs();testing=true;a.beginCheck();
        // Fixed local test pattern, guarded by the practice activity's focus.
        testStep(180,()->router.state.axes(.86f,0,0,0,0,0,0,0));
        testStep(380,()->router.state.axes(.2f,-.98f,-.94f,.1f,0,0,0,0));
        testStep(570,()->router.state.key(Layout.A,true));
        testStep(840,()->router.state.key(Layout.A,false));
        testStep(980,()->router.state.axes(-.9f,.13f,0,0,0,0,0,0));
        testStep(1170,()->router.state.clear());
        demo.postDelayed(()->endDemo(true),1560);
    }
    private void testStep(long delay,Runnable action){
        demo.postDelayed(()->{
            if(!testing||!training||!active()||trainer==null||!trainer.hasWindowFocus()){endDemo(false);return;}
            action.run();update();
        },delay);
    }
    private void endDemo(boolean completed){
        demo.removeCallbacksAndMessages(null);
        if(!testing)return;
        testing=false;resetInputs();
        if(trainer!=null)trainer.endCheck(completed);
    }
    @Override public void onInputDeviceRemoved(int id){if(id==lastDevice)resetInputs();}
    @Override public void onInputDeviceAdded(int id){}
    @Override public void onInputDeviceChanged(int id){if(id==lastDevice && !Controllers.pad(devices.getInputDevice(id)))resetInputs();}
    @Override public void onInterrupt(){
        if(!connected)return;
        if(training||locks.isKeyguardLocked()){stopSession();return;}
        if(!front||target==null||paused)return;
        paused=true;menu=false;resetInputs();sequence++;lastButton=-1;lastResult=0;
        rawKey="接收中断，点「恢复输入」继续";
        showHandle();
    }
    private void detach(){
        if(!connected)return;
        stopSession();connected=false;
        if(instance==this)instance=null;
        devices.unregisterInputDeviceListener(this);
        screens.unregisterDisplayListener(this);
        unregisterReceiver(screen);
        main.removeCallbacksAndMessages(null);
    }
    @Override public boolean onUnbind(Intent i){detach();return super.onUnbind(i);}
    @Override public void onDestroy(){detach();super.onDestroy();}
}
