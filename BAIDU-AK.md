# YunJing · 百度地图 SDK 与 AK 说明

[返回使用说明](README.md)

YunJing的地图展示和真实定位使用百度 Android 地图 SDK 与定位 SDK，**应用已内置维护者的百度 AK**，普通用户无需申请或填写 AK。地点搜索、逆地理编码和检索 SDK 已从项目中移除。

## 当前百度配置

| 项目 | 值 |
| --- | --- |
| 应用类型 | Android 应用（Android SDK） |
| 程序包名（applicationId） | `com.yunjing.app` |
| 发布版 SHA1 | `56:2F:0B:EE:FE:1B:59:09:75:F2:47:94:D6:74:DE:B1:EF:C6:FF:A2` |
| 启用的服务 | Android 地图 SDK、Android 定位 SDK |
| 不需要的服务 | 地图 SDK 地址输入提示、地图 SDK 逆地理编码、地点检索等 |

在[百度地图开放平台控制台](https://lbsyun.baidu.com/apiconsole/key) → **应用管理 → 我的应用** 中编辑对应的 Android SDK 应用：

- **程序包名** 填 `com.yunjing.app`
- **发布版 SHA1** 填上表指纹
- 如果控制台只有一个安全码输入框，粘贴整行：

```text
56:2F:0B:EE:FE:1B:59:09:75:F2:47:94:D6:74:DE:B1:EF:C6:FF:A2;com.yunjing.app
```

以后安装调试版时，可以在同一 AK 的“开发版 SHA1”里填调试证书 SHA1，包名保持 `com.yunjing.app`。

## 维护者更换 AK

真实 AK 不写进源码，也不提交到 Git：

1. 在项目根目录本地创建 `secrets.properties`（`.gitignore` 已忽略该文件），填写：

```properties
MAPS_API_KEY=你的百度AndroidSDK_AK
```

2. 根目录的 `secrets.properties.example` 只是占位说明，不要把自己的真实 AK 填进去提交。
3. 构建时 `app/build.gradle` 会把 AK 写入 `BuildConfig.MAPS_API_KEY`，应用在用户完整同意隐私政策后才初始化百度 SDK。
4. AK 会被打包进 APK，无法做到绝对不可见；请使用专门账号申请、只开通地图和定位服务的 AK。一旦泄露，立即到百度控制台删除或更换 AK。

## 正式签名

正式签名由项目根目录**本机未提交**的 `keystore.properties` 提供（`.gitignore` 已忽略该文件），模板见 `keystore.properties.example`。密钥库和密码应离线单独备份，不要放进仓库或截图外传。缺少 `keystore.properties` 时 Release 构建不会自动签名。

## 自行构建

在仓库根目录执行：

```sh
# Windows
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

Release APK 输出在 `app/build/outputs/apk/release/`。安装包使用的包名、签名指纹应与百度控制台登记的一致，否则百度地图会鉴权失败或空白。
