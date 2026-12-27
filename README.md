<p align="center">
  <img src="docs/glide.svg" width="100%" alt="轻触 Glide，一部安卓手机，一块全屏触控板">
</p>

# 轻触 Glide

把 Android 手机变成无线或有线触控板。单指移动光标，双指滚动页面，长按拖动文件。手机和平板共用一个 APK，打开右上角齿轮就能切换角色。

**[下载 Glide 3.2.1 APK](https://github.com/rover-bor/Glide-Touchpad/releases/download/v3.2.1/Glide-3.2.1.apk)**　·　[版本记录与校验文件](https://github.com/rover-bor/Glide-Touchpad/releases)　·　[从源码构建](#从源码构建)

适用于 Android 9 及以上版本。应用内不需要登录账号，触控数据在设备间传输。

| 全屏触控板 | 齿轮菜单 |
|:---:|:---:|
| ![横屏全屏点阵触控板，右上角为齿轮按钮](docs/touchpad.png) | ![连接、灵敏度、常亮和震动强度设置](docs/options.png) |
| 横竖屏跟随系统旋转，默认隐藏左右键 | 调节灵敏度、震动或打开独立按键 |

## 选哪种连接？

| 使用场景 | 推荐方式 | 接收端要求 |
|---|---|---|
| 用手机控制安卓平板 | **Wi-Fi Direct** | 两端都安装 Glide。跨应用操作需手动开启接收端手势服务 |
| 控制电脑或使用系统原生鼠标 | **蓝牙 HID** | 支持蓝牙鼠标即可。作为触控板的手机需支持 HID 设备模式 |
| 安卓设备之间用数据线连接 | **USB 直连** · 实验性 | 触控板端支持 USB 主机，接收端支持 AOA 2.0 HID |

## 第一次连接

### Wi-Fi Direct

1. 在两台设备安装同一个 APK，打开 Wi-Fi 和系统定位开关，按提示允许「附近设备」。无需连接同一路由器。
2. **平板**选择「接收端 → Wi-Fi Direct → 开始接收」。如需在其他应用操作，点「去开启」，在「已下载的应用 / Downloaded apps」中打开「Glide · Wi-Fi 触控」，再返回 Glide。想先试手感可以选「仅预览」。
3. **手机**点右上角齿轮，选择「触控板 → Wi-Fi Direct → 搜索接收端」，点选平板。平板出现系统邀请时，确认来自自己的手机再接受。
4. 核对两端配对码。只有两边完全一致时，才在平板允许控制。手机点「返回触控板」，在点阵上滑动即可。
5. 结束时点平板悬浮的「停止」。手机切到后台或设备锁屏后需要重新连接。

| 接收端 | 功能测试 |
|:---:|:---:|
| ![Wi-Fi Direct 已连接，右上角可停止](docs/receiver.png) | ![接收端记录指针轨迹、坐标和左右键及滚动次数](docs/test.png) |
| 「功能测试」就在连接按钮旁 | 图中已收到移动和左击，继续右击并向上、向下滑动即可完成五项测试 |

> **权限说明**　Wi-Fi 模式由接收端绘制指针，优先使用本机的系统箭头资源。无障碍服务可执行点按、滑动、拖动和返回，不请求读取窗口内容。仅向信任的设备授权。无需跨应用控制时，可以在系统设置中关闭该服务。仅预览时，指令只在 Glide 内显示和测试。

### 蓝牙 HID

- **第一次配对**　手机打开「齿轮 → 蓝牙 → 连接设备 → 添加新设备」。在电脑或平板的蓝牙设置中搜索手机，核对配对码后确认。
- **已经配对**　直接从「连接设备」列表选择目标。保持手机 Glide 在前台。
- **安卓接收端可选**　如果光标间歇性停顿，在平板的 Glide 中点「接收端 → 蓝牙 → 选择触控设备」，选中手机以维持双向连接。结束后停止该连接。

### USB 直连

用一根支持数据传输的线直接连接两台安卓设备。**让触控板端充当 USB 主机**，必要时在手机上打开 OTG 或在手机端使用 OTG 转接头。保持接收端解锁，然后在手机点「齿轮 → USB 直连 → 选择 USB 设备」，选中目标并允许 USB 访问。

接收端由系统处理鼠标报告，不需要 USB 调试或无障碍服务。此功能依赖接收设备实现 [Android Open Accessory 2.0 HID](https://source.android.com/docs/core/interaction/accessories/aoa2)，尚未完成两台设备有线直连的实机验证。

## 手势与设置

| 在触控板上操作 | 接收端效果 |
|---|---|
| 单指滑动 | 移动光标 |
| 单指轻点 | 左键点击 |
| 两指同时轻点 | 蓝牙、USB 发送右键，Wi-Fi 模式执行系统返回 |
| 两指上下滑动 | 滚动页面 |
| 长按后移动 | 拖拽。也可以打开「显示左右键」，按住左键再移动 |

右上角齿轮可调灵敏度、显示左右键，或选择关闭、轻、中、强四档震动。双指滚动震动默认关闭，反馈强度取决于设备和系统设置。两种角色都能单独设置前台屏幕常亮，默认开启，不会修改系统休眠时间。

## 排查与验证

- **已连接但看不到光标**　蓝牙模式下，保持 Glide 在前台，在接收端取消旧配对，再从 Glide 重新配对。Wi-Fi 模式下，检查是否只选择了预览，开启手势服务后重新连接。
- **搜不到平板**　先在平板点「开始接收」。检查 Wi-Fi、定位开关和附近设备权限。如果系统已有其他 Wi-Fi Direct 连接，先结束该连接。
- **不知道哪一步出了问题**　打开接收端「功能测试」，将光标移入点阵，分别左击、右击，再双指向上和向下滑动。测试页只记录右击，不会因右击退出。Wi-Fi 在此页检测收到的指令，蓝牙和 USB 检测系统派发的鼠标事件。

实测设备为 OPPO Find X8s 和 OPPO Pad Mini，系统为 ColorOS 17。蓝牙和 Wi-Fi Direct 均在接收端完成了五项操作测试。单次 5 GHz Wi-Fi Direct 测试的 20 个网络包均收到回复，平均往返 4.26 ms。该数值不包含手势处理与屏幕刷新时间，也不代表其他设备上的表现。

## 从源码构建

在 Windows 上准备 PowerShell、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME`，在仓库根目录执行以下命令。

```powershell
.\build.ps1
```

脚本会编译 Java 源码、运行鼠标报告测试、打包、签名并验证 `build\Glide.apk`。工具不在默认位置时可指定 `-BuildTools` 和 `-PlatformJar` 的绝对路径。构建过程无需 Gradle。

首次构建会在本机 `.build/` 生成独立签名密钥及密码。请妥善备份，切勿提交。自签版本与 Release 签名不同，不能直接相互覆盖安装。

| 源码 | 功能 |
|---|---|
| [Main.java](src/studio/glide/touch/Main.java) | 角色、全屏触控、手势设置、蓝牙 HID |
| [Direct.java](src/studio/glide/touch/Direct.java) · [Pairing.java](src/studio/glide/touch/Pairing.java) | Wi-Fi Direct、配对与 TLS 传输 |
| [Cable.java](src/studio/glide/touch/Cable.java) · [Frames.java](src/studio/glide/touch/Frames.java) | USB 鼠标与输入报告 |
| [CursorService.java](src/studio/glide/touch/CursorService.java) · [MouseIcon.java](src/studio/glide/touch/MouseIcon.java) | 手势执行、指针绘制 |
| [CheckPage.java](src/studio/glide/touch/CheckPage.java) · [FramesTest.java](tests/FramesTest.java) | 实机测试页与报告编码测试 |

反馈问题时请附设备型号、系统版本、连接方式以及测试页未通过的项目。请勿附配对码、密钥或含私人信息的截图。
