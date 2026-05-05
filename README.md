# MiPad5ColorSet

`MiPad5ColorSet` 是一个面向小米平板 5 / Android 13 的轻量级屏幕调色工具，提供简洁的本地界面，用于调节系统亮度和基于 `SurfaceFlinger` 的临时色彩矩阵。

## 功能

- 屏幕亮度调节：优先使用 `WRITE_SETTINGS`，无该权限时尝试通过 root 执行 `cmd display set-brightness`
- 色彩参数调节：对比度、饱和度、色彩明度、色调、伽马近似
- 色域切换：系统管理、`sRGB`、`Display P3`、`Native`
- 配置持久化：成功应用后保存上次成功的色彩参数，重新打开 app 时自动读回界面
- 色彩恢复：一键恢复中性色彩矩阵和系统管理色域

## 工作边界

- 普通权限下只保证亮度调节可靠可用
- 色彩矩阵和色域切换需要 Magisk / root 授权
- app 不写 `persist.*`、不写 `/sys`、不修改系统分区、不开机自启动
- 底层 `SurfaceFlinger` 色彩矩阵本身不是系统持久配置；app 持久化的是用户上次成功应用的配置，系统重启后可重新点“应用”下发
- 伽马为矩阵近似，不是硬件 LUT 或真正的非线性 gamma 曲线

## 目录说明

- `app/`：Android 源码与资源
- `build.ps1`：一键构建脚本

## 环境要求

- Windows PowerShell 5.1 或更高版本
- 网络可用时，`build.ps1` 会在缺少依赖时自动下载：
  - Microsoft Build of OpenJDK 17.0.15
  - Android Platform `android-35`
  - Android Build-Tools `35.0.0`
- 如果本机已配置 `JAVA_HOME` 和 `ANDROID_SDK_ROOT`，脚本会优先使用本机环境

## 构建方式

在仓库根目录运行：

```powershell
.\build.ps1
```

首次在空仓库构建时，脚本会自动把构建依赖下载到本地 `dev/` 目录；该目录属于本地缓存，不纳入版本控制。

构建完成后输出：

```text
build\MiPad5ColorSet-debug.apk
```

## 安装与使用

如果需要通过 `adb` 安装，可自行准备 Android Platform-Tools，然后执行：

```powershell
adb install -r .\build\MiPad5ColorSet-debug.apk
adb shell appops set com.example.mipadcolorset WRITE_SETTINGS allow
adb shell am start -n com.example.mipadcolorset/.MainActivity
```

使用说明：

1. 打开 app 后先调整所需参数
2. 仅改亮度时不需要 root
3. 调整对比度、饱和度、明度、色调、伽马或色域时，点击“应用”会请求 Magisk 授权
4. 点击“恢复色彩”可恢复到中性色彩配置

## 开源声明

本项目采用 [MIT License](./LICENSE) 开源。

本项目与 Xiaomi、MIUI、Android 官方均无隶属关系，仅用于设备本地调色实验与个人使用场景。
