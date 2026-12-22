# 远舵服务端认证自动同步 0.5.0
适用于已有 `dsh-web.service`（127.0.0.1:3080）和 `harnessremote` 专用非 root 配对账户的服务器。只读取当前 systemd 启动 InvocationID 的日志，使用现有配对助手私下更新 Token；每 15 秒检查，未变化不写入。不修改 dsh-web 服务、用户设备授权、SSH、防火墙、端口或 Harness 安全策略。无法唯一确定本次启动认证链接时不覆盖旧值。

- 安装：核对发布 SHA-256 后将 `HarnessRemote-AutoSync-0.5.0.sh` 上传到 `/tmp`，运行 `sudo bash /tmp/HarnessRemote-AutoSync-0.5.0.sh`。
- 检查：`systemctl is-active harnessremote-token-sync.timer; systemctl is-enabled dsh-web.service`。原 DSH 若未设置开机启动，独立同步任务不能替它启动。
- 验收：先结束所有 Harness 任务，确认备份，重启 DSH（不是整个服务器），等待 15–40 秒；0.5 客户端前台会退避重连，首次等候可能超过 40 秒。重启服务器需另行确认和测试。
- 回退：`sudo bash /tmp/HarnessRemote-AutoSync-0.5.0.sh --uninstall`。仅卸载自动同步器，保留现有配对和最后一个 Token。
- 验证：15 个合成同步测试、shell 语法和 systemd unit 静态校验通过；未在生产服务器安装，不宣称真实设备重启通过。不要输出启动认证链接、Cookie 或私钥。
