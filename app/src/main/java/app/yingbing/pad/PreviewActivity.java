package app.yingbing.pad;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import static app.yingbing.pad.Ui.*;

public final class PreviewActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        boolean wide=getIntent().getBooleanExtra("wide",true);
        setRequestedOrientation(wide?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        fullScreen(this);
        Prefs prefs=new Prefs(this);String pkg=prefs.selected();
        if(pkg.isEmpty()){finish();return;}
        Layout p=prefs.layout(pkg,wide);
        Editor editor=new Editor(this,p,false,edited->{
            if(edited!=null){
                prefs.save(pkg,edited);
                toast(this,wide?"横屏布局已保存":"竖屏布局已保存");
            }
            finish();
        });
        setContentView(editor);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,editor::back);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)fullScreen(this);}
}
