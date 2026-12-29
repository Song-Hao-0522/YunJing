# 云径协作交接

当前基线为 1.12.3-local.11（1133），仅完成 Debug 构建。保持现有界面和单程路线交互，未决定是否统一使用维护者的 AK。仓库内无可直接使用的 AK 或签名私钥。

## 接手先验证

1. 按 [README](README.md#从源码构建) 构建。自行编译的调试签名通常不同，先运行 `gradlew.bat :app:signingReport`，用实际 SHA1 和 applicationId 申请 AK。现有复制按钮只对应原测试证书。
2. 在 MuMu 和真机上分别检查普通地图、搜索、长按选点和普通单击。此版删掉了 MainActivity.recordCurrentLocation 的 Web 逆地理编码请求和 OkHttp 依赖。保存、单点启动和传送现在直接写本地历史。长按通过 SDK 获取地址，搜索用地点名称，普通空白处点选无名称时用坐标。
3. 长按 A 后马上点 B，确认不会串地址。核对保存、传送、历史重选的点和坐标。检查长按返回坐标的精度差是否导致弹窗不出现。在代理或控制台核对没有新增 Web 逆地理编码请求。不要上传带 AK 或位置的日志。
4. 建三点折线路线，编辑、删除、撤销、保存、重开，检查编号顺序、调速、暂停和终点停止。复查 MuMu 普通图网格空白，记录设备、网络、缩放级别和 SDK 错误码，真机对照。尚未认定原因。

## 发布前修改

- **签名和升级**　当前 applicationId 为 `com.zcshou.gogogo.localrun`，正式包名待确定。WelcomeActivity.MCODE 写死了调试指纹，改为读取实际安装证书和包名，同步更新密钥说明。创建并离线备份发布签名，验证 Release 混淆、安装和同签名递增版本覆盖后 AK、路线、历史保留。换包名会成为独立应用，原调试版不能直接用另一证书覆盖。
- **隐私和权限**　替换 strings.xml 中绝对化的数据声明及与 GPL 不一致的限制，保留上游版权。列出百度 SDK、使用目的、位置和设备信息、存储期限、清除方式和私下联系渠道，链接[百度隐私政策](https://lbsyun.baidu.com/docs/pcsa/compliance/openprivacy)。修复 WelcomeActivity 取消同意未持久化的问题，复查 GoApplication 初始化、撤回后的停止及冷启动。清理坐标日志，逐项评估后台定位、手机状态、存储、Wi-Fi 修改、系统日志和系统设置权限。
- **发布渠道**　私有仓库的 Issues 和 Releases 只对有权限的人可用。公开前核对 GPL 对应源码和百度 SDK 的分发许可，不公开个人密钥、签名文件或真实路线。

## 百度服务待核实

[官方配额答疑](https://lbsyun.baidu.com/faq/details?id=2294&title=2597) 对 Android 地图和定位 SDK 给出不限制日配额的总体说明，仍有并发限制。[权益表](https://lbsyun.baidu.com/solutions/privilege) 的 Web API 限额不能直接套给 Android SDK。

- 在测试 AK 控制台分别记录操作前后的服务计数。对照 [SuggestionSearch](https://lbsyun.baidu.com/docs/android/androidsdk/guide/search/suggestion) 输入提示和 [GeoCoder](https://lbsyun.baidu.com/docs/android/androidsdk/guide/search/geo) 长按逆地理编码，确认各自每日额度、并发和超限行为。检查逐字输入和提交是否产生重复请求，必要时加防抖。
- 向百度确认同一包名和签名由不同用户各自申请 AK 是否允许，或由维护者统一提供 AK 的授权和限额。按[服务条款](https://lbsyun.baidu.com/docs/pcsa/law/open/law)核实，勿通过多账号叠加配额。当前继续手动填写，不内置共享 AK。

## 本次验证范围

本机 Gradle 8.13 离线 assembleDebug 成功。以下两个检查通过，覆盖路线调速、转弯、到达、编辑撤销和存储失败回滚。OrderCheck.java 为需要额外轨迹样本的工具。本版尚未做设备回归或正式签名验证。

```sh
javac -encoding UTF-8 -d build/checks app/src/main/java/com/zcshou/service/RunPath.java checks/SpeedTest.java
java -cp build/checks SpeedTest
node checks/editor6.cjs
```
