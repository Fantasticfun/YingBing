package app.yingbing.pad;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static app.yingbing.pad.Ui.*;

public final class HelpActivity extends Activity {
    private LinearLayout page;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);page=page(this);title(this,page,"使用说明");
        item("1  连接手柄","使用蓝牙或 USB 连接，切到安卓手柄模式。在首页点「检测手柄」，可切换横竖屏，对比按同一键时的键码和扫描码。检测本身不需要授权。");
        item("2  一键初始化","点「一键初始化」，在系统无障碍的已安装或已下载应用中开启「映柄 · 手柄映射」，再返回首页。若开关变灰，仅在信任此安装包时，到应用信息的更多菜单中允许受限制的设置。部分厂商会限制此操作。");
        add(page,compact(this,"查看映柄的应用信息",WASH,GREEN,v->open(this,new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))),8);
        item("3  先验证触控","进入「触控练习场」，点「运行自检」。它会在练习场内模拟左右摇杆和 A 键，再根据实际收到的触点判断结果。自检通过后，再用手柄尝试同时按键和推杆。");
        item("4  对齐游戏键位","选择游戏并点「启动映射」。点屏幕边缘的手柄图标，选「编辑布局」。把 LS 拖到游戏左摇杆中心，把 A、B 等拖到目标按钮上，再保存。悬浮图标可拖到另一侧。点 ⇅ 能挪开工具栏。");
        item("摇杆与按键","轻点圆圈可微调坐标。默认按多久就触摸多久。可将单键设为只点按一次。十字键默认控制左摇杆，可在「按键」里切成四个独立触点。LB / RB 对应 L1 / R1，LT / RT 对应 L2 / R2。");
        item("调整视角与漂移","在「参数」中设置摇杆半径和死区。摇杆回中仍在移动时调大死区。右摇杆可切换连续滑动视角，也可切换备用轴。横屏、竖屏和不同游戏的布局独立保存。");
        item("偶尔进游戏收不到 ABXY","先选「悬浮接收」。进入游戏按 A，点开小球看「本局四键次数」。如果 A 没增加，请点「恢复输入」再试。若原先使用横屏直收，恢复时本局会给 ABXY 加上系统收键，右上显示「四键双收」。摇杆和其他键仍由窗口接收。");
        item("系统接收没有小球","从首页选择「系统接收」后再点「启动映射」。看到「等」说明尚未确认目标游戏，映柄不会发送触摸。先轻点游戏里的按钮，仍在等待时可点「等」选择重新进入或用悬浮接收重试。");
        item("横屏键名不对","点小球 → 横屏按键识别，试按 A 和 LB。能看到键码时，点「开始识别」并依次按下、松开 A、B、X、Y，点「保存」。识别期间不向游戏发送手势。切换手柄或蓝牙模式后可重新识别。");
        item("只收到松开","数字旁的 ↑ 表示识别时只收到松开。已保存的四键若本次曾正常按下和松开，之后偶尔漏掉按下信号也能凭匹配的松开信号补一次点击。只有松开事件时无法还原长按。");
        item("只有肩键有数字","试另一种官方支持的连接模式，或在首页「横屏按键」勾选「十字键代替 ABXY」。下、右、左、上对应 A、B、X、Y。左摇杆仍可控制移动。关闭即可恢复原十字键。窗口直收会占用焦点，如果游戏暂停请关闭。");
        item("怎么看按键结果","小球短暂显示键名。黄色代表收到，绿色代表系统已完成触摸派发，红色代表中断或按键未启用，问号代表收到未识别的手柄键。点小球看上次结果，选「显示落点」查看坐标。绿灯不能证明游戏已响应。");
        item("单次点按","若已对齐仍不生效，在首页「ABXY 触摸方式」选「单次点按」，也可以点小球菜单的「ABXY · 随布局」切换。这会为每次按下发送一次 72 毫秒点击。需要长按时切回「随布局」，原有单键设置会恢复。");
        item("手柄输入方式","悬浮接收由悬浮窗接收摇杆，由窗口与系统共同接收按键，可能让游戏失去焦点。若游戏自动暂停，切到保留游戏焦点的系统接收。首页或小球菜单选定模式后，横竖屏一起生效，会关闭单独的横屏窗口直收。四键绑定和布局不变。");
        item("暂停或关闭","悬浮菜单可暂停或结束。切出游戏会暂停，两分钟内切回同一游戏可恢复。锁屏或回到映柄首页会结束本次映射。可在系统设置随时关闭服务。");
        add(page,compact(this,"打开系统无障碍设置",WASH,GREEN,v->open(this,new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),8);
        item("常见限制","请使用主屏全屏模式。若游戏原生支持手柄，建议先用游戏自带设置。系统一次只允许一个无障碍服务过滤按键。手指与模拟触摸可能互相中断。部分游戏不接受模拟触控或限制映射工具，请先查看游戏规则。");
        item("权限与隐私","映柄在本机保存所选应用的包名、布局、接收设置和你主动保存的四键绑定（含手柄标识摘要）。启动映射后，根据窗口事件的包名判断游戏是否在前台。只处理匹配的手柄输入，不记录键入内容，不申请读取窗口内容、录屏或网络权限。");
        item("关于映柄  1.0.3","独立改编版，采用 MIT 许可。多点触控逻辑改编自 zxt-dev/KeyMapper 的 TouchEngine.kt，新增安卓 14 手柄轴输入、中文初始化、编辑器和练习场。与上游项目无隶属关系。");
        add(page,compact(this,"查看开源许可",LITE,GREEN,v->license()),10);
    }
    private void item(String title,String body){
        LinearLayout p=card(this);add(p,text(this,title,17,INK,true),0);
        TextView t=text(this,body,14,SUB,false);t.setLineSpacing(dp(this,3),1.1f);
        add(p,t,9);add(page,p,13);
    }
    private void license(){
        try(InputStream in=getAssets().open("LICENSE.txt")){
            String s=new String(in.readAllBytes(),StandardCharsets.UTF_8);
            new android.app.AlertDialog.Builder(this).setTitle("MIT License").setMessage(s).setPositiveButton("关闭",null).show();
        }catch(IOException ex){toast(this,"无法读取许可");}
    }
}
