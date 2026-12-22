# 远舵 · Harness Remote Android

面向 Android 手机和平板的 DeepSeek Harness 非官方远程客户端。通过既有 SSH 服务及受限服务器配对工具连接 Harness 的本地 Web UI，无需将 Harness 的 Web 端口开放到公网。

<img src="docs/yuanduo-icon-preview.png" width="220" alt="远舵图标设计预览">

## 下载

**v0.5.0 · Android 10+（测试版）**

- [下载最新版 APK](https://github.com/lan0980/Harness-Remote-Android/releases/download/v0.5.0/HarnessRemote-0.5.0.apk)
- [备用直接下载](https://raw.githubusercontent.com/lan0980/Harness-Remote-Android/main/releases/v0.5.0/HarnessRemote-0.5.0.apk)
- [服务器配对工具 0.2.0](https://raw.githubusercontent.com/lan0980/Harness-Remote-Android/main/releases/v0.5.0/HarnessRemote-Pair-Server-0.2.0.zip)
- [SHA-256 校验](releases/v0.5.0/SHA256SUMS.txt) · [Releases](https://github.com/lan0980/Harness-Remote-Android/releases)

## 功能
- 中文应用名称和简洁方向舵图标，手机与平板共用 APK；登录后默认全屏，返回键打开连接菜单。
- 一次性配对码（5 分钟有效），支持粘贴及直接从 TXT 导入；每台设备独立密钥，可撤销。
- 通过已有 SSH 连接与限定服务器操作访问 Harness；不新增公网监听端口。
- 前台间隔六小时检查 GitHub 版本记录；新版弹窗跳转官方项目 Release 页面，由用户确认下载安装。返回菜单或连接页可手动检查更新。
- 0.5 新增前台网站认证检测与自动退避重连；配套可选服务器自动同步任务，不削弱原认证，不重新配对。
- [服务端自动同步说明](server/autosync/README-ZH.md)
- 0.3 起固定包名与发行签名；0.4 以原包名、同证书及递增 versionCode 发布，原地升级应保留配对数据（不卸载、不清除数据）。0.2 首次切换仍需重新配对。

## 部署与构建
查看 [服务器安装说明](SERVER-GUIDE-ZH.md)、[客户端体验说明](FULLSCREEN-GUIDE-ZH.md) 和 [发布签名基准](RELEASE-BASELINE.md)。

Linux：运行 `./prepare-tooling.sh` 安装并校验构建工具；配置自己的签名库及密码文件后运行 `./build.sh`。自己签名的 APK 不能覆盖不同签名的已安装版本。正式发行签名和密码由维护者私有保管，不包含在仓库中。

安全边界：现有公网 SSH 仍可能被扫描；此工具不意味着 Harness 的命令执行本身被沙箱化。保持 Harness 回环监听、使用专用非 root 账号、维护设备授权记录，不公开配对码及 token。测试版尚需各设备实际验收。

本项目非 DeepSeek 官方产品；DeepSeek Harness 本身需用户独立安装。仓库当前未授予额外开源许可证，第三方依赖声明见 APK 及 `src/main/assets/licenses/`。
