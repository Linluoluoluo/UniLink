# Windows 本机 Tailscale 联调

本文只描述一种路线：server、app、admin、MySQL 和 Mailpit 全部运行在同一台 Windows 开发机上，其他设备通过 Tailscale 访问。

## 服务边界

| 服务 | 监听地址 | 谁可以访问 |
| --- | --- | --- |
| Spring Boot | `127.0.0.1:8080` | 仅本机 Vite 代理 |
| Mailpit SMTP | `127.0.0.1:1025` | 仅本机后端 |
| app H5 | `<Tailscale IP>:5173` | 同一 tailnet 的设备 |
| admin | `<Tailscale IP>:5174` | 同一 tailnet 的设备 |
| Mailpit Web | `<Tailscale IP>:8025` | 同一 tailnet 的设备，且需要密码 |

这种配置不会使用 Linux 主机，也不会把开发服务绑定到所有网卡。

## 启动顺序

1. 启动 Tailscale，执行 `tailscale status` 和 `tailscale ip -4`。
2. 启动 MySQL。
3. 启动 Mailpit。
4. 启动 Spring Boot。
5. 启动 app H5 和 admin。

完整命令见根目录 [`README.md`](../README.md)。

## 其他设备访问

手机或另一台电脑必须登录同一个 tailnet。以本机当前地址 `100.78.4.119` 为例：

```text
app:     http://100.78.4.119:5173
admin:   http://100.78.4.119:5174
mailpit: http://100.78.4.119:8025
```

IP 变化后执行：

```powershell
tailscale ip -4
```

然后使用新地址重新启动 Vite 和 Mailpit。

## 真机安装包直连后端（可选）

H5 开发通过 Vite 代理访问后端，不需要直接开放 8080。只有 Android / iOS / 鸿蒙安装包需要直连 API 时，才在管理员 PowerShell 中执行：

```powershell
tailscale serve --bg http://127.0.0.1:8080
tailscale serve status
```

将命令输出的 HTTPS 地址写入真机构建配置：

```dotenv
VITE_API_BASE_URL=https://<本机名称>.<tailnet>.ts.net/api
VITE_PROXY_TARGET=
VITE_DEMO_MAILPIT=false
```

停止入口：

```powershell
tailscale serve --https=443 off
```

## 排错

按顺序检查：

```powershell
tailscale status
curl.exe http://127.0.0.1:8080/api/health
Test-NetConnection 100.78.4.119 -Port 5173
Test-NetConnection 100.78.4.119 -Port 5174
Test-NetConnection 100.78.4.119 -Port 8025
```

- 5173 / 5174 不通：确认启动命令包含 `--host $tailscaleIp`，并允许 Node.js 通过 Windows 防火墙的专用网络。
- 8025 不通：确认 Mailpit 的 `--listen` 使用当前 Tailscale IP，并允许 `mailpit.exe` 通过专用网络。
- 页面能打开但 API 失败：确认后端 8080 健康检查成功，且 `.env.local` 的 `VITE_PROXY_TARGET` 是 `http://127.0.0.1:8080`。
- 修改 `.env.local` 后必须完全停止并重启 Vite。

不要提交 `.env.local`、数据库密码、Mailpit 登录密码或 Tailscale auth key。
