package app.yingbing.pad;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.accessibilityservice.*;
import android.widget.*;
import android.graphics.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAccessibilityService;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.Shadows.shadowOf;
import static app.yingbing.pad.SmokeTest.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35,36},qualifiers="zh-rCN-w390dp-h840dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiTest {
    static final String P="test.mock.game";
    static final String WIDE="zh-rCN-w820dp-h384dp-land-xhdpi";
    static final String NARROW="zh-rCN-w320dp-h640dp-port-xhdpi";
    static final String ULTRA="zh-rCN-w700dp-h318dp-land-xxxhdpi";
    @Implements(AccessibilityService.class)
    public static class ConfigShadow extends ShadowAccessibilityService {
        private AccessibilityServiceInfo info=new AccessibilityServiceInfo();
        int writes;
        static boolean reject;
        @Implementation protected AccessibilityServiceInfo getServiceInfo(){return info;}
        @Implementation protected void setServiceInfo(AccessibilityServiceInfo value){
            if(reject&&value.getMotionEventSources()!=0)throw new SecurityException("unsupported joystick source");
            writes++;
            info=value;
        }
    }

    static void installGame(Context c){
        var pm=shadowOf(c.getPackageManager());
        var cn=new ComponentName(P,P+".Entry");
        var ai=pm.addActivityIfNotPresent(cn);
        ai.exported=true;ai.enabled=true;ai.applicationInfo.enabled=true;
        ai.applicationInfo.nonLocalizedLabel="触控测试应用";ai.applicationInfo.category=ApplicationInfo.CATEGORY_GAME;
        pm.addOrUpdateActivity(ai);
        IntentFilter launcher=new IntentFilter(Intent.ACTION_MAIN);launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(cn,launcher);
        assertTrue("Mock package is not launchable",Prefs.allowed(c,P));
        new Prefs(c).select(P);
    }
    static KeyEvent padEvent(int action,int code){
        return new KeyEvent(10,20,action,code,0,0,8,0,0,InputDevice.SOURCE_GAMEPAD);
    }
    static MotionEvent motion(float x,float y,float rx,float ry){
        return motionWithHat(x,y,rx,ry,0,0);
    }
    static MotionEvent hat(float x,float y){return motionWithHat(0,0,0,0,x,y);}
    static MotionEvent motionWithHat(float x,float y,float rx,float ry,float hx,float hy){
        MotionEvent.PointerCoords data=new MotionEvent.PointerCoords();
        data.setAxisValue(MotionEvent.AXIS_HAT_X,hx);data.setAxisValue(MotionEvent.AXIS_HAT_Y,hy);
        data.x=x;data.y=y;data.setAxisValue(MotionEvent.AXIS_Z,rx);data.setAxisValue(MotionEvent.AXIS_RZ,ry);
        MotionEvent.PointerProperties rec=new MotionEvent.PointerProperties();rec.id=0;rec.toolType=MotionEvent.TOOL_TYPE_UNKNOWN;
        return MotionEvent.obtain(10,25,MotionEvent.ACTION_MOVE,1,new MotionEvent.PointerProperties[]{rec},new MotionEvent.PointerCoords[]{data},0,0,1f,1f,8,0,InputDevice.SOURCE_JOYSTICK,0);
    }
    static void touch(View view,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(100,120,action,x,y,0);
        view.dispatchTouchEvent(e);e.recycle();
    }
    static AccessibilityEvent window(String pkg){
        AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(pkg);e.setClassName(pkg+".Main");return e;
    }
    static View overlay(PadService s){
        Object o=ReflectionHelpers.getField(s,"overlay");
        return ReflectionHelpers.getField(o,"current");
    }
    @Test @Config(qualifiers=WIDE) public void systemCanStartOnGameFocusWithoutWindowState(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        new Prefs(app).windowMode(P,false);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var svc=control.get();svc.onServiceConnected();svc.arm(P);
            AccessibilityEvent focus=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            focus.setPackageName(P);focus.setClassName("android.view.SurfaceView");
            svc.onAccessibilityEvent(focus);shadowOf(Looper.getMainLooper()).idle();
            View icon=overlay(svc);assertNotNull("system mode needs its own handle on game focus",icon);
            assertTrue(icon.isAttachedToWindow());
            assertTrue((((WindowManager.LayoutParams)icon.getLayoutParams()).flags &
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
            svc.onAccessibilityEvent(window("com.android.settings"));
            assertNull(overlay(svc));
            svc.onAccessibilityEvent(focus);assertNull("stale focus must not reactivate after app switch",overlay(svc));
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=WIDE) public void systemRestoresLostHandle(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        new Prefs(app).windowMode(P,false);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var svc=control.get();svc.onServiceConnected();svc.arm(P);svc.onAccessibilityEvent(window(P));
            shadowOf(Looper.getMainLooper()).idle();View icon=overlay(svc);
            assertNotNull(icon);
            svc.getSystemService(WindowManager.class).removeViewImmediate(icon);
            shadowOf(Looper.getMainLooper()).idleFor(1250,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(svc));assertTrue("reattach detached system button",overlay(svc).isAttachedToWindow());
            svc.onAccessibilityEvent(window("other.app"));assertNull(overlay(svc));
            shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.SECONDS);assertNull(overlay(svc));
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void systemRecoversDroppedKeyAndStickSubscription(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(1400,TimeUnit.MILLISECONDS);
            View handle=overlay(s);assertNotNull(handle);assertFalse(handle.isFocusable());
            int flag=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            assertEquals(flag,s.getServiceInfo().flags&flag);
            s.getServiceInfo().flags&=~flag;s.getServiceInfo().setMotionEventSources(0);
            loop.idleFor(3100,TimeUnit.MILLISECONDS);
            assertEquals("system key filter was silently lost",flag,s.getServiceInfo().flags&flag);
            assertEquals(InputDevice.SOURCE_JOYSTICK,s.getServiceInfo().getMotionEventSources());
            assertSame("do not recreate a healthy window",handle,overlay(s));
            s.onAccessibilityEvent(window("another.app"));loop.idleFor(4000,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));assertEquals(0,s.getServiceInfo().flags&flag);
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA) public void systemBallBecomesInvisibleLongAfterLaunch(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(6000,TimeUnit.MILLISECONDS);
            View handle=overlay(s);float normal=handle.getAlpha();assertTrue(normal>.8f);handle.setAlpha(0);
            loop.idleFor(3400,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(s));assertTrue(overlay(s).isAttachedToWindow());assertFalse(overlay(s).isFocusable());
            assertNotSame("system ball was not reattached",handle,overlay(s));
            assertEquals("invisible system mode ball",normal,overlay(s).getAlpha(),.001f);
            assertTrue(overlay(s).isShown());overlay(s).performClick();loop.idleFor(3400,TimeUnit.MILLISECONDS);
            assertNotNull(search(overlay(s),"编辑布局"));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA) public void transientSequenceCanReturnToSystemBall(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            AccessibilityEvent panel=window("com.android.systemui");
            s.onAccessibilityEvent(panel);s.onAccessibilityEvent(panel);
            assertFalse(s.onKeyEvent(padEvent(0,96)));assertNull(overlay(s));
            AccessibilityEvent focus=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            focus.setPackageName(P);s.onAccessibilityEvent(focus);shadowOf(Looper.getMainLooper()).idle();
            assertNotNull("two temporary notifications must not erase the wait for game focus",overlay(s));
            assertFalse(overlay(s).isFocusable());assertTrue(s.onKeyEvent(padEvent(0,96)));
            s.onAccessibilityEvent(panel);s.onAccessibilityEvent(window("other.app"));s.onAccessibilityEvent(focus);
            assertNull(overlay(s));assertFalse(s.onKeyEvent(padEvent(0,96)));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA) public void genericToastFromGameAssistantIsNotAnAppSwitch(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            View icon=overlay(s);assertNotNull(icon);
            AccessibilityEvent toast=window("test.game.assistant");toast.setClassName("android.widget.Toast");
            s.onAccessibilityEvent(toast);
            assertSame("toast must not kill the game session",icon,overlay(s));
            s.onAccessibilityEvent(window("test.game.assistant"));assertNull(overlay(s));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class) public void launchingCanUseFirstGameClick(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);
            int click=AccessibilityEvent.TYPE_VIEW_CLICKED;
            assertEquals(click,s.getServiceInfo().eventTypes&click);
            AccessibilityEvent e=AccessibilityEvent.obtain(click);e.setPackageName("other.app");s.onAccessibilityEvent(e);
            assertNull(overlay(s));assertFalse(s.onKeyEvent(padEvent(0,96)));
            e.setPackageName(P);s.onAccessibilityEvent(e);shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(overlay(s));assertFalse(overlay(s).isFocusable());
            assertEquals(0,s.getServiceInfo().eventTypes&click);
            s.onAccessibilityEvent(window("other.app"));s.onAccessibilityEvent(e);
            assertNull(overlay(s));assertFalse(s.onKeyEvent(padEvent(0,96)));
        }finally{c.destroy();}
    }
    @Test public void selectingSystemExplicitlyClearsWideWindowOverride(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        Prefs p=new Prefs(app);p.initialize();p.windowMode(P,true);
        String map="port8/96/304/97/305/99/307/100/308";p.saveInput(P,true,true,map);
        Layout l=new Layout(true);l.place(Layout.Y,.987f,.273f);p.save(P,l);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            c.get().onServiceConnected();
            try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
                var home=ctl.get();TextView button=search(home.getWindow().getDecorView(),"悬浮接收  ›");
                if(button==null)button=label(home,"横屏直收  ›");
                button.performClick();var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
                dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
                assertFalse(p.windowMode(P));assertFalse("stale landscape override",p.direct(P));
                assertTrue(p.directions(P));assertEquals(map,p.bindings(P));assertEquals(l.encode(),p.layout(P,true).encode());
                label(home,"系统接收  ›");
            }
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void lateLaunchShowsPassiveWaitThenBindsToGame() throws Exception{
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(1260,TimeUnit.MILLISECONDS);
            assertNull("arming alone cannot show windows",overlay(s));
            s.launchIssued(P);loop.idleFor(1220,TimeUnit.MILLISECONDS);
            View small=overlay(s);assertNotNull(small);assertNotNull(search(small,"等"));
            assertTrue((((WindowManager.LayoutParams)small.getLayoutParams()).flags&WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
            assertNull(s.activeLayout());assertFalse(s.onKeyEvent(padEvent(0,96)));
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            assertEquals(0,s.getServiceInfo().flags&AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS);
            small.performClick();loop.idle();View notice=overlay(s);
            assertNotNull(search(notice,"等待游戏"));saveView(notice,"waiting");
            loop.idleFor(2800,TimeUnit.MILLISECONDS);assertSame(notice,overlay(s));
            AccessibilityEvent click=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_CLICKED);
            click.setPackageName(P);s.onAccessibilityEvent(click);loop.idleFor(1000,TimeUnit.MILLISECONDS);
            assertNotSame(notice,overlay(s));assertNotNull(overlay(s));assertFalse(overlay(s).isFocusable());
            assertEquals(InputDevice.SOURCE_JOYSTICK,s.getServiceInfo().getMotionEventSources());
            assertTrue(s.onKeyEvent(padEvent(0,96)));s.onKeyEvent(padEvent(1,96));
            s.onAccessibilityEvent(window("other.app"));loop.idleFor(3000,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));assertEquals(0,s.getServiceInfo().getMotionEventSources());
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA) public void waitingTimesOutAndDoesNotCoverOtherApps(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.launchIssued(P);
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(1300,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(s));s.onAccessibilityEvent(window("other.app"));loop.idleFor(3900,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));assertFalse(s.onKeyEvent(padEvent(0,96)));
            s.arm(P);s.launchIssued(P);loop.idleFor(30600,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));s.onAccessibilityEvent(window(P));assertNull(overlay(s));assertFalse(s.awaiting(P));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class) public void coldStartRechecksLastWindowOnce(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.launchIssued(P);
            ConfigShadow count=Shadow.extract(s);
            var loop=shadowOf(Looper.getMainLooper());
            AccessibilityEvent splash=window(P);splash.setClassName(P+".Splash");s.onAccessibilityEvent(splash);
            loop.idleFor(300,TimeUnit.MILLISECONDS);View old=overlay(s);assertNotNull(old);
            int start=count.writes;s.onAccessibilityEvent(window(P));loop.idleFor(600,TimeUnit.MILLISECONDS);
            assertSame("wait for the game surface to settle",old,overlay(s));
            loop.idleFor(260,TimeUnit.MILLISECONDS);assertNotSame(old,overlay(s));assertFalse(old.isAttachedToWindow());
            assertTrue(overlay(s).isAttachedToWindow());assertFalse(overlay(s).isFocusable());
            assertEquals(start+1,count.writes);View fresh=overlay(s);
            for(int n=0;n<5;n++){s.onAccessibilityEvent(window(P));loop.idleFor(1500,TimeUnit.MILLISECONDS);}
            assertSame(fresh,overlay(s));assertEquals(start+1,count.writes);
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class) public void warmLaunchAndInterruptLeaveManualRecovery(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);
            s.onAccessibilityEvent(window(P));s.launchIssued(P);
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(1700,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(s));String layout=s.activeLayout().encode();
            s.onInterrupt();loop.idleFor(350,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(s));assertFalse(s.onKeyEvent(padEvent(0,96)));
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            overlay(s).performClick();loop.idle();
            assertNotNull(search(overlay(s),"已暂停"));assertTrue(search(overlay(s),"恢复输入").performClick());
            loop.idleFor(400,TimeUnit.MILLISECONDS);
            assertFalse(overlay(s).isFocusable());assertTrue(s.onKeyEvent(padEvent(0,96)));
            assertEquals(InputDevice.SOURCE_JOYSTICK,s.getServiceInfo().getMotionEventSources());
            assertEquals(layout,s.activeLayout().encode());s.stopSession();loop.idleFor(6000,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void startupPanelKeepsPassiveControlUntilFocusOrExpiry(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).chooseReceiver(P,false);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.launchIssued(P);s.onAccessibilityEvent(window(P));
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(140,TimeUnit.MILLISECONDS);
            s.onAccessibilityEvent(window("com.android.systemui"));loop.idleFor(1550,TimeUnit.MILLISECONDS);
            assertNotNull(search(overlay(s),"等"));assertFalse(s.onKeyEvent(padEvent(0,96)));
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            AccessibilityEvent focus=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_FOCUSED);focus.setPackageName(P);
            s.onAccessibilityEvent(focus);loop.idleFor(1500,TimeUnit.MILLISECONDS);
            assertNotNull(overlay(s));assertNull(search(overlay(s),"等"));assertFalse(overlay(s).isFocusable());
            s.onAccessibilityEvent(window("com.android.systemui"));loop.idleFor(5500,TimeUnit.MILLISECONDS);
            assertNull(overlay(s));s.onAccessibilityEvent(focus);assertNull(overlay(s));
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA)
    public void fallbackRelaunchIsExplicitAndKeepsLayout(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);Prefs p=new Prefs(app);
        p.chooseReceiver(P,false);Layout l=new Layout(true);l.place(Layout.B,.72f,.58f);p.save(P,l);
        var c=Robolectric.buildService(PadService.class).create();
        try{
            var s=c.get();s.onServiceConnected();s.arm(P);s.launchIssued(P);
            var loop=shadowOf(Looper.getMainLooper());loop.idleFor(1340,TimeUnit.MILLISECONDS);
            assertNull(shadowOf(app).peekNextStartedActivity());
            overlay(s).performClick();loop.idle();
            assertTrue(search(overlay(s),"用悬浮接收重试").performClick());loop.idle();
            var intent=shadowOf(app).getNextStartedActivity();assertNotNull(intent);
            assertEquals(P,intent.getComponent().getPackageName());assertTrue(p.windowMode(P));
            assertTrue(s.awaiting(P));assertNull(s.activeLayout());assertFalse(s.onKeyEvent(padEvent(0,96)));
            s.onAccessibilityEvent(window(P));loop.idleFor(1000,TimeUnit.MILLISECONDS);
            assertTrue(overlay(s).isFocusable());assertEquals(l.encode(),s.activeLayout().encode());
        }finally{c.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void inputSubscriptionsFollowSession(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);Prefs prefs=new Prefs(app);
        prefs.windowMode(P,true);ConfigShadow.reject=false;
        var control=Robolectric.buildService(PadService.class).create();
        int filter=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);
            assertEquals(0,s.getServiceInfo().flags&filter);
            assertTrue((s.getServiceInfo().eventTypes&AccessibilityEvent.TYPE_VIEW_FOCUSED)!=0);
            s.onAccessibilityEvent(window(P));
            assertEquals(filter,s.getServiceInfo().flags&filter);assertEquals(0,s.getServiceInfo().getMotionEventSources());
            assertEquals(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,s.getServiceInfo().eventTypes);
            s.showMenu();assertEquals(0,s.getServiceInfo().flags&filter);
            s.changeMode();
            assertEquals(filter,s.getServiceInfo().flags&filter);
            assertEquals(InputDevice.SOURCE_JOYSTICK,s.getServiceInfo().getMotionEventSources());
            s.showMenu();s.closeMenu(true);
            assertEquals(0,s.getServiceInfo().flags&filter);
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            s.showMenu();s.closeMenu(true);s.stopSession();
            assertNull(overlay(s));assertEquals(0,s.getServiceInfo().flags&filter);
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            assertEquals(0,s.getServiceInfo().eventTypes);
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void directWindowDoesNotCompeteForSystemFilter(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        Prefs p=new Prefs(app);p.windowMode(P,false);p.saveInput(P,true,false,"");
        var control=Robolectric.buildService(PadService.class).create();
        int filter=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(s.direct());assertTrue(overlay(s).isFocusable());
            assertEquals(0,s.getServiceInfo().flags&filter);assertEquals(0,s.getServiceInfo().getMotionEventSources());
            assertFalse(s.onKeyEvent(padEvent(0,96)));
            assertFalse(overlay(s).dispatchKeyEvent(new KeyEvent(0,KeyEvent.KEYCODE_VOLUME_UP)));
            assertTrue(overlay(s).dispatchKeyEvent(padEvent(0,96)));
            assertTrue(overlay(s).dispatchKeyEvent(padEvent(1,96)));
            s.showMenu();s.changeMode();
            assertFalse(s.direct());assertFalse(p.direct(P));assertFalse(s.usingWindow());
            assertEquals(filter,s.getServiceInfo().flags&filter);
            assertEquals(InputDevice.SOURCE_JOYSTICK,s.getServiceInfo().getMotionEventSources());
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=ULTRA,shadows=ConfigShadow.class)
    public void systemRefusalKeepsMenuAndButtonFilter(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        new Prefs(app).windowMode(P,false);ConfigShadow.reject=true;
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            shadowOf(Looper.getMainLooper()).idleFor(1150,TimeUnit.MILLISECONDS);
            assertTrue(s.status().contains("系统拒绝"));
            assertNotNull(overlay(s));assertTrue(overlay(s).isAttachedToWindow());
            assertTrue((s.getServiceInfo().flags&AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS)!=0);
            assertEquals(0,s.getServiceInfo().getMotionEventSources());
            overlay(s).performClick();shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(search(overlay(s),"编辑布局"));s.changeMode();
            assertTrue(s.usingWindow());assertTrue(overlay(s).isFocusable());
        }finally{ConfigShadow.reject=false;control.destroy();}
    }
    @Test @Config(qualifiers=ULTRA)
    public void markerWindowIsPassThroughAndMenuFits() throws Exception{
        Application app=RuntimeEnvironment.getApplication();installGame(app);Prefs prefs=new Prefs(app);
        prefs.windowMode(P,false);
        Layout saved=new Layout(true);saved.place(Layout.X,.812f,.555f);saved.tap[Layout.Y]=true;
        prefs.save(P,saved);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            shadowOf(Looper.getMainLooper()).idleFor(420,TimeUnit.MILLISECONDS);
            assertTrue(s.activeLayout().wide);assertFalse(s.usingWindow());
            View ball=overlay(s);assertFalse(ball.isFocusable());ball.performClick();
            shadowOf(Looper.getMainLooper()).idle();
            View menu=overlay(s);assertEquals(2800,menu.getWidth());assertEquals(1272,menu.getHeight());
            saveView(menu,"tools");
            assertTrue(search(menu,"显示落点").performClick());
            shadowOf(Looper.getMainLooper()).idle();
            Object tools=ReflectionHelpers.getField(s,"overlay");View marks=ReflectionHelpers.getField(tools,"marks");
            assertNotNull(marks);assertTrue(marks.isAttachedToWindow());assertFalse(marks.isFocusable());
            int flags=((WindowManager.LayoutParams)marks.getLayoutParams()).flags;
            assertTrue((flags&WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)!=0);
            assertTrue((flags&WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
            assertTrue(overlay(s).performClick());assertFalse(marks.isAttachedToWindow());
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(search(overlay(s),"ABXY  ·  随布局").performClick());assertTrue(s.faceTap());
            assertEquals(saved.encode(),prefs.layout(P,true).encode());
            s.stopSession();assertNull(overlay(s));assertNull(ReflectionHelpers.getField(tools,"marks"));
            s.arm(P);s.onAccessibilityEvent(window(P));assertTrue(s.faceTap());assertFalse(s.marked());
            assertEquals(saved.encode(),s.activeLayout().encode());
            s.showMenu();s.toggleFaceTap();assertFalse(prefs.faceTap(P));assertTrue(s.activeLayout().tap[Layout.Y]);
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=WIDE)
    public void wrongAppAndToastHandling(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);
            AccessibilityEvent focus=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            focus.setPackageName("somewhere.else");s.onAccessibilityEvent(focus);assertNull(overlay(s));
            AccessibilityEvent foreign=window(P);foreign.setDisplayId(3);s.onAccessibilityEvent(foreign);
            assertNull(overlay(s));
            s.onAccessibilityEvent(window(P));
            AccessibilityEvent toast=window("com.android.systemui");toast.setClassName("android.widget.Toast");
            s.onAccessibilityEvent(toast);assertNotNull(overlay(s));
            s.onAccessibilityEvent(window("com.android.systemui"));assertNull(overlay(s));
            assertFalse(s.onKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
            s.onAccessibilityEvent(window(P));assertNotNull(overlay(s));
            s.stopSession();s.onAccessibilityEvent(window(P));assertNull(overlay(s));
        }finally{control.destroy();}
    }
    @Test @Config(qualifiers=ULTRA) public void afterTransientPanelRequireTargetAndExpireFocusFallback(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).windowMode(P,false);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var s=control.get();s.onServiceConnected();s.arm(P);s.onAccessibilityEvent(window(P));
            AccessibilityEvent focus=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            focus.setPackageName(P);
            AccessibilityEvent panel=window("test.overlay");panel.setClassName("android.widget.FrameLayout");
            s.onAccessibilityEvent(panel);assertNull(overlay(s));
            assertFalse(s.onKeyEvent(padEvent(0,96)));
            s.onAccessibilityEvent(focus);assertNotNull(overlay(s));assertFalse(overlay(s).isFocusable());
            s.onAccessibilityEvent(panel);s.onAccessibilityEvent(window("some.other.app"));
            s.onAccessibilityEvent(focus);assertNull(overlay(s));
            s.onAccessibilityEvent(window(P));assertNotNull(overlay(s));s.onAccessibilityEvent(panel);
            shadowOf(Looper.getMainLooper()).idleFor(5300,TimeUnit.MILLISECONDS);
            s.onAccessibilityEvent(focus);assertNull(overlay(s));
        }finally{control.destroy();}
    }
    @Test public void homeLandscapeOptionsAreGameSpecific(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        Prefs prefs=new Prefs(app);prefs.initialize();
        Layout l=new Layout(true);l.place(Layout.A,.963f,.782f);prefs.save(P,l);
        String learned="port8/96/304/97/305/99/307/100/308";
        prefs.saveInput(P,false,false,learned);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            control.get().onServiceConnected();
            try(var ac=Robolectric.buildActivity(MainActivity.class).setup()){
                var a=ac.get();label(a,"设置  ›").performClick();shadowOf(Looper.getMainLooper()).idle();
                var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
                var list=dialog.getListView();assertEquals(2,list.getCount());
                list.performItemClick(list.getChildAt(0),0,0);list.performItemClick(list.getChildAt(1),1,1);
                assertTrue(list.isItemChecked(0));assertTrue(list.isItemChecked(1));assertFalse(prefs.direct(P));
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
                assertTrue(prefs.direct(P));assertTrue(prefs.directions(P));label(a,"直收 + 十字键  ›");
                assertFalse(prefs.direct("unrelated"));assertFalse(prefs.directions("unrelated"));
                assertEquals(learned,prefs.bindings(P));assertEquals(l.encode(),prefs.layout(P,true).encode());
            }
        }finally{control.destroy();}
    }
    @Test public void homeTapSwitchAndPauseBeforeLaunch(){
        Application app=RuntimeEnvironment.getApplication();installGame(app);
        Prefs prefs=new Prefs(app);prefs.initialize();Layout layout=new Layout(true);
        layout.place(Layout.X,.82f,.61f);layout.tap[Layout.B]=true;prefs.save(P,layout);
        var control=Robolectric.buildService(PadService.class).create();
        try{
            var s=control.get();s.onServiceConnected();
            try(var ac=Robolectric.buildActivity(MainActivity.class).setup()){
                var home=ac.get();label(home,"随布局  ›").performClick();
                var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                shadowOf(Looper.getMainLooper()).idle();
                assertTrue(prefs.faceTap(P));label(home,"单次点按  ›");
                assertEquals(layout.encode(),prefs.layout(P,true).encode());
                label(home,"启动映射").performClick();ac.pause();
                shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
                assertNull(shadowOf(home).getNextStartedActivity());assertFalse(s.awaiting(P));
                s.onAccessibilityEvent(window(P));assertNull(overlay(s));
            }
        }finally{control.destroy();}
    }
    @Test public void chooserAndLaunch() throws Exception{
        Application app=RuntimeEnvironment.getApplication();installGame(app);new Prefs(app).initialize();
        new Prefs(app).windowMode(P,true);
        var control=Robolectric.buildService(PadService.class).create();try{
            var svc=control.get();svc.onServiceConnected();
            try(var ac=Robolectric.buildActivity(MainActivity.class).setup()){
                MainActivity a=ac.get();
                label(a,"初始化完成");label(a,"切换游戏");save(a,"ready");
                label(a,"启动映射").performClick();
                label(a,"启动映射").performClick();
                assertNull(shadowOf(a).peekNextStartedActivity());
                shadowOf(Looper.getMainLooper()).idleFor(160,TimeUnit.MILLISECONDS);
                var intent=shadowOf(a).getNextStartedActivity();
                assertNotNull(intent);assertEquals(P,intent.getComponent().getPackageName());
                assertNull(shadowOf(a).getNextStartedActivity());
                svc.onAccessibilityEvent(window(P));
                shadowOf(Looper.getMainLooper()).idle();
                assertNotNull("missing floating button",overlay(svc));
                View bubble=overlay(svc);
                assertTrue(bubble.dispatchGenericMotionEvent(motion(.6f,.1f,0,0)));
                assertTrue(bubble.dispatchKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
                bubble.performClick();shadowOf(Looper.getMainLooper()).idle();
                assertNotNull(search(overlay(svc),"编辑布局"));search(overlay(svc),"编辑布局").performClick();
                shadowOf(Looper.getMainLooper()).idle();
                assertTrue(overlay(svc) instanceof Editor);
                search(overlay(svc),"保存").performClick();
                shadowOf(Looper.getMainLooper()).idle();
                assertNotNull(overlay(svc));
                svc.onAccessibilityEvent(window("example.other"));assertNull(overlay(svc));
                assertFalse(svc.fromWindow(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
                svc.onAccessibilityEvent(window(P));assertNotNull(overlay(svc));
                svc.showMenu();svc.changeMode();assertFalse(svc.usingWindow());
                assertTrue(svc.onKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_B)));
                svc.onMotionEvent(motion(.23f,0,.8f,.2f));
                svc.showMenu();svc.closeMenu(true);
                assertFalse(svc.onKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_B)));
                svc.stopSession();assertNull(overlay(svc));
            }
        } finally {control.destroy();}
    }
    @Test public void nonControllerIgnored() throws Exception{
        assertEquals(-1,Controllers.button(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_A)));
        assertEquals(-1,Controllers.button(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_UP)));
        assertEquals(-1,Controllers.button(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK)));
        assertEquals(Layout.A,Controllers.button(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
        assertEquals(Layout.RB,Controllers.button(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R1)));
        assertEquals(Layout.DOWN,Controllers.button(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN)));
    }
    private static <T extends View> T first(View view,Class<T> kind){
        if(kind.isInstance(view))return kind.cast(view);
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            T result=first(g.getChildAt(i),kind);if(result!=null)return result;
        }
        return null;
    }
    @Test public void pickerSearchAndSelect() throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        installGame(app);Prefs prefs=new Prefs(app);prefs.select("");
        try(var ac=Robolectric.buildActivity(PickerActivity.class).setup()){
            var a=ac.get();View root=a.getWindow().getDecorView();
            EditText query=first(root,EditText.class);ListView list=first(root,ListView.class);
            assertNotNull(query);assertNotNull(list);
            for(int i=0;i<300 && !((Boolean)ReflectionHelpers.getField(a,"loaded"));i++){
                shadowOf(Looper.getMainLooper()).idle();
                Thread.yield();
                if(i%10==0)Thread.sleep(5);
            }
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue("application query",ReflectionHelpers.<Boolean>getField(a,"loaded"));
            query.setText("nonexistent.zzz");assertEquals(0,list.getCount());
            query.setText("test.mock");assertEquals(1,list.getCount());
            save(a,"pick");
            assertTrue(list.performItemClick(list.getChildAt(0),0,0));
            assertEquals(P,prefs.selected());
        }
    }
    @Test public void tester() throws Exception{
        try(var ac=Robolectric.buildActivity(TesterActivity.class).setup()){
            var a=ac.get();
            assertTrue(a.dispatchKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
            assertTrue(a.dispatchKeyEvent(padEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_Y)));
            assertTrue(a.dispatchGenericMotionEvent(motion(.68f,-.72f,-.4f,.9f)));
            label(a,"A  +  Y");save(a,"test-pad");
            a.dispatchKeyEvent(padEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_Y));label(a,"A");
            label(a,"Y  ·  键码 100  ·  扫描码 0");
            label(a,"转为横屏").performClick();
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
        }
    }
    @Test @Config(qualifiers=ULTRA) public void compareTesterLandscape() throws Exception{
        try(var ac=Robolectric.buildActivity(TesterActivity.class).setup()){
            var a=ac.get();
            KeyEvent gamepad=new KeyEvent(10,20,0,0,0,0,8,304,0,InputDevice.SOURCE_GAMEPAD);
            assertTrue(a.dispatchKeyEvent(gamepad));label(a,"A");
            label(a,"A  ·  键码 0  ·  扫描码 304");save(a,"test-wide");
            assertTrue(a.dispatchKeyEvent(KeyEvent.changeAction(gamepad,1)));
            a.dispatchKeyEvent(new KeyEvent(0,KeyEvent.KEYCODE_X));
            label(a,"A  ·  键码 0  ·  扫描码 304");
            label(a,"转为竖屏").performClick();
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,a.getRequestedOrientation());
        }
    }
    @Test public void faceLearningGuardsAndScope(){
        FaceBinding f=new FaceBinding();
        assertNotNull(f.add(new KeyEvent(0,KeyEvent.KEYCODE_A)));
        assertNotNull(f.add(padEvent(0,KeyEvent.KEYCODE_VOLUME_UP)));
        assertNotNull(f.add(padEvent(0,KeyEvent.KEYCODE_BUTTON_L1)));
        assertNotNull(f.add(padEvent(0,KeyEvent.KEYCODE_DPAD_DOWN)));
        assertNotNull(f.add(padEvent(1,KeyEvent.KEYCODE_BUTTON_A)));assertEquals(0,f.size());
        KeyEvent first=padEvent(0,KeyEvent.KEYCODE_BUTTON_B);
        KeyEvent other=new KeyEvent(10,20,0,97,0,0,42,0,0,InputDevice.SOURCE_GAMEPAD);
        assertNull(f.add(first));assertNotNull(f.add(first));assertNotNull(f.add(other));
        assertTrue(f.encode().isEmpty());assertEquals(1,f.size());
        assertNull(f.add(padEvent(0,96)));assertNull(f.add(padEvent(0,100)));assertNull(f.add(padEvent(0,99)));
        assertTrue(f.complete());FaceBinding after=FaceBinding.decode(f.encode());
        assertTrue(after.complete());assertEquals(Layout.A,after.resolve(first));assertEquals(Layout.B,after.resolve(other));
        assertEquals(Layout.Y,after.resolve(padEvent(0,99)));assertEquals(Layout.LB,after.resolve(padEvent(0,102)));
        assertFalse(FaceBinding.decode("port8/96/0/96/0/99/0/100/0").complete());
        assertFalse(FaceBinding.decode("port8/96/0/97/0/99/0/100/-1").complete());
        assertFalse(FaceBinding.decode("padxx/96/0/97/0/99/0/100/0").complete());
        assertFalse(FaceBinding.decode(null).complete());
        assertFalse(FaceBinding.decode(f.encode()+"/16").complete());
        assertFalse(FaceBinding.decode(f.encode()+"/notvalid").complete());
    }
    @Test public void helpAndPrivacy() throws Exception{
        try(var ac=Robolectric.buildActivity(HelpActivity.class).setup()){
            var a=ac.get();label(a,"查看开源许可").performClick();shadowOf(Looper.getMainLooper()).idle();
            var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());dialog.dismiss();save(a,"help");
        }
    }
    @Test @Config(qualifiers=WIDE) public void editorLandscape() throws Exception{
        Application a=RuntimeEnvironment.getApplication();
        Prefs prefs=new Prefs(a);prefs.select(P);prefs.initialize();
        try(var ac=Robolectric.buildActivity(PreviewActivity.class,new Intent(a,PreviewActivity.class).putExtra("wide",true)).setup()){
            var activity=ac.get();save(activity,"editor");
            Editor ed=(Editor)((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);
            assertTrue(ed.getWidth()>ed.getHeight());
            Layout l=prefs.layout(P,true);
            float x=l.x[Layout.A]*ed.getWidth(),y=l.y[Layout.A]*ed.getHeight();
            touch(ed,0,x,y);touch(ed,2,x-131,y-24);touch(ed,1,x-131,y-24);
            touch(ed,0,x-131,y-24);touch(ed,1,x-131,y-24);
            label(activity,"只点按一次").performClick();label(activity,"完成").performClick();
            label(activity,"按键").performClick();save(activity,"editor-buttons");
            label(activity,"L3").performClick();label(activity,"完成").performClick();
            label(activity,"参数").performClick();save(activity,"editor-options");
            label(activity,"右摇杆连续滑动视角").performClick();label(activity,"完成").performClick();
            label(activity,"保存").performClick();
            Layout saved=prefs.layout(P,true);
            assertTrue(saved.active[Layout.L3]);assertTrue(saved.tap[Layout.A]);assertEquals(Layout.CAMERA,saved.rightMode);
            assertEquals(x-131,saved.x[Layout.A]*ed.getWidth(),.1f);
            assertFalse(prefs.layout(P,false).active[Layout.L3]);
            prefs.initialize();assertEquals(saved.encode(),prefs.layout(P,true).encode());
        }
    }
    @Test @Config(qualifiers=NARROW) public void portraitAndCancel() throws Exception{
        Application a=RuntimeEnvironment.getApplication();
        Prefs prefs=new Prefs(a);prefs.select(P);
        try(var ac=Robolectric.buildActivity(PreviewActivity.class,new Intent(a,PreviewActivity.class).putExtra("wide",false)).setup()){
            var activity=ac.get();save(activity,"editor-narrow");
            label(activity,"按键").performClick();label(activity,"RB").performClick();label(activity,"完成").performClick();
            label(activity,"取消").performClick();
            assertTrue(prefs.layout(P,false).active[Layout.RB]);
        }
    }
    @Test @Config(qualifiers=WIDE) public void practiceCantPassWithoutTouch() throws Exception{
        var service=Robolectric.buildService(PadService.class).create();try{
            var svc=service.get();svc.onServiceConnected();
            try(var ac=Robolectric.buildActivity(PracticeActivity.class).setup()){
                ac.windowFocusChanged(true);var a=ac.get();save(a,"practice");
                assertTrue(a.hasWindowFocus());
                label(a,"运行自检").performClick();
                label(a,"检测中");
                shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.SECONDS);
                label(a,"自检未通过");
                ac.windowFocusChanged(false);assertFalse(svc.fromWindow(motion(1,0,1,0)));
            }
        } finally {service.destroy();}
    }
}
