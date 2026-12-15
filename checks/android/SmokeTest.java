package app.yingbing.pad;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.widget.*;
import android.view.*;
import android.os.Looper;
import android.provider.Settings;
import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.robolectric.Shadows.shadowOf;
import java.io.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35,36},qualifiers="zh-rCN-w411dp-h860dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SmokeTest {
    static TextView search(View v,String label) {
        if(v instanceof TextView t && t.getText().toString().equals(label))return t;
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++){
            TextView hit=search(g.getChildAt(i),label);
            if(hit!=null)return hit;
        }
        return null;
    }
    static TextView label(Activity a,String s){
        TextView tv=search(a.getWindow().getDecorView(),s);
        assertNotNull("missing label "+s,tv);
        return tv;
    }
    static void save(Activity activity,String name) throws Exception{
        saveView(activity.getWindow().getDecorView(),name);
    }
    static void saveView(View v,String name) throws Exception{
        shadowOf(Looper.getMainLooper()).idle();
        System.out.println("Rendering "+name+" "+v.getWidth()+" x "+v.getHeight());
        Bitmap bitmap=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bitmap));
        try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("shots"),name+"-"+android.os.Build.VERSION.SDK_INT+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        bitmap.recycle();
    }
    @Test public void home() throws Exception{
        try(var control=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=control.get();
            assertEquals("app.yingbing.pad",a.getPackageName());
            save(a,"home");
            label(a,"一键初始化").performClick();
            Intent next=shadowOf(a).getNextStartedActivity();
            assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS,next.getAction());
            assertTrue(new Prefs(a).initialized());
            save(a,"pending");
        }
    }
}
