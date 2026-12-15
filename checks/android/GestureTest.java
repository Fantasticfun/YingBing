package app.yingbing.pad;

import android.view.*;
import android.os.Looper;
import android.os.SystemClock;
import android.accessibilityservice.*;
import android.accessibilityservice.GestureDescription.MotionEventGenerator;
import com.android.server.accessibility.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAccessibilityService;
import org.robolectric.shadows.ShadowAccessibilityService.GestureDispatch;
import org.robolectric.android.controller.ServiceController;
import static org.robolectric.Shadows.shadowOf;
import static app.yingbing.pad.Layout.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35,36},qualifiers="zh-rCN-w800dp-h400dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GestureTest {
    private ServiceController<PadService> control;
    private PadService service;
    private ShadowAccessibilityService shadow;
    private Router pad;
    private MotionEventInjector framework;
    private PracticeActivity activity;
    private int next,cancelled,peak,active,ups,touches,moves;
    private final List<String> trace=new ArrayList<>();
    private final List<String> starts=new ArrayList<>();
    private final Set<Integer> fingers=new HashSet<>();
    private final IAccessibilityServiceClient client=new IAccessibilityServiceClient.Default(){
        @Override public void onPerformGestureResult(int n,boolean success) {
            GestureDispatch g=shadow.getGesturesDispatched().get(n);
            if(success)g.callback().onCompleted(g.description());
            else g.callback().onCancelled(g.description());
        }
    };
    @Before public void before() throws Exception {
        control=Robolectric.buildService(PadService.class).create();service=control.get();
        shadow=shadowOf((AccessibilityService)service);shadow.setCanDispatchGestures(true);
        var ctor=AccessibilityTraceManager.class.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        Object[] args=new Object[ctor.getParameterCount()];
        Arrays.fill(args,null);
        var tm=(AccessibilityTraceManager)ctor.newInstance(args);
        framework=new MotionEventInjector(Looper.getMainLooper(),tm);
        framework.setNext(new BaseEventStreamTransformation(){
            @Override public void onMotionEvent(MotionEvent event,MotionEvent raw,int flags){
                int count=event.getPointerCount(),action=event.getActionMasked();
                StringBuilder sb=new StringBuilder(MotionEvent.actionToString(event.getAction()));
                for(int i=0;i<count;i++)sb.append("  #").append(event.getPointerId(i)).append(" ")
                    .append(Math.round(event.getX(i))).append(",").append(Math.round(event.getY(i)));
                trace.add(sb.toString());
                if(activity!=null)activity.dispatchTouchEvent(event);
                assertEquals(count,java.util.stream.IntStream.range(0,count).map(event::getPointerId).distinct().count());
                assertTrue(event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN));
                if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN) {
                    assertTrue(event.getActionIndex()<count);
                    int n=event.getActionIndex();
                    starts.add(Math.round(event.getX(n))+","+Math.round(event.getY(n)));
                    assertTrue(fingers.add(event.getPointerId(event.getActionIndex())));touches++;
                }
                assertEquals(count,fingers.size());
                for (int i=0;i<count;i++)assertTrue(fingers.contains(event.getPointerId(i)));
                if(action==MotionEvent.ACTION_MOVE)moves++;
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
                    assertTrue(fingers.remove(event.getPointerId(event.getActionIndex())));ups++;
                }
                if(action==MotionEvent.ACTION_CANCEL){fingers.clear();cancelled++;}
                active=fingers.size();peak=Math.max(peak,count);
            }
        });
        pad=new Router(new Layout(true),1600,800,new TouchEngine(service,()->cancelled++));
    }
    @After public void after(){if(framework!=null)framework.onDestroy();control.destroy();}
    private void waitFor(long ms){
        var loop=shadowOf(Looper.getMainLooper());
        for(int t=0;t<=ms;t++){
            loop.idle();
            while(next<shadow.getGesturesDispatched().size()){
                GestureDispatch g=shadow.getGesturesDispatched().get(next);
                var steps=MotionEventGenerator.getGestureStepsFromGestureDescription(g.description(),16);
                if(android.os.Build.VERSION.SDK_INT<36) framework.injectEvents(steps,client,next++,0);
                else {
                    try {
                        MotionEventInjector.class.getMethod("injectEvents",List.class,IAccessibilityServiceClient.class,int.class,int.class,boolean.class)
                            .invoke(framework,steps,client,next++,0,false);
                    } catch(Exception ex){throw new AssertionError(ex);}
                }
                loop.idle();
            }
            if(t<ms)loop.idleFor(1,TimeUnit.MILLISECONDS);
        }
    }
    private void axes(float x,float y,float z,float rz){
        pad.state.axes(x,y,z,rz,0,0,0,0);pad.update();waitFor(48);
    }
    private void key(int key,boolean on){pad.state.key(key,on);pad.update();waitFor(48);}
    @Test public void windowStickWithFourKeysArrivingViaSystem(){
        UiTest.installGame(service);new Prefs(service).windowMode(UiTest.P,true);
        service.onServiceConnected();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));
        waitFor(20);View handle=UiTest.overlay(service);
        assertTrue(handle.dispatchGenericMotionEvent(UiTest.motion(.7f,-.2f,0,0)));waitFor(48);
        assertEquals(1,active);
        for(int code:new int[]{KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_BUTTON_B}){
            assertTrue("physical button "+code+" stalled at system callback in window mode",
                    service.onKeyEvent(UiTest.padEvent(KeyEvent.ACTION_DOWN,code)));
            waitFor(40);assertEquals(2,active);
            assertTrue(service.onKeyEvent(UiTest.padEvent(KeyEvent.ACTION_UP,code)));waitFor(90);
            assertEquals(1,active);
        }
        assertTrue(handle.dispatchGenericMotionEvent(UiTest.motion(0,0,0,0)));
        waitFor(80);assertEquals(0,active);assertEquals(5,touches);assertEquals(touches,ups);assertEquals(0,cancelled);
    }
    @Test public void briefPressIsVisibleForAtLeastTwoFrames(){
        pad.state.key(A,true);pad.update();waitFor(1);
        pad.state.key(A,false);pad.update();waitFor(34);
        assertEquals("brief tap released before two 60 Hz frames",1,active);
        waitFor(100);assertEquals(0,active);assertEquals(1,touches);assertEquals(1,ups);
    }
    private View setupUltra(boolean window,boolean tap){
        UiTest.installGame(service);Prefs pref=new Prefs(service);
        pref.windowMode(UiTest.P,window);pref.faceTap(UiTest.P,tap);
        Layout saved=new Layout(true);
        saved.place(A,.903f,.815f);saved.place(B,.951f,.583f);
        saved.place(X,.808f,.742f);saved.place(Y,.847f,.495f);pref.save(UiTest.P,saved);
        service.onServiceConnected();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));
        waitFor(60);assertEquals(saved.encode(),service.activeLayout().encode());return UiTest.overlay(service);
    }
    private void assertPoint(int key){
        Layout l=service.activeLayout();
        assertEquals(Math.round(2800*l.x[key])+","+Math.round(1272*l.y[key]),starts.get(starts.size()-1));
    }
    static final String PHONE="zh-rCN-w318dp-h700dp-port-xxxhdpi";
    private static KeyEvent pad(int action,int code,int scan,int repeat){
        return new KeyEvent(100,150,action,code,repeat,0,8,scan,0,InputDevice.SOURCE_GAMEPAD);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void fallbackScanKeysReachSameTouchAsStandard(){
        View icon=setupUltra(true,false);
        int[] scans={304,305,307,308};
        int[] codes={KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_UNKNOWN,KeyEvent.KEYCODE_UNKNOWN};
        for(int k=0;k<4;k++){
            assertTrue("lost game button scan "+scans[k],icon.dispatchKeyEvent(pad(0,codes[k],scans[k],0)));
            waitFor(65);assertPoint(A+k);assertTrue(service.status(),service.status().startsWith(NAMES[A+k]));
            assertTrue(icon.dispatchKeyEvent(pad(1,codes[k],scans[k],0)));waitFor(45);
            assertSame("B must not open the window menu",icon,UiTest.overlay(service));
        }
        assertEquals(4,touches);assertEquals(4,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void numberedControlsAndGamepadLetterAliases(){
        setupUltra(false,true);
        int[] codes={KeyEvent.KEYCODE_BUTTON_1,KeyEvent.KEYCODE_BUTTON_2,KeyEvent.KEYCODE_BUTTON_3,KeyEvent.KEYCODE_BUTTON_4,
                     KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_B,KeyEvent.KEYCODE_X,KeyEvent.KEYCODE_Y};
        int n=0;
        for(int code:codes){
            assertTrue("unrecognized alias "+code,service.onKeyEvent(pad(0,code,0,0)));
            waitFor(80);assertPoint(A+n%4);
            assertTrue(service.onKeyEvent(pad(1,code,0,0)));waitFor(32);n++;
        }
        assertEquals(8,touches);assertEquals(touches,ups);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void nonzeroFirstRepeatIsOnePressNotTurbo(){
        setupUltra(true,false);
        for(int r=1;r<7;r++){assertTrue(service.onKeyEvent(pad(0,96,304,r)));waitFor(12);}
        assertEquals(1,touches);assertEquals(1,active);
        assertTrue(service.onKeyEvent(pad(1,96,304,0)));waitFor(30);
        assertEquals(1,ups);assertEquals(0,active);
    }
    private void changeScreen(String qualifiers){
        RuntimeEnvironment.setQualifiers(qualifiers);
        org.robolectric.shadows.ShadowDisplayManager.changeDisplay(Display.DEFAULT_DISPLAY,qualifiers);
        var wm=service.getSystemService(WindowManager.class);
        android.graphics.Point xy=new android.graphics.Point();
        wm.getDefaultDisplay().getRealSize(xy);
        System.out.println("After rotate  "+wm.getCurrentWindowMetrics().getBounds()+"  "+wm.getMaximumWindowMetrics().getBounds()+"  "+xy);
    }
    @Test @Config(qualifiers=PHONE) public void firstKeyAfterLateLandscapeMustUseNewProfile(){
        UiTest.installGame(service);Prefs pref=new Prefs(service);
        pref.windowMode(UiTest.P,false);
        Layout wide=new Layout(true),tall=new Layout(false);
        wide.place(A,.891f,.632f);tall.place(A,.228f,.430f);
        pref.save(UiTest.P,wide);pref.save(UiTest.P,tall);
        service.onServiceConnected();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));
        waitFor(600);assertFalse(service.activeLayout().wide);
        changeScreen(UiTest.ULTRA);
        assertTrue(service.onKeyEvent(UiTest.padEvent(0,KeyEvent.KEYCODE_BUTTON_A)));waitFor(80);
        assertEquals(Arrays.asList(Math.round(.891f*2800)+","+Math.round(.632f*1272)),starts);
        assertTrue(service.activeLayout().wide);
        assertTrue(service.onKeyEvent(UiTest.padEvent(1,KeyEvent.KEYCODE_BUTTON_A)));waitFor(80);
        assertEquals(0,active);assertEquals(1,ups);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void sameGameReversesOrientationWhileMapActive(){
        setupUltra(true,false);waitFor(700);
        changeScreen(PHONE);
        service.onConfigurationChanged(service.getResources().getConfiguration());
        assertTrue(UiTest.overlay(service).dispatchKeyEvent(UiTest.padEvent(0,KeyEvent.KEYCODE_BUTTON_Y)));
        waitFor(150);
        Layout tall=new Layout(false);
        assertEquals(Arrays.asList(Math.round(tall.x[Y]*1272)+","+Math.round(tall.y[Y]*2800)),starts);
        assertFalse(service.activeLayout().wide);
        UiTest.overlay(service).dispatchKeyEvent(UiTest.padEvent(1,KeyEvent.KEYCODE_BUTTON_Y));
        waitFor(100);assertEquals(0,active);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void systemModeSavedPositionsAndSingleShot() throws Exception{
        View icon=setupUltra(false,true);assertFalse(icon.isFocusable());
        for(int id=A;id<=Y;id++){
            int code=KeyEvent.KEYCODE_BUTTON_A+new int[]{0,1,3,4}[id-A];
            int before=next;
            assertTrue(service.onKeyEvent(UiTest.padEvent(KeyEvent.ACTION_DOWN,code)));
            waitFor(40);assertPoint(id);assertEquals(1,active);
            waitFor(120);assertEquals(0,active);
            assertTrue(service.onKeyEvent(UiTest.padEvent(KeyEvent.ACTION_UP,code)));
            waitFor(15);
            assertEquals(1,next-before);
            assertTrue(service.status(),service.status().contains("系统已派发"));
            assertTrue(service.status().startsWith(NAMES[id]+" · 系统"));
        }
        assertEquals(4,touches);assertEquals(4,ups);assertEquals(0,cancelled);
        icon.performClick();waitFor(30);SmokeTest.saveView(UiTest.overlay(service),"system-result");
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void preImeAndSystemDeduplicateWithLeftStick(){
        View icon=setupUltra(true,false);
        assertTrue(icon.dispatchGenericMotionEvent(UiTest.motion(.83f,0,0,0)));waitFor(50);
        for(int j=0;j<16;j++){
            int code=new int[]{96,97,99,100}[j%4];
            KeyEvent down=UiTest.padEvent(KeyEvent.ACTION_DOWN,code);
            assertTrue(icon.dispatchKeyEventPreIme(down));assertTrue(icon.dispatchKeyEvent(down));
            assertTrue(service.onKeyEvent(down));waitFor(48);
            assertPoint(A+j%4);assertEquals(2,active);assertEquals(2+j,touches);
            KeyEvent up=UiTest.padEvent(KeyEvent.ACTION_UP,code);
            assertTrue(service.onKeyEvent(up));assertTrue(icon.dispatchKeyEvent(up));waitFor(65);
            assertEquals(1,active);assertTrue(service.status().contains("窗口 · 系统已派发"));
        }
        assertTrue(icon.dispatchGenericMotionEvent(UiTest.motion(0,0,0,0)));waitFor(80);
        assertEquals(17,ups);assertEquals(0,cancelled);assertEquals(0,active);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void insetGameEditorSavesActualTouchPixel(){
        setupUltra(true,false);service.showMenu();service.edit();waitFor(40);
        Editor editor=(Editor)UiTest.overlay(service);View board=editor.getChildAt(0);
        // Manufacture a real view offset as well as a smaller local rectangle.
        board.layout(88,27,2712,1221);int[] origin=new int[2];board.getLocationOnScreen(origin);
        assertEquals(88,origin[0]);assertEquals(27,origin[1]);
        Layout prior=service.activeLayout();
        final int x=2441,y=728;
        UiTest.touch(board,0,prior.x[X]*2800-origin[0],prior.y[X]*1272-origin[1]);
        UiTest.touch(board,2,x-origin[0],y-origin[1]);UiTest.touch(board,1,x-origin[0],y-origin[1]);
        assertTrue(SmokeTest.search(editor,"保存").performClick());waitFor(55);
        assertTrue(UiTest.overlay(service).dispatchKeyEvent(UiTest.padEvent(0,KeyEvent.KEYCODE_BUTTON_X)));
        waitFor(80);assertEquals(Arrays.asList(x+","+y),starts);
        assertTrue(UiTest.overlay(service).dispatchKeyEvent(UiTest.padEvent(1,KeyEvent.KEYCODE_BUTTON_X)));
        waitFor(65);assertEquals(0,active);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void oneShotCombinationsWithStick(){
        View icon=setupUltra(true,true);
        assertTrue(icon.dispatchGenericMotionEvent(UiTest.motion(.8f,.2f,0,0)));
        waitFor(45);
        int[] keys={96,97,99,100};
        for(int i=0;i<20;i++){
            int key=keys[i%4];assertTrue(icon.dispatchKeyEvent(UiTest.padEvent(0,key)));
            waitFor(3);assertTrue(icon.dispatchKeyEvent(UiTest.padEvent(1,key)));
            waitFor(12);assertEquals(2,active);assertPoint(A+i%4);
            assertTrue(icon.dispatchGenericMotionEvent(UiTest.motion(.5f,(i%2-.5f),0,0)));
            waitFor(90);assertEquals(1,active);
        }
        assertTrue(icon.dispatchGenericMotionEvent(UiTest.motion(0,0,0,0)));waitFor(60);
        assertEquals(21,touches);assertEquals(touches,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void rejectedPressAndInactiveKeyAreDistinct(){
        setupUltra(false,false);shadow.setCanDispatchGestures(false);
        assertTrue(service.onKeyEvent(UiTest.padEvent(0,96)));waitFor(80);
        assertTrue(service.status(),service.status().contains("触控中断"));
        assertEquals(0,touches);
        service.activeLayout().active[B]=false;
        assertFalse(service.onKeyEvent(UiTest.padEvent(0,97)));assertTrue(service.status().contains("未启用"));
        shadow.setCanDispatchGestures(true);assertTrue(service.onKeyEvent(UiTest.padEvent(0,99)));
        waitFor(80);assertTrue(service.onKeyEvent(UiTest.padEvent(1,99)));waitFor(90);
        assertTrue(service.status(),service.status().contains("系统已派发"));
        assertEquals(1,touches);assertEquals(1,ups);
    }
    private KeyPanel controls() {
        UiTest.overlay(service).performClick();waitFor(30);
        View menu=UiTest.overlay(service);
        assertTrue(SmokeTest.search(menu,"横屏按键识别").performClick());waitFor(50);
        assertTrue(UiTest.overlay(service) instanceof KeyPanel);
        return (KeyPanel)UiTest.overlay(service);
    }
    private void sample(KeyPanel panel,int code,int scan){
        assertTrue(panel.dispatchKeyEventPreIme(pad(0,code,scan,0)));
        assertTrue(panel.dispatchKeyEvent(pad(0,code,scan,0)));
        assertTrue(panel.dispatchKeyEvent(pad(1,code,scan,0)));
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void bindFourControlsInGameAndResume() throws Exception{
        setupUltra(false,false);
        Layout original=new Layout(service.activeLayout());
        KeyPanel panel=controls();
        assertTrue(panel.isFocusable());
        SmokeTest.saveView(panel,"learn-empty");
        sample(panel,KeyEvent.KEYCODE_BUTTON_L1,310);
        assertTrue(SmokeTest.search(panel,"开始识别").performClick());
        sample(panel,192,721);sample(panel,192,721);
        assertFalse(SmokeTest.search(panel,"保存").isEnabled());
        sample(panel,193,722);sample(panel,194,723);sample(panel,195,724);
        assertTrue(SmokeTest.search(panel,"保存").isEnabled());
        android.widget.CheckBox direct=(android.widget.CheckBox)SmokeTest.search(panel,"横屏窗口直收");
        assertFalse(direct.isChecked());direct.performClick();assertTrue(direct.isChecked());
        waitFor(120);direct.jumpDrawablesToCurrentState();SmokeTest.saveView(panel,"learn-finished");
        assertEquals(0,next);assertEquals(0,touches);
        assertTrue(SmokeTest.search(panel,"保存").performClick());waitFor(140);
        assertTrue(service.direct());assertTrue(service.usingWindow());
        assertEquals(original.encode(),service.activeLayout().encode());
        assertFalse(service.onKeyEvent(pad(0,192,721,0)));
        for(int i=0;i<4;i++){
            View icon=UiTest.overlay(service);assertTrue(icon.isFocusable());
            assertTrue(icon.dispatchKeyEvent(pad(0,192+i,721+i,0)));waitFor(70);
            assertPoint(A+i);assertTrue(service.status(),service.status().startsWith(NAMES[A+i]+" · 窗口"));
            assertTrue(icon.dispatchKeyEvent(pad(1,192+i,721+i,0)));waitFor(45);
        }
        assertEquals(4,touches);assertEquals(4,ups);assertEquals(0,cancelled);
        service.stopSession();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));waitFor(80);
        assertTrue(service.direct());
        assertTrue(UiTest.overlay(service).dispatchKeyEvent(pad(0,194,723,0)));waitFor(70);assertPoint(X);
        assertTrue(UiTest.overlay(service).dispatchKeyEvent(pad(1,194,723,0)));waitFor(70);
        assertEquals(5,touches);assertEquals(5,ups);
        panel=controls();assertTrue(SmokeTest.search(panel,"恢复默认识别").performClick());
        assertTrue(SmokeTest.search(panel,"保存").performClick());waitFor(60);
        assertFalse(UiTest.overlay(service).dispatchKeyEvent(pad(0,192,721,0)));
        assertTrue(service.status(),service.status().contains("未识别"));
        assertEquals("",new Prefs(service).bindings(UiTest.P));assertEquals(original.encode(),service.activeLayout().encode());
    }
    private KeyEvent release(long start,int code,int scan,int flags){
        return new KeyEvent(start,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,code,0,0,8,scan,flags,InputDevice.SOURCE_GAMEPAD);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void onlyLearnedFreshReleaseProducesOneTap(){
        setupUltra(false,false);
        long start=SystemClock.uptimeMillis();waitFor(8);
        service.onKeyEvent(release(start,96,304,0));waitFor(90);
        assertEquals(0,touches);assertTrue(service.status(),service.status().contains("只收到 A 松开"));
        KeyPanel panel=controls();assertTrue(SmokeTest.search(panel,"开始识别").performClick());
        waitFor(12);start=SystemClock.uptimeMillis();waitFor(30);
        KeyEvent a=release(start,96,304,0);
        assertTrue(panel.dispatchKeyEventPreIme(a));assertTrue(panel.dispatchKeyEvent(a));
        assertNotNull(SmokeTest.search(panel,"A  96/304 ↑"));
        sample(panel,97,305);sample(panel,99,307);sample(panel,100,308);
        assertTrue(SmokeTest.search(panel,"保存").isEnabled());
        assertTrue(SmokeTest.search(panel,"保存").performClick());waitFor(60);
        assertTrue(FaceBinding.decode(new Prefs(service).bindings(UiTest.P)).hasReleases());
        assertEquals(0,touches);
        service.onKeyEvent(a);waitFor(20);
        service.onKeyEvent(release(SystemClock.uptimeMillis(),96,304,KeyEvent.FLAG_CANCELED));waitFor(20);
        service.onKeyEvent(release(SystemClock.uptimeMillis(),97,305,0));waitFor(20);
        service.onKeyEvent(release(SystemClock.uptimeMillis(),96,300,0));waitFor(20);
        assertEquals(0,touches);
        start=SystemClock.uptimeMillis();waitFor(15);
        a=release(start,96,304,0);
        assertTrue(service.onKeyEvent(a));assertTrue(service.onKeyEvent(a));waitFor(145);
        assertPoint(A);assertEquals(1,touches);assertEquals(1,ups);
        start=SystemClock.uptimeMillis();
        assertTrue(service.onKeyEvent(new KeyEvent(start,start,0,96,0,0,8,304,0,InputDevice.SOURCE_GAMEPAD)));
        waitFor(110);assertEquals(1,active);
        a=release(start,96,304,0);
        assertTrue(service.onKeyEvent(a));assertTrue(service.onKeyEvent(a));waitFor(115);
        assertEquals(2,touches);assertEquals(2,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void cancelOrStopPreservesPreviousProfile(){
        setupUltra(false,false);String original="port8/97/305/96/304/99/307/100/308";
        new Prefs(service).saveInput(UiTest.P,false,false,original);
        service.stopSession();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));waitFor(40);
        KeyPanel p=controls();
        assertNotNull(SmokeTest.search(p,"重新识别"));
        SmokeTest.search(p,"重新识别").performClick();sample(p,99,307);
        SmokeTest.search(p,"停止识别").performClick();
        assertNotNull(SmokeTest.search(p,"A  97/305"));
        SmokeTest.search(p,"恢复默认识别").performClick();
        SmokeTest.search(p,"十字键代替 ABXY").performClick();
        SmokeTest.search(p,"取消").performClick();waitFor(35);
        assertFalse(service.directions());assertEquals(original,new Prefs(service).bindings(UiTest.P));
        assertTrue(service.onKeyEvent(pad(0,97,305,0)));waitFor(67);assertPoint(A);
        assertTrue(service.onKeyEvent(pad(1,97,305,0)));waitFor(85);assertEquals(1,ups);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void alternateDirectionsPreserveStickAndOriginalSettings(){
        setupUltra(false,false);String saved=service.activeLayout().encode();
        KeyPanel p=controls();
        android.widget.CheckBox hat=(android.widget.CheckBox)SmokeTest.search(p,"十字键代替 ABXY");
        assertFalse(hat.isChecked());hat.performClick();assertTrue(hat.isChecked());
        SmokeTest.search(p,"保存").performClick();waitFor(80);assertTrue(service.directions());
        service.onMotionEvent(UiTest.motion(.74f,0,0,0));waitFor(70);assertEquals(1,active);
        int[] codes={20,22,21,19};
        for(int i=0;i<4;i++){
            assertTrue(service.onKeyEvent(pad(0,codes[i],0,0)));waitFor(75);
            assertPoint(A+i);assertEquals(2,active);
            assertTrue(service.onKeyEvent(pad(1,codes[i],0,0)));waitFor(60);
            assertEquals(1,active);
        }
        service.onMotionEvent(UiTest.motion(0,0,0,0));waitFor(55);
        assertEquals(5,touches);assertEquals(5,ups);
        int[] xs={0,1,-1,0},ys={1,0,0,-1};
        for(int i=0;i<4;i++){
            service.onMotionEvent(UiTest.hat(xs[i],ys[i]));waitFor(78);
            assertPoint(A+i);assertEquals(1,active);
            assertTrue(service.status(),service.status().startsWith(NAMES[A+i]));
            service.onMotionEvent(UiTest.hat(0,0));waitFor(55);assertEquals(0,active);
        }
        assertEquals(9,ups);assertEquals(9,touches);
        assertEquals(0,cancelled);assertEquals(saved,new Prefs(service).layout(UiTest.P,true).encode());
        changeScreen(PHONE);waitFor(900);assertFalse(service.directions());assertFalse(service.direct());
        assertFalse(service.activeLayout().wide);
        service.onMotionEvent(UiTest.hat(0,1));waitFor(80);assertEquals(1,active);
        assertEquals(Math.round(.234f*1272)+","+Math.round(.746f*2800),starts.get(starts.size()-1));
        service.onMotionEvent(UiTest.hat(0,0));waitFor(60);assertEquals(0,active);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void missingKeyUpRecoversOnNextRealPress(){
        setupUltra(false,false);
        assertTrue(service.onKeyEvent(pad(0,96,304,0)));waitFor(65);assertEquals(1,active);
        KeyEvent second=new KeyEvent(450,450,0,96,0,0,8,304,0,InputDevice.SOURCE_GAMEPAD);
        assertTrue(service.onKeyEvent(second));waitFor(80);assertEquals(2,touches);assertEquals(1,active);
        assertTrue(service.onKeyEvent(pad(1,96,304,0)));waitFor(25);
        assertEquals("late UP from first press ended the second press",1,active);
        assertTrue(service.onKeyEvent(timed(450,560,1,96,304,0)));waitFor(80);assertEquals(2,ups);
    }
    private KeyEvent timed(long start,long time,int action,int code,int scan,int repeat){
        return new KeyEvent(start,time,action,code,repeat,0,8,scan,0,InputDevice.SOURCE_GAMEPAD);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void missingUpThenFreshPressStartsWithRepeat(){
        View v=setupUltra(true,false);int count=0;
        for(int k:new int[]{96,97,99,100}){
            long t=SystemClock.uptimeMillis();
            assertTrue(v.dispatchKeyEvent(timed(t,t,0,k,k+208,0)));waitFor(70);
            assertEquals(++count,touches);
            long t2=SystemClock.uptimeMillis();waitFor(70);
            KeyEvent fresh=timed(t2,t2+65,0,k,k+208,1);
            assertTrue(service.onKeyEvent(fresh));assertTrue(v.dispatchKeyEventPreIme(fresh));
            assertTrue(v.dispatchKeyEvent(fresh));waitFor(90);
            assertEquals("missing UP followed by a new sequence must not jam key "+k,++count,touches);
            assertTrue(service.onKeyEvent(timed(t2,t2+155,0,k,k+208,2)));waitFor(15);
            assertEquals(count,touches);
            assertTrue(service.onKeyEvent(timed(t2,t2+170,1,k,k+208,0)));waitFor(80);
            assertEquals(count,ups);
        }
        assertEquals(0,cancelled);assertEquals(0,active);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void sameLearnedKeyDifferentVendorScan(){
        new Prefs(service).saveInput(UiTest.P,false,false,"port8/192/721/193/722/194/723/195/724");
        setupUltra(false,false);
        for(int i=0;i<4;i++){
            assertTrue("known key lost after scan changed",service.onKeyEvent(pad(0,192+i,801+i,0)));
            waitFor(70);assertPoint(A+i);
            assertTrue(service.onKeyEvent(pad(1,192+i,801+i,0)));waitFor(70);
        }
        assertEquals(4,touches);assertEquals(4,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void learnedNormalKeyCanLoseOneDownThenRecover(){
        new Prefs(service).saveInput(UiTest.P,false,false,"port8/96/304/97/305/99/307/100/308");
        setupUltra(false,false);long t=SystemClock.uptimeMillis();
        assertTrue(service.onKeyEvent(timed(t,t,0,96,304,0)));waitFor(84);
        assertTrue(service.onKeyEvent(release(t,96,304,0)));waitFor(90);
        assertEquals(1,touches);
        t=SystemClock.uptimeMillis();waitFor(44);
        KeyEvent orphan=release(t,96,304,0);assertTrue(service.onKeyEvent(orphan));
        assertTrue(service.onKeyEvent(orphan));waitFor(98);
        assertEquals("lost one DOWN for an already calibrated face",2,touches);assertPoint(A);
        assertTrue(service.onKeyEvent(release(SystemClock.uptimeMillis(),96,304,KeyEvent.FLAG_CANCELED)));
        waitFor(80);assertEquals(2,ups);assertEquals(2,touches);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void splashSettleNeverBreaksHeldStickOrSuccessfulPress(){
        UiTest.installGame(service);new Prefs(service).windowMode(UiTest.P,true);
        service.onServiceConnected();service.arm(UiTest.P);service.launchIssued(UiTest.P);
        var splash=UiTest.window(UiTest.P);splash.setClassName(UiTest.P+".Splash");service.onAccessibilityEvent(splash);waitFor(50);
        View receiver=UiTest.overlay(service);assertTrue(receiver.dispatchGenericMotionEvent(UiTest.motion(.71f,0,0,0)));
        waitFor(100);service.onAccessibilityEvent(UiTest.window(UiTest.P));waitFor(1000);
        assertSame(receiver,UiTest.overlay(service));assertEquals(1,active);
        assertTrue(receiver.dispatchKeyEvent(pad(0,96,304,0)));waitFor(80);assertEquals(2,active);
        assertTrue(receiver.dispatchKeyEvent(pad(1,96,304,0)));waitFor(90);
        assertTrue(receiver.dispatchGenericMotionEvent(UiTest.motion(0,0,0,0)));waitFor(1250);
        assertSame(receiver,UiTest.overlay(service));assertEquals(2,touches);assertEquals(2,ups);
        assertEquals(0,cancelled);assertEquals("A 1    B 0    X 0    Y 0",service.faceSummary());
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void recoveryButtonClearsHeldKeysAndKeepsCoordinates() throws Exception{
        View first=setupUltra(true,false);String layout=service.activeLayout().encode();
        KeyEvent down=pad(0,96,304,0);assertTrue(first.dispatchKeyEventPreIme(down));
        assertTrue(first.dispatchKeyEvent(down));assertTrue(service.onKeyEvent(down));waitFor(72);
        assertEquals(1,touches);assertEquals(1,active);assertPoint(A);
        assertTrue(first.performClick());waitFor(75);
        assertEquals(1,ups);View menu=UiTest.overlay(service);assertNotNull(SmokeTest.search(menu,"悬浮接收"));
        assertEquals("A 1    B 0    X 0    Y 0",service.faceSummary());SmokeTest.saveView(menu,"recover");
        assertTrue(SmokeTest.search(menu,"恢复输入").performClick());waitFor(50);
        View current=UiTest.overlay(service);assertNotSame(first,current);assertTrue(current.isFocusable());
        assertTrue(current.dispatchKeyEvent(down));waitFor(70);assertPoint(A);assertEquals(2,touches);
        assertTrue(current.dispatchKeyEvent(pad(1,96,304,0)));waitFor(70);
        assertEquals(layout,service.activeLayout().encode());assertEquals(2,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void abortDoesNotStoreOrInject(){
        setupUltra(true,false);KeyPanel p=controls();SmokeTest.search(p,"开始识别").performClick();
        sample(p,192,711);sample(p,193,712);sample(p,102,310);
        assertFalse(SmokeTest.search(p,"保存").isEnabled());
        SmokeTest.search(p,"横屏窗口直收").performClick();SmokeTest.search(p,"取消").performClick();waitFor(80);
        assertEquals(0,touches);assertFalse(service.direct());assertTrue(service.usingWindow());
        assertEquals("",new Prefs(service).bindings(UiTest.P));
        p=controls();SmokeTest.search(p,"开始识别").performClick();sample(p,192,711);
        service.onAccessibilityEvent(UiTest.window("other.app"));
        assertNull(UiTest.overlay(service));waitFor(120);assertEquals(0,next);
        assertEquals("",new Prefs(service).bindings(UiTest.P));
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void directRecoveryAddsOnlyFourKeysForOneSession() throws Exception{
        Prefs prefs=new Prefs(service);
        prefs.saveInput(UiTest.P,true,false,"port8/192/721/193/722/194/723/195/724");
        View old=setupUltra(false,false);String saved=service.activeLayout().encode();
        assertTrue(service.direct());assertFalse(service.onKeyEvent(pad(0,192,721,0)));
        old.performClick();waitFor(45);assertTrue(SmokeTest.search(UiTest.overlay(service),"恢复输入").performClick());
        waitFor(75);View v=UiTest.overlay(service);assertTrue(v.isFocusable());
        assertEquals("四键双收",service.modeName());
        assertFalse(service.onKeyEvent(pad(0,102,310,0)));
        assertFalse(service.onKeyEvent(new KeyEvent(0,KeyEvent.KEYCODE_BACK)));
        assertTrue(v.dispatchGenericMotionEvent(UiTest.motion(.68f,0,0,0)));waitFor(60);assertEquals(1,active);
        for(int i=0;i<4;i++){
            long start=SystemClock.uptimeMillis();
            KeyEvent down=timed(start,start,0,192+i,721+i,0);
            assertTrue(service.onKeyEvent(down));assertTrue(v.dispatchKeyEventPreIme(down));assertTrue(v.dispatchKeyEvent(down));
            waitFor(70);assertEquals(i+2,touches);assertPoint(A+i);assertEquals(2,active);
            KeyEvent up=release(start,192+i,721+i,0);
            assertTrue(v.dispatchKeyEvent(up));assertTrue(service.onKeyEvent(up));waitFor(70);assertEquals(1,active);
        }
        assertTrue(v.dispatchGenericMotionEvent(UiTest.motion(0,0,0,0)));waitFor(65);
        assertTrue(v.dispatchKeyEvent(pad(0,102,310,0)));waitFor(68);assertPoint(LB);
        assertTrue(v.dispatchKeyEvent(pad(1,102,310,0)));waitFor(60);
        assertEquals(6,touches);assertEquals(6,ups);assertEquals(0,cancelled);
        assertEquals("A 1    B 1    X 1    Y 1",service.faceSummary());
        v.performClick();waitFor(40);SmokeTest.saveView(UiTest.overlay(service),"dual");
        assertEquals(saved,prefs.layout(UiTest.P,true).encode());assertTrue(prefs.direct(UiTest.P));
        service.stopSession();service.arm(UiTest.P);service.onAccessibilityEvent(UiTest.window(UiTest.P));waitFor(70);
        assertEquals("横屏直收",service.modeName());assertFalse(service.onKeyEvent(pad(0,192,721,0)));
        assertEquals("A 0    B 0    X 0    Y 0",service.faceSummary());
    }
    @Test @Config(qualifiers=UiTest.ULTRA) public void twentyFourStartsNoCarryOver(){
        UiTest.installGame(service);Prefs p=new Prefs(service);Layout saved=new Layout(true);
        saved.place(X,.82f,.57f);p.save(UiTest.P,saved);service.onServiceConnected();
        int expected=0;String pkg=UiTest.P;
        for(int n=0;n<24;n++){
            boolean window=(n&1)!=0;
            p.chooseReceiver(pkg,window);
            service.prepareLaunch(pkg);
            service.onAccessibilityEvent(UiTest.window(pkg)); // stale event from a previous start
            assertNull(UiTest.overlay(service));assertTrue(service.awaiting(pkg));
            assertFalse(service.onKeyEvent(pad(0,96,304,0)));
            service.launchIssued(pkg);
            if(n%3==0){
                var splash=UiTest.window(pkg);splash.setClassName(pkg+".Splash");service.onAccessibilityEvent(splash);
            }else if(n%3==1){
                var focus=android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
                focus.setPackageName(pkg);service.onAccessibilityEvent(focus);
            }
            service.onAccessibilityEvent(UiTest.window(pkg));
            if(n%4==0){
                service.onAccessibilityEvent(UiTest.window("com.android.systemui"));
                service.onAccessibilityEvent(UiTest.window("com.android.systemui"));
                service.onAccessibilityEvent(UiTest.window(pkg));
            }
            shadowOf(Looper.getMainLooper()).idleFor(970,TimeUnit.MILLISECONDS);
            View icon=UiTest.overlay(service);assertNotNull("empty overlay on launch "+n,icon);
            assertTrue(icon.isAttachedToWindow());assertEquals(window,icon.isFocusable());
            assertEquals("A 0    B 0    X 0    Y 0",service.faceSummary());
            int[] codes={96,97,99,100};
            for(int i=0;i<4;i++){
                long t=SystemClock.uptimeMillis();KeyEvent down=timed(t,t,0,codes[i],codes[i]+208,0);
                assertTrue(window?icon.dispatchKeyEvent(down):service.onKeyEvent(down));
                waitFor(63);assertPoint(A+i);assertEquals(++expected,touches);
                KeyEvent up=release(t,codes[i],codes[i]+208,0);assertTrue(window?icon.dispatchKeyEvent(up):service.onKeyEvent(up));
                waitFor(35);assertEquals(0,active);assertEquals(expected,ups);
            }
            assertEquals("A 1    B 1    X 1    Y 1",service.faceSummary());
            assertEquals(saved.encode(),service.activeLayout().encode());
            if(n%2==0)service.onAccessibilityEvent(UiTest.window("other.app"));
            else service.stopSession();
            assertFalse(service.onKeyEvent(pad(0,96,304,0)));assertNull(UiTest.overlay(service));
            assertFalse(icon.isAttachedToWindow());
        }
        assertEquals(96,touches);assertEquals(touches,ups);assertEquals(0,cancelled);
    }
    @Test @Config(qualifiers=PHONE) public void launchRotatesAfterSplashWithWorkingSystemButtons(){
        String pkg=UiTest.P;UiTest.installGame(service);Prefs p=new Prefs(service);p.chooseReceiver(pkg,false);
        Layout wide=new Layout(true);wide.place(A,.88f,.77f);p.save(pkg,wide);
        service.onServiceConnected();service.prepareLaunch(pkg);service.launchIssued(pkg);
        var splash=UiTest.window(pkg);splash.setClassName(pkg+".Splash");
        service.onAccessibilityEvent(splash);waitFor(65);assertFalse(service.activeLayout().wide);
        changeScreen(UiTest.ULTRA);service.onAccessibilityEvent(UiTest.window(pkg));waitFor(1200);
        assertFalse(UiTest.overlay(service).isFocusable());assertTrue(service.activeLayout().wide);
        assertTrue(service.onKeyEvent(pad(0,96,304,0)));waitFor(80);assertPoint(A);
        assertTrue(service.onKeyEvent(pad(1,96,304,0)));waitFor(70);
        assertEquals(1,touches);assertEquals(1,ups);assertEquals(0,cancelled);
    }
    @Test public void stickPlusSecondStickPlusKey() {
        axes(.86f,0,0,0);assertEquals(1,active);
        axes(.2f,-.98f,-.94f,.1f);assertEquals(2,active);
        key(A,true);assertEquals(3,active);
        int before=next;
        waitFor(500);
        assertEquals(before,next);assertEquals(3,active);
        key(A,false);assertEquals(2,active);
        axes(-.9f,.13f,0,0);assertEquals(1,active);
        axes(0,0,0,0);
        System.out.println("Android framework touch stream  "+trace);
        assertEquals(3,peak);assertEquals(0,cancelled);
        assertEquals(3,ups);assertEquals(3,touches);assertEquals(0,active);assertTrue(moves>=2);
    }
    @Test public void repeatedPressDuringHold(){
        axes(0,1,0,0);
        for(int i=0;i<36;i++){
            key(A,true);assertEquals(2,active);
            key(B,true);assertEquals(3,active);
            key(B,false);key(A,false);assertEquals(1,active);
        }
        pad.reset();waitFor(60);
        assertEquals(0,active);assertEquals(0,cancelled);
        assertEquals(touches,ups);
        System.out.println("36 cycles of A+B over LS  "+trace.size()+" events, peak "+peak);
    }
    @Test public void fiftyTapsDontLiftLeftStick(){
        axes(.65f,-.15f,0,0);
        for(int i=0;i<50;i++){key(A,true);assertEquals(2,active);key(A,false);assertEquals(1,active);}
        assertEquals(51,touches);assertEquals(50,ups);assertEquals(0,cancelled);
        pad.reset();waitFor(60);assertEquals(51,ups);
    }
    @Test public void rePressBeforeLiftIsAcknowledged(){
        key(A,true);pad.state.key(A,false);pad.update();
        pad.state.key(A,true);pad.update();waitFor(65);
        key(A,false);
        assertEquals(2,touches);assertEquals(2,ups);assertEquals(0,cancelled);
    }
    @Test public void simultaneousReleaseOnStop(){
        axes(1,0,0,-1);key(B,true);key(A,true);
        assertEquals(4,active);pad.reset();waitFor(60);
        assertEquals(0,active);assertEquals(touches,ups);assertEquals(0,cancelled);
    }
    @Test public void queuedTapWithTwoSticks(){
        pad.layout.tap[A]=true;
        axes(.68f,-.16f,1,.1f);key(A,true);
        assertEquals(3,active);waitFor(120);assertEquals(2,active);
        key(A,false);pad.reset();waitFor(60);
        assertEquals(0,active);assertEquals(0,cancelled);assertEquals(3,touches);
    }
    @Test public void runInAppPracticeAndVerifyStream() throws Exception{
        service.onServiceConnected();
        try(var ac=Robolectric.buildActivity(PracticeActivity.class).setup()){
            ac.windowFocusChanged(true);
            activity=ac.get();
            SmokeTest.label(activity,"运行自检").performClick();
            waitFor(710);
            assertEquals(3,active);
            SmokeTest.save(activity,"practice-live");
            waitFor(1000);
            assertEquals(0,cancelled);
            assertEquals(0,active);
            SmokeTest.label(activity,"自检通过");
            SmokeTest.save(activity,"practice-pass");
        } finally {activity=null;}
    }
    @Test public void cameraSwipesAndReleases(){
        pad.layout.rightMode=CAMERA;
        axes(0,-.7f,.95f,.25f);
        for(int i=0;i<90;i++){
            pad.frame(SystemClock.uptimeMillis());waitFor(16);
        }
        axes(0,0,0,0);
        assertTrue(moves>25);assertEquals(0,active);assertEquals(0,cancelled);assertEquals(ups,touches);
        System.out.println("Continuous camera  "+moves+" moves, "+ups+" complete strokes");
    }
}
