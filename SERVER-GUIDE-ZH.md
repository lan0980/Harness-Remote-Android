# Harness Remote Pair 0.2.0 — 服务器助手说明

目标：你只需要在手机/平板粘贴一次配对码，其余由服务器助手配置。原 Harness Web 继续运行于服务器回环地址，不增加任何公网监听端口，也不改现有 Nginx、防火墙、API 管家等服务。

## 第一阶段：服务器助手一次性准备（请先核对，生产变更须经所有者批准）

1. 通过已有可信 SSH 管理通道，确认 Harness 的实际进程、运行用户和端口，用 `ss -ltnp` 确认该端口仅监听 127.0.0.1（不得在 0.0.0.0、[::] 或公网 IP 监听）。检查现有代理配置没有公开指向该端口的路由；不要新建域名代理。安装脚本只检查本机监听，不代表公网审计。
2. 使用一个没有 sudo 权限的专用普通 SSH 账户。若尚无账户，请先由管理员提出创建/权限方案并批准；不要以 root 执行脚本。确保该账户的 OpenSSH 公钥认证及默认 ~/.ssh/authorized_keys 有效；如果用了 ForceCommand、非标准 AuthorizedKeysFile、禁用 exec 等自定义配置，请先核对兼容性。此脚本不变更 sshd 配置。
3. 在专用账户下把随附 harness_pair.py 上传至临时工作目录，执行下面命令（替换真实 SSH 地址、端口及 DSH 端口，默认 ECDSA 主机密钥，必要时 --key-type RSA）。不支持只配置 Ed25519 主机密钥的服务器：
   ```bash
   python3 harness_pair.py install --host YOUR_SSH_DOMAIN_OR_IPV4 --ssh-port 22 --dsh-port 3080
   python3 ~/.harness-remote/harness_pair.py set-token
   python3 ~/.harness-remote/harness_pair.py issue
   ```
   set-token 在可信终端隐藏输入 DSH 此次启动打印的完整 URL 或 token；不把 token 写进命令行、不发到聊天群。
   install 默认不覆盖既有配置；若失败先检查，不要强制改 SSH 或公开端口。issue 会检查回环监听、要求当前 token 已设置，并在终端输出一个 HR1. 开头的长配对码，有效期 5 分钟；ID 输出在 stderr。每台设备单独发码。**临时码也是登录凭据，不要公开或经不可信渠道转发。**
4. 手机或平板安装 Harness Remote Pair APK，粘贴对应配对码，点「配对并登录」。App 自动核验内嵌指纹、生成独立设备密钥、接入原 Harness；再次打开自动连接。无需填 IP、指纹或手动公钥。平板另发一条码，不能重用手机码。
5. Harness 服务重启且 token 变化时，服务器助手再次执行 set-token；手机点「认证」重新连接即可，通常不用重新配对。Harness 服务是否持续运行取决于原部署，不由 App 启动/停止。

## 服务器管理
```bash
python3 ~/.harness-remote/harness_pair.py list
python3 ~/.harness-remote/harness_pair.py revoke <设备ID>
```
撤销仅处理对应工具标记的 authorized_keys 行，并将权限状态标记为 revoked；无关行保持原样。活跃代理会在下一次授权检查时停止（空闲连接通常数秒；已排队的字节可能传完）。撤销后用户应确认手机重连失败。过期或已消费的 bootstrap 公钥虽可留在 authorized_keys，但 `expiry-time` 以及服务端记录阻止再次使用；使用 list/revoke 清理不再需要的条目。
每设备最多 8 路固定回环代理。不开放 SSH 通用转发或任意 shell，只允许受限的配对、token 与固定 Harness 代理操作。公网已有 SSH 端口仍可能被扫描；可由管理员另行设置源地址白名单（手机移动网络 IP 会变）、保持公钥认证、限制密码爆破与最小权限，但本次不擅改 SSH 或防火墙。

## 生产验收（必须先测非敏感资料，勿假定模拟环境等于生产）
- 首先核对有效 OpenSSH 的 authorized_keys 支持 restrict、forced command、expiry-time。配对临时键与设备键均使用 restrict，完全不加 port-forwarding；检查实际 SSH 任意命令/TTY/通用转发都被拒。
- 生成一条新码，手机配对后进入 DSH；再用同一码配对第二设备，应失败。用新码给平板配对；检查两端会话一致。
- 切 Wi-Fi 与手机数据，返回 App 后确认重连；设备锁屏/后台不承诺实时通知。
- 用非敏感测试会话测试正常聊天、文件选择、WebSocket 流式输出及取消/审批（危险操作需确认），再测撤销设备后不能重连。
- 不暴露 DSH 的监听端口，也不依赖隐藏 URL。Harness 本身是有命令执行能力的 Agent，应运行在受限非 root 环境，不能把 App 的网络限制当成命令沙箱。

## 版本边界
0.2 使用新的独立包名 com.harnessremote.pair，可和 0.1 并存，无需卸载 0.1。签名为独立测试签名；生产签名需由用户保管。当前仅完成本地模拟 SSH 协议和 helper 测试及 APK 签名，**未打开或测试你的正式服务器端口，也未在安卓真机安装**。
