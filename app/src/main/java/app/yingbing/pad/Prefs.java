package app.yingbing.pad;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.Intent;

final class Prefs {
    static final String TRAINING=":training";
    final SharedPreferences store;
    Prefs(Context c){store=c.getSharedPreferences("layouts_v1",Context.MODE_PRIVATE);}
    private static String key(String pkg,boolean wide){return "layout/"+pkg+(wide?"/wide":"/tall");}
    void initialize(){
        SharedPreferences.Editor editor=store.edit().putBoolean("init",true);
        for(boolean wide:new boolean[]{false,true}){
            String name=key(TRAINING,wide);
            if(!store.contains(name)) editor.putString(name,new Layout(wide).encode());
        }
        editor.apply();
    }
    boolean initialized(){return store.getBoolean("init",false);}
    boolean windowMode(String pkg){
        // Prior to Android 16, some system images cancel injected strokes when
        // any observed generic motion reaches the accessibility input filter.
        return store.getBoolean("windowMode/"+pkg,android.os.Build.VERSION.SDK_INT<36);
    }
    void windowMode(String pkg,boolean active){store.edit().putBoolean("windowMode/"+pkg,active).apply();}
    // Pick an explicit receiver for both orientations without touching the
    // user's saved button calibration, directional fallback or layout.
    void chooseReceiver(String pkg,boolean window){
        store.edit().putBoolean("windowMode/"+pkg,window).remove("land/direct/"+pkg).apply();
    }
    boolean faceTap(String pkg){return store.getBoolean("faceTap/"+pkg,false);}
    void faceTap(String pkg,boolean on){store.edit().putBoolean("faceTap/"+pkg,on).apply();}
    boolean direct(String pkg){return store.getBoolean("land/direct/"+pkg,false);}
    boolean directions(String pkg){return store.getBoolean("land/hat/"+pkg,false);}
    String bindings(String pkg){return store.getString("land/pad/"+pkg,"");}
    void saveInput(String pkg,boolean direct,boolean hat,String map){
        store.edit().putBoolean("land/direct/"+pkg,direct).putBoolean("land/hat/"+pkg,hat)
                .putString("land/pad/"+pkg,map).apply();
    }
    String selected(){return store.getString("selected","");}
    void select(String pkg){store.edit().putString("selected",pkg).apply();}
    Layout layout(String pkg,boolean wide){
        return Layout.decode(store.getString(key(pkg,wide),null),wide);
    }
    boolean configured(String pkg, boolean wide) {return store.contains(key(pkg,wide));}
    void save(String pkg,Layout p){store.edit().putString(key(pkg,p.wide),p.encode()).apply();}
    static boolean allowed(Context c, String pkg) {
        if(pkg==null || pkg.isEmpty() || pkg.equals(c.getPackageName()) || pkg.equals("android")
                || pkg.equals("com.android.systemui") || pkg.equals("com.android.settings")
                || pkg.endsWith(".permissioncontroller") || pkg.endsWith(".packageinstaller")
                || pkg.contains(".settings.") || pkg.endsWith(".settings")) return false;
        PackageManager pm=c.getPackageManager();
        try {
            ApplicationInfo ai=pm.getApplicationInfo(pkg,0);
            if (!ai.enabled || pm.getLaunchIntentForPackage(pkg)==null) return false;
            Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg);
            return pm.queryIntentActivities(home,0).isEmpty();
        } catch(PackageManager.NameNotFoundException | SecurityException e) {return false;}
    }
}
