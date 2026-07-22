# DPI 一键切换 APK

这个 APK 用本机保存 DPI 预设，点击预设后执行 `wm density` 切换显示密度。

首次安装后需要在电脑执行一次：

```powershell
adb shell pm grant com.codex.dpitool android.permission.WRITE_SECURE_SETTINGS
```

之后可直接在手机 App 内一键切换、保存、删除预设，或恢复系统默认 DPI。
