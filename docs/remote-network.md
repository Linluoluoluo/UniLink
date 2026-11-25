# Tailscale 跨设备联调

UniLink 只保留 Tailscale 作为跨设备联调路线。Tailscale Serve 将 Ubuntu 本机的 Spring Boot 服务以 tailnet 内可访问的 HTTPS 地址提供给开发电脑和手机；它不会把服务公开到互联网。

## 1. Ubuntu 启动 API 入口

```bash
sudo tailscale up
tailscale status
curl http://127.0.0.1:8080/api/health
./scripts/network/enable-tailscale-serve.sh
```

最后一条命令会输出类似地址：

```text
https://unilink-server.example-tailnet.ts.net
```

检查入口：

```bash
./scripts/network/check-api.sh https://unilink-server.example-tailnet.ts.net/api
tailscale serve status
```

## 2. H5 与 admin 开发联调

开发电脑也要登录同一个 tailnet。`app/.env.local`：

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=https://unilink-server.example-tailnet.ts.net
VITE_DEMO_MAILPIT=true
```

`admin/.env.local`：

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=https://unilink-server.example-tailnet.ts.net
```

修改环境文件后必须重启 Vite：

```powershell
cd app
npm run dev:h5
```

```powershell
cd admin
npm run dev
```

手机需要直接打开开发电脑上的 H5 时，开发电脑和手机都连接 Tailscale，然后执行：

```powershell
cd app
npm run dev:h5 -- --host 0.0.0.0
```

手机浏览器打开 `http://<Windows 的 Tailscale IPv4>:5173`。

## 3. 真机包

真机包不能使用 Vite 代理。在 `app/.env.local` 改为：

```dotenv
VITE_API_BASE_URL=https://unilink-server.example-tailnet.ts.net/api
VITE_PROXY_TARGET=
VITE_DEMO_MAILPIT=true
```

重新构建并安装；手机必须保持 Tailscale 连接。

## 4. 排错顺序

1. Ubuntu 执行 `curl http://127.0.0.1:8080/api/health`。
2. Ubuntu 执行 `tailscale status` 与 `tailscale serve status`。
3. 开发电脑执行 `curl.exe https://<服务器名>.<tailnet>.ts.net/api/health`。
4. 检查开发电脑和手机是否登录同一 tailnet。
5. 修改 `.env.local` 后完全停止并重启 Vite；真机配置变化后重新打包。

不要提交 `.env.local`、Tailscale auth key、测试邮箱密码或真实数据库密码。
