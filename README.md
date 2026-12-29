<img src="icon.svg" width="96" alt="YunJing icon">

# YunJing

基于 [GoGoGo（影梭）](https://github.com/ZCShou/GoGoGo) 二次开发的 Android 位置模拟与路线测试工具，遵循 GNU GPL v3.0。

[版本发布](https://github.com/Song-Hao-0522/YunJing/releases) · [问题反馈](https://github.com/Song-Hao-0522/YunJing/issues) · [天地图与地图 Key 说明](TIANDITU-MAP.md)

![YunJing 欢迎页](YunJing-Welcome.png)

在地图上选一个位置用悬浮摇杆移动，或按顺序点出一条路线让设备沿路线移动；也可以不加载地图，直接输入经纬度跑一段单程。适用于在自有或已获授权的测试设备上验证地图定位、轨迹绘制和速度变化。

## 功能特点

- **模拟位置移动**：前台服务注入 GPS 与 Network 测试位置，支持悬浮摇杆、路线自动行走、暂停与实时调速。
- **路线编辑与管理**：本地 WebView 交互编辑节点、后插点、撤销、重命名、复制、保存与历史管理。
- **坐标单程模式**：无需加载地图，直接输入 WGS84 经纬度序列按指定速度运行。
- **隐私与本地数据控制**：完整同意《用户协议》和《隐私政策》后才初始化百度地图与定位 SDK；支持撤回同意与一键清除本地数据。

## 第一次使用

支持 Android 8.1 及以上（minSdk 27），安装包包含 `arm64-v8a` 和 `x86_64`。正式包名（applicationId）为 `com.yunjing.app`，应用显示名为 **YunJing**，应用**不内置公共地图 Key**：首次使用地图功能时会弹出填写引导，填入你自己免费申请的天地图 Key 即可（「经纬度单程·无需地图」模式无需 Key）。

1. 安装 Release APK 并开启系统定位。进入手机 **设置 → 开发者选项 → 选择模拟位置信息应用**，选择 **YunJing**。App 已声明 `android.permission.ACCESS_MOCK_LOCATION`，若刚装完列表未刷新，重进设置或重启手机。
2. 打开 YunJing，阅读并同意用户协议和隐私政策。进入地图时允许定位权限；使用悬浮摇杆时允许「显示在其他应用上层」。
3. 点击 **进入应用**，在底部切换「位置」或「路线」。测试结束后停止模拟。

### 只想先试跑一段

欢迎页选择 **经纬度单程 · 无需地图**。输入 WGS84 坐标，每行一组，**经度在前、纬度在后**，用英文逗号分隔：

```text
116.390000,39.900000
116.390180,39.900000
116.390180,39.900135
```

速度填 `3` 米/秒，点击开始即可沿三点直线运动（向东再向北约 30 米）。

### 路线操作速查

| 操作 | 说明 |
| --- | --- |
| 加节点 | 在「路线」新建路线后按顺序点击地图，最多 512 个节点。 |
| 编辑 | 拖动节点，或选中节点后点新位置、「后插点」；支持撤销和节点删除。 |
| 保存与管理 | 保存后通过路线名 /「全部路线」管理、重命名、复制或删除。 |
| 调速 | 支持步行、跑步、骑车预设与 0.1–30 米/秒自定义速度；暂停时间不计入运动时间。 |

## 实现方式

- 地图渲染使用开源组件 **MapLibre GL Native**（BSD 2-Clause），底图加载**天地图**在线栅格瓦片（卫星影像 + 中文注记、矢量电子地图可切换），坐标统一为 **WGS84**（无火星坐标偏移）。真实位置蓝点由系统 `LocationManager` 提供（过滤模拟位置）。
- 模拟位置与地图解耦：路线插值（`RunPath`）和前台模拟服务（`ServiceGo`）通过系统 `LocationManager.addTestProvider` / `setTestProviderLocation` 注入位置。

## 从源码构建

环境要求：JDK 21、Gradle 8.13（wrapper 自带下载）、Android Gradle Plugin 8.12.1、Android SDK Platform **35** 与 Build Tools 36.0.0（`targetSdkVersion` 仍为 32）。

1. 在根目录 `local.properties` 配置 `sdk.dir=<你的 Android SDK 路径>`。
2. Release 签名与可选的内置天地图 Key 通过本地未提交文件注入（已被 `.gitignore` 忽略）：
   - `keystore.properties`（模板见 `keystore.properties.example`）
   - 无需 `secrets.properties`（应用不内置任何 Key，由用户在 App 内填写自己的 Key，详见 [TIANDITU-MAP.md](TIANDITU-MAP.md)）

```sh
# Debug
./gradlew.bat :app:assembleDebug
# Release（需配置签名）
./gradlew.bat :app:assembleRelease
# 运行本地单元测试（RunPath 插值与坐标序列）
./gradlew.bat :app:testReleaseUnitTest
# 路线编辑器脚本逻辑回归检查（需 Node.js）
node checks/editor6.cjs
```

输出路径：`app/build/outputs/apk/debug/` 与 `app/build/outputs/apk/release/`。缺少正式签名时 Release 构建会主动报错提示。

## 发布前真机验证清单

- 安装 Release APK，验证天地图瓦片加载（卫星图与矢量图切换）、真实定位蓝点、点击/长按选点、路线编辑与保存、模拟移动、暂停/调速和悬浮控制条。
- 在系统「开发者选项 → 选择模拟位置信息应用」中确认能列出并选中 **YunJing**。
- 在设置中点击「清除本地数据」，验证回到欢迎页并重新走同意流程、模拟服务停止。
- 同签名递增 `versionCode` 后覆盖升级，验证用户填写的 Key 生效、路线和历史记录保留。

## 开源许可、版权与来源

本项目基于 ZCShou 及贡献者的 [GoGoGo](https://github.com/ZCShou/GoGoGo)（上游提交 `2b2d6b1`）修改，遵循 [GNU GPL v3.0](LICENSE)。

- **原项目版权**：Copyright (C) ZCShou 及 GoGoGo 贡献者。
- **修改声明**：自 2026-12-29 起修改维护（包名与品牌改为 YunJing、内置 AK 与独立签名配置、路线/调速/单程模式等功能调整、图标与欢迎页改版、协议与隐私政策更新、模拟位置权限声明恢复等）。详见 [NOTICE](NOTICE)。
- **对应源码获取**：本仓库（应用内「设置 → 获取对应源码 / 开源许可与版权」亦可查看许可证全文与源码地址）。
- **第三方组件**：MapLibre GL Native 适用 BSD 2-Clause；OkHttp/Okio、Kotlin 标准库、XLog、AndroidX 与 Material 组件适用 Apache License 2.0（许可全文已随 App 打包在 `assets/LICENSE-THIRD-PARTY.txt`，可在设置许可弹窗中查看）。地图瓦片来自[天地图在线服务](https://www.tianditu.gov.cn/about/service)，适用天地图服务条款。
