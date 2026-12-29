# YunJing 地图服务与天地图 Key 说明

[返回使用说明](README.md)

YunJing 使用开源地图渲染组件 **MapLibre GL Native**（BSD 2-Clause 许可证）加载 **天地图** 在线栅格瓦片（卫星影像与矢量电子地图），真实位置蓝点使用 Android 系统定位。地图引擎与模拟定位服务完全解耦：模拟位置由 `ServiceGo` 通过系统模拟位置接口注入 WGS84 坐标。

## Key 的两种使用方式

应用支持「内置默认 Key」与「用户自定义 Key」并存，**设置中填写的自定义 Key 优先于内置默认 Key**：

| 方式 | 适用场景 | 配置方法 |
| --- | --- | --- |
| 内置默认 Key | 维护者自己分发或测试 | 在项目根目录 `secrets.properties`（已 `.gitignore`）写入 `TIANDITU_KEY=你的Key` 后构建，Key 仅打进安装包，不进入源码仓库 |
| 自定义 Key（推荐用于公开分发） | 其他用户各用自己的配额，避免共享 Key 泄露或挤占额度 | 用户在 App「设置 → 地图服务 → 天地图 Key（自定义）」中填入自己的 Key；清空则恢复默认 Key |

## 其他用户如何申请自己的 Key

1. 打开 [天地图控制台](https://console.tianditu.gov.cn/api/key) 注册并免费认证为个人开发者。
2. 创建新应用，应用类型选 **「安卓端」**：
   - **包名**：与本软件安装包一致（官方 Release 包为 `com.yunjing.app`，自编译用户以 App 内「本机安全码」显示的为准）。
   - **发布版 SHA1**：必须填**你要安装的那个 APK 的实际签名证书 SHA1**。在 App「设置 → 地图服务 → 本机安全码（包名与签名 SHA1）」中可直接查看并一键复制（Release 包和 Debug 包签名不同）。
3. 将申请到的 `tk`（Key）填入 App 的「天地图 Key（自定义）」，重新进入地图页面生效。

这样每个用户使用的是**自己账号名下的 Key**，不存在把维护者个人 Key 转交给第三方的问题，也不会挤占他人的每日调用配额。

## 使用天地图的注意事项

- 请遵守 [天地图服务条款](https://www.tianditu.gov.cn/about/service)：个人开发者有每日调用配额；不得出售/出租地图数据，不得遮挡天地图版权与审图标识，不得批量抓取瓦片建库。
- 本地 `keystore.properties`（Release 签名）与 `secrets.properties`（可选默认 Key）均由 `.gitignore` 忽略，切勿提交到公开仓库。
- 缺少 Release 签名配置时无法构建 Release；`TIANDITU_KEY` 留空也可正常编译，由用户在设置中填写 Key 后使用（坐标单程模式无需地图 Key）。
