# 跨网络联调与部署

UniLink 不在业务代码里绑定服务器 IP。HTTP 请求和聊天 WebSocket 都从 `VITE_API_BASE_URL`
派生；当地址是 `https://` 时，WebSocket 会自动使用 `wss://`。因此 Tailscale、ZeroTier 和
公网 HTTPS 可以共存，打包前只需切换本地环境文件。

## 路线选择

| 场景 | 推荐入口 | 客户端前置条件 | 用途 |
| --- | --- | --- | --- |
| Tailscale | `https://<server>.<tailnet>.ts.net/api` | 手机 / 电脑登录同一 tailnet | 当前首选的异地真机联调 |
| ZeroTier | `http://<server-zt-ip>:8080/api` | 两端加入并授权到同一私有网络 | H5 开发代理或已额外配置 HTTPS 的真机联调 |
| 公网 | `https://api.example.com/api` | 无 VPN 依赖 | 测试发布与生产 |

手机最终发布使用“公网 IP + 域名 + HTTPS”。公网路线没有被 Tailscale 覆盖，两者都是
`VITE_API_BASE_URL` 的可选值。不要为了 ZeroTier 裸 HTTP 全局关闭 Android cleartext 或 iOS ATS；
这会降低整个 App 的传输安全。

## Tailscale（推荐）

### 1. 服务器加入 tailnet

在 Linux 服务器上按 Tailscale 官方方式安装，然后登录：

```bash
sudo tailscale up
tailscale status
```

确认 Spring Boot 已启动，本机健康检查成功后，在项目根目录执行：

```bash
./scripts/network/enable-tailscale-serve.sh
```

脚本会先检查 `http://127.0.0.1:8080/api/health`，再执行持久化的
`tailscale serve --bg 8080`。Tailscale Serve 在 tailnet 内提供 HTTPS，并反向代理到本机
8080 端口；无需把 8080 暴露到公网。自定义 Spring Boot 端口时，把端口作为第一个参数。

运行结果会显示类似以下的稳定域名：

```text
https://unilink-server.example-tailnet.ts.net
```

### 2. 客户端加入 tailnet

在 Windows 和手机上安装 Tailscale，登录同一 tailnet。手机需保持 Tailscale VPN 连接开启。
在 Windows PowerShell 先验证：

```powershell
curl.exe https://unilink-server.example-tailnet.ts.net/api/health
```

### 3. 配置 App

对 H5 开发，在 `app/.env.local` 使用 Vite 同源代理：

```dotenv
VITE_API_BASE_URL=
VITE_API_PROXY_TARGET=https://unilink-server.example-tailnet.ts.net
```

对 Android / iOS / 鸿蒙真机打包，直接使用 HTTPS API：

```dotenv
VITE_API_BASE_URL=https://unilink-server.example-tailnet.ts.net/api
VITE_API_PROXY_TARGET=http://localhost:8080
```

`VITE_API_PROXY_TARGET` 只在 Vite 开发服务器中生效，真机运行时不会使用它。

## ZeroTier（备选）

1. 在 ZeroTier Central 创建私有网络。
2. 服务器安装 ZeroTier 并执行 `sudo zerotier-cli join <network-id>`。
3. Windows / 手机加入同一网络，在 Central 中逐台授权。
4. 用 `sudo zerotier-cli listnetworks` 查看服务器的 managed IP。
5. 只允许 ZeroTier 虚拟网卡访问 TCP 8080，不要在公网防火墙开放该端口。

H5 联调的 `app/.env.local`：

```dotenv
VITE_API_BASE_URL=
VITE_API_PROXY_TARGET=http://10.147.17.1:8080
```

将示例 IP 替换为服务器的 ZeroTier managed IP。对手机安装包，ZeroTier 本身只提供
私有三层网络，不会像 Tailscale Serve 一样自动给 Spring Boot 提供 HTTPS。如果坚持用
ZeroTier 进行真机长期联调，需要再配置域名、TLS 证书和 Nginx/Caddy 反向代理，然后将
`VITE_API_BASE_URL` 指向该 HTTPS 域名。

## 公网 IP 路线（保留）

在有公网 IP 的 Linux 服务器上，让 Nginx/Caddy 在 443 端口终止 TLS，并反向代理到
`http://127.0.0.1:8080`。只对外开放 80/443，MySQL 3306 和 Spring Boot 8080 保持为内部端口。
项目提供了 `deploy/Caddyfile.example`：把示例域名换成解析到该公网 IP 的真实域名，
再将文件作为 Caddy 配置部署。Caddy 反向代理会同时承载 REST 和 WebSocket。

真机打包配置：

```dotenv
VITE_API_BASE_URL=https://api.example.com/api
VITE_API_PROXY_TARGET=http://localhost:8080
```

如果只有公网 IP，代码仍支持将完整地址写入 `VITE_API_BASE_URL`；但手机发布不应使用
`http://<public-ip>:8080/api`，应先将域名解析到该公网 IP 并启用 HTTPS。

## 验证与排错

在任一已加入对应虚拟网络的 Linux/macOS 设备上：

```bash
./scripts/network/check-api.sh https://unilink-server.example-tailnet.ts.net/api
```

预期返回统一响应，且 `code` 为 `0`。如果失败，按顺序检查：

1. 服务器本机 `curl http://127.0.0.1:8080/api/health` 是否成功。
2. Tailscale `tailscale status` 或 ZeroTier `zerotier-cli listnetworks` 是否在线且已授权。
3. Tailscale 路线查看 `tailscale serve status`；ZeroTier 路线检查服务器防火墙是否仅允许虚拟网卡。
4. H5 改动 `.env.local` 后是否重启了 Vite；真机是否重新打包安装。
5. 手机上 Tailscale/ZeroTier VPN 是否处于连接状态。

不要提交 `.env.local`、Tailscale auth key、ZeroTier Central token、TLS 私钥或真实数据库密码。
