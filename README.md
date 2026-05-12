# 点评免费试助手

这是一个 Android 无障碍辅助 APK。仓库根目录已经放好了可直接安装的 APK：

```text
dianping-mianfeishi-debug.apk
```

## 直接安装

手机打开 USB 调试后，在电脑上运行：

```powershell
adb install -r .\dianping-mianfeishi-debug.apk
```

如果电脑上还没有配置 `adb`，也可以直接把 `dianping-mianfeishi-debug.apk` 传到手机里，用系统文件管理器安装。

## 第一次使用

1. 安装 APK。
2. 打开 `点评报名助手`。
3. 点 `无障碍设置`。
4. 在系统无障碍设置里启用 `点评报名助手`。
5. 回到 App。
6. 选择 `user0 主空间` 或 `user999 分身`。
7. 按需要修改 `最大报名数`。
8. 点 `开始`。
9. App 会自动打开对应的大众点评实例。
10. 进入或确认停留在大众点评免费试页面后，助手会开始识别并点击页面上的 `免费抽`。

## 停止方式

- 回到助手 App 点 `停止`。
- 达到最大报名数后自动停止。
- 连续失败达到阈值后自动停止。
- 关闭系统无障碍服务。

## 当前行为

- 只在前台包名是 `com.dianping.v1` 时执行动作。
- 只点击精确识别到的 `免费抽`。
- 右下角风险区域的 `免费抽` 会跳过，避免误点悬浮的“回到顶部”按钮。
- 找不到 `免费抽` 时只下拉，不点击 `免费试` 或固定兜底坐标。
- 下拉距离带随机变化，等待时间控制在 1 秒以内。
- App 离线运行，不使用网络 API。

## 从源码构建

需要：

- JDK 17 或更新版本。
- Android SDK API 35。
- Gradle，或设置 `GRADLE_BIN` 指向 Gradle 可执行文件。

PowerShell：

```powershell
$env:ANDROID_SDK_ROOT = "D:\path\to\android-sdk"
.\build_debug.ps1
```

构建输出：

```text
app/build/outputs/apk/debug/app-debug.apk
```
