# 来源与许可

映柄 1.0.3（app.yingbing.pad）以 MIT 许可提供源代码。这是本地构建的独立改编版，使用自己的界面、包名和签名。与上游作者没有隶属关系。

## 使用的上游代码

- 项目为 [zxt-dev/KeyMapper](https://github.com/zxt-dev/KeyMapper)，上游作者为 zxt-dev。
- 对照的提交为 [4dcc9ba68caf7ec9a3da311c6d4103ce5d431bb2](https://github.com/zxt-dev/KeyMapper/tree/4dcc9ba68caf7ec9a3da311c6d4103ce5d431bb2)。
- [TouchEngine.kt](https://github.com/zxt-dev/KeyMapper/blob/4dcc9ba68caf7ec9a3da311c6d4103ce5d431bb2/app/src/main/java/com/zxt/keymapper/TouchEngine.kt) 中的多触点调度思路和实现移植到了 Contacts.java 和 TouchEngine.java。移植后增加了触点排序、延迟插入新触点、等待抬起确认、处理连续按键和静止时停止派发等逻辑。
- 许可原文见 [上游 LICENSE](https://github.com/zxt-dev/KeyMapper/blob/4dcc9ba68caf7ec9a3da311c6d4103ce5d431bb2/LICENSE)。本项目根目录 LICENSE 和 APK 中的 assets/LICENSE.txt 均保留了原作者的 MIT 版权声明。

## 其他代码

安卓手柄轴输入、按键路由、悬浮接收与系统接收、中文界面、图标和手柄图、游戏选择、布局编辑器、触控练习场以及测试由本次改编提供。映柄没有集成上游的宏、鼠标模式或常驻通知服务。

APK 仅调用 Android 平台提供的公共接口，未打包第三方运行库。框架测试使用 JUnit、Robolectric 和 Android 平台测试镜像。测试代码中的系统内部类只在电脑端使用。测试依赖由开发者按需获取，不属于 APK 的一部分。

## 平台说明

- [安卓手柄输入规范](https://developer.android.com/games/sdk/game-controller/controller-input)
- [Android 按键序列、重复与取消](https://developer.android.com/reference/android/view/KeyEvent)
- [无障碍按键过滤回调](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#onKeyEvent(android.view.KeyEvent))
- [无障碍窗口及焦点事件](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent)
- [Android 通用键位表和手柄扫描码](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/data/keyboards/Generic.kl)
- [当前窗口尺寸](https://developer.android.com/reference/android/view/WindowManager#getCurrentWindowMetrics())
- [屏幕变化回调](https://developer.android.com/reference/android/hardware/display/DisplayManager.DisplayListener#onDisplayChanged(int))
- [无障碍服务生命周期与手势派发](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
- [安卓 14 摇杆事件来源配置](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#setMotionEventSources(int))
- [连续触摸笔画](https://developer.android.com/reference/android/accessibilityservice/GestureDescription.StrokeDescription#continueStroke(android.graphics.Path,long,long,boolean))
- [受限制的设置说明](https://support.google.com/android/answer/12623953?hl=zh-Hans)
