package app.yingbing.pad;

import android.view.KeyEvent;
import static app.yingbing.pad.Layout.*;

/** A four-button profile for one game and controller, used only in landscape.
 * No event history. A profile is committed only by an explicit Save. */
final class FaceBinding {
    private String device="";
    private final int[] keys=new int[4],scans=new int[4];
    private int count,upOnly;
    int size(){return count;}
    boolean complete(){return count==4;}
    String description(int index){
        if(index>=count)return "待按下";
        return keys[index]+"/"+scans[index]+((upOnly&(1<<index))!=0?" ↑":"");
    }
    boolean hasReleases(){return upOnly!=0;}
    boolean learnedRelease(KeyEvent e,int id,boolean witnessedPair){
        int n=id-A;
        return complete() && n>=0 && n<4 && (witnessedPair||(upOnly&(1<<n))!=0) &&
            e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled() &&
            keys[n]==e.getKeyCode() && scans[n]==e.getScanCode() && device.equals(Controllers.hardware(e));
    }
    String add(KeyEvent event){
        return learn(event,false);
    }
    String addRelease(KeyEvent event){
        return learn(event,true);
    }
    private String learn(KeyEvent event,boolean onlyUp){
        if(complete()||!Controllers.controllerEvent(event) ||
                event.getAction()!=(onlyUp?KeyEvent.ACTION_UP:KeyEvent.ACTION_DOWN) ||
                event.isCanceled())return "请使用手柄键";
        int code=event.getKeyCode(),scan=event.getScanCode();
        int standard=Controllers.decode(event);
        if((standard>=LB && standard<=RIGHT) || code==KeyEvent.KEYCODE_BUTTON_MODE)
            return "请按对应的 A、B、X 或 Y，肩键和方向键保留原用途";
        String id=Controllers.hardware(event);
        if(count>0 && !device.equals(id))return "请使用同一只手柄";
        for(int i=0;i<count;i++)if(keys[i]==code && scans[i]==scan)return "这个键已经绑定到 "+NAMES[A+i];
        if(onlyUp)upOnly|=1<<count;
        device=id;keys[count]=code;scans[count]=scan;count++;return null;
    }
    int resolve(KeyEvent event){
        int normal=Controllers.decode(event);
        if(!complete() || normal>=LB || !device.equals(Controllers.hardware(event)))return normal;
        int code=event.getKeyCode(),scan=event.getScanCode(),byCode=-1,byScan=-1;
        for(int i=0;i<4;i++){
            if(keys[i]==code && scans[i]==scan)return A+i;
            if(scan>0&&scans[i]==scan)byScan=byScan==-1?A+i:-2;
            if(code>0&&keys[i]==code)byCode=byCode==-1?A+i:-2;
        }
        // A reconnect can preserve a vendor button number and change its
        // scan. A unique known scan takes priority over an alias. Never
        // turn an ambiguous code or scan into a guessed face button.
        if(byScan>=0)return byScan;
        if(byScan==-1&&byCode>=0)return byCode;
        return normal;
    }
    String encode(){
        if(!complete())return "";
        StringBuilder b=new StringBuilder(device);
        for(int i=0;i<4;i++)b.append('/').append(keys[i]).append('/').append(scans[i]);
        if(upOnly!=0)b.append('/').append(upOnly);
        return b.toString();
    }
    static FaceBinding decode(String encoded){
        FaceBinding profile=new FaceBinding();
        if(encoded==null||encoded.length()>200)return profile;
        String[] parts=encoded.split("/",-1);
        if((parts.length!=9&&parts.length!=10)||!parts[0].matches("pad[0-9a-f]{1,8}|port-?[0-9]{1,10}"))return profile;
        try{
            profile.device=parts[0];
            for(int i=0;i<4;i++){
                int k=Integer.parseInt(parts[i*2+1]),s=Integer.parseInt(parts[i*2+2]);
                if(k<0||s<0||(k==0&&s==0))return new FaceBinding();
                for(int j=0;j<i;j++)if(profile.keys[j]==k&&profile.scans[j]==s)return new FaceBinding();
                profile.keys[i]=k;profile.scans[i]=s;
            }
            if(parts.length==10){
                profile.upOnly=Integer.parseInt(parts[9]);
                if(profile.upOnly<1||profile.upOnly>15)return new FaceBinding();
            }
            profile.count=4;return profile;
        }catch(NumberFormatException invalid){return new FaceBinding();}
    }
}
