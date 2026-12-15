package app.yingbing.pad;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.hardware.input.InputManager;
import android.content.Context;
import java.util.ArrayList;
import static app.yingbing.pad.Layout.*;

final class Controllers {
    static boolean pad(InputDevice d){
        return d!=null && !d.isVirtual() && d.isEnabled() &&
                (d.supportsSource(InputDevice.SOURCE_GAMEPAD)||d.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }
    static ArrayList<InputDevice> connected(Context c) {
        ArrayList<InputDevice> devices=new ArrayList<>();
        InputManager manager=c.getSystemService(InputManager.class);
        for(int id:manager.getInputDeviceIds()){
            InputDevice device=manager.getInputDevice(id);
            if(pad(device)) devices.add(device);
        }
        return devices;
    }
    private static int scanFace(int scan){
        // AOSP Generic.kl / Linux BTN_SOUTH, EAST, NORTH, WEST.
        switch(scan){
            case 304:return A;
            case 305:return B;
            case 307:return X;
            case 308:return Y;
            default:return -1;
        }
    }
    static boolean controllerEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(KeyEvent.isGamepadButton(k))return true;
        boolean explicit=e.isFromSource(InputDevice.SOURCE_GAMEPAD)||e.isFromSource(InputDevice.SOURCE_JOYSTICK);
        boolean linuxFace=scanFace(e.getScanCode())>=0;
        InputDevice d=explicit?null:e.getDevice();
        if(!explicit && !pad(d) && !(linuxFace && e.getDeviceId()>=0 && e.isFromSource(InputDevice.SOURCE_KEYBOARD)))return false;
        // Never learn arbitrary text, phone navigation or volume keys.
        switch(k){
            case KeyEvent.KEYCODE_UNKNOWN: return e.getScanCode()>0;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BACK:return explicit||linuxFace;
            case KeyEvent.KEYCODE_A:case KeyEvent.KEYCODE_B:case KeyEvent.KEYCODE_X:case KeyEvent.KEYCODE_Y:
                return explicit||linuxFace||(pad(d)&&d.getKeyboardType()!=InputDevice.KEYBOARD_TYPE_ALPHABETIC);
            case KeyEvent.KEYCODE_SPACE:case KeyEvent.KEYCODE_C:case KeyEvent.KEYCODE_Z:
            case KeyEvent.KEYCODE_1:case KeyEvent.KEYCODE_2:case KeyEvent.KEYCODE_3:case KeyEvent.KEYCODE_4:
                return explicit;
            case KeyEvent.KEYCODE_DPAD_UP:case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:case KeyEvent.KEYCODE_DPAD_RIGHT:return true;
            default:return false;
        }
    }
    static String hardware(KeyEvent event){
        InputDevice d=event.getDevice();
        if(d==null)return "port"+event.getDeviceId();
        String descriptor=d.getVendorId()+"/"+d.getProductId()+"/"+d.getDescriptor();
        return "pad"+Integer.toHexString(descriptor.hashCode());
    }
    static String codes(KeyEvent e){return "键码 "+e.getKeyCode()+"  ·  扫描码 "+e.getScanCode();}
    static int button(KeyEvent e){
        if(!controllerEvent(e))return -1;
        return decode(e);
    }
    static int decode(KeyEvent e){
        int k=e.getKeyCode();
        // Standard Android gamepad codes are authoritative on devices with
        // dedicated key layouts. Consult scan codes only for aliases.
        if(!KeyEvent.isGamepadButton(k)||k>=KeyEvent.KEYCODE_BUTTON_1){
            int face=scanFace(e.getScanCode());
            if(face>=0)return face;
        }
        switch(k){
            case KeyEvent.KEYCODE_BUTTON_A:case KeyEvent.KEYCODE_BUTTON_1:case KeyEvent.KEYCODE_A:return A;
            case KeyEvent.KEYCODE_BUTTON_B:case KeyEvent.KEYCODE_BUTTON_2:case KeyEvent.KEYCODE_B:return B;
            case KeyEvent.KEYCODE_BUTTON_X:case KeyEvent.KEYCODE_BUTTON_3:case KeyEvent.KEYCODE_X:return X;
            case KeyEvent.KEYCODE_BUTTON_Y:case KeyEvent.KEYCODE_BUTTON_4:case KeyEvent.KEYCODE_Y:return Y;
            case KeyEvent.KEYCODE_BUTTON_L1: return LB;
            case KeyEvent.KEYCODE_BUTTON_R1: return RB;
            case KeyEvent.KEYCODE_BUTTON_L2: return LT;
            case KeyEvent.KEYCODE_BUTTON_R2: return RT;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return L3;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return R3;
            case KeyEvent.KEYCODE_BUTTON_START: return START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return SELECT;
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            default: return -1;
        }
    }
    static boolean axes(MotionEvent e){
        return e.isFromSource(InputDevice.SOURCE_JOYSTICK) && e.getActionMasked()==MotionEvent.ACTION_MOVE;
    }
    private static boolean has(InputDevice d,int axis){
        return d!=null && d.getMotionRange(axis,InputDevice.SOURCE_JOYSTICK)!=null;
    }
    static void read(MotionEvent e,PadState p,boolean alternate){
        InputDevice d=e.getDevice();
        boolean rx=has(d,MotionEvent.AXIS_RX)&&has(d,MotionEvent.AXIS_RY);
        boolean z=has(d,MotionEvent.AXIS_Z)&&has(d,MotionEvent.AXIS_RZ);
        boolean useRX=alternate || (!z && rx);
        p.axes(e.getAxisValue(MotionEvent.AXIS_X),e.getAxisValue(MotionEvent.AXIS_Y),
               e.getAxisValue(useRX?MotionEvent.AXIS_RX:MotionEvent.AXIS_Z),
               e.getAxisValue(useRX?MotionEvent.AXIS_RY:MotionEvent.AXIS_RZ),
               e.getAxisValue(MotionEvent.AXIS_HAT_X),e.getAxisValue(MotionEvent.AXIS_HAT_Y),
               Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER),e.getAxisValue(MotionEvent.AXIS_BRAKE)),
               Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER),e.getAxisValue(MotionEvent.AXIS_GAS)));
    }
}
