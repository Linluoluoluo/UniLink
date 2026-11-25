# 功能 05：Tailscale + Mailpit 验证码联调

Tailscale 负责私有网络连接，**不提供邮箱服务**。UniLink 在 Ubuntu 上运行四个 Mailpit 测试收件箱，验证码邮件不会投递到真实邮箱。

## 启动收件箱

Ubuntu 与测试设备先加入同一 tailnet。在仓库根目录首次执行：

```bash
sudo tailscale up
tailscale status
docker network create unilink-dev
bash deploy/setup-mailpit-demo.sh
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml up -d
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml ps
```

`setup-mailpit-demo.sh` 会读取 Ubuntu 的 Tailscale IPv4，并生成不入库的 `deploy/.env.local`，其中包含四个随机收件箱密码。`docker network create` 只需执行一次；已存在时忽略提示。

后续重启只需：

```bash
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml up -d
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml ps
```

后端容器必须加入 `unilink-dev` 网络并加载同一份 `deploy/.env.local`。同时设置 `AUTH_DEV_RETURN_CODE=false`，否则验证码会直接回显而不是投递邮件。此演示模式只用于开发联调，学生身份仍通过学生证与 admin 人工审核。

## App 配置

`app/.env.local`：

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=https://<服务器名>.<tailnet>.ts.net
VITE_DEMO_MAILPIT=true
```

修改后完全停止并重新启动：

```powershell
cd app
npm run dev:h5
```

## 查看验证码

1. 在登录页点「没有账号？去注册」。
2. 点「领取内网测试邮箱并发送验证码」。
3. 页面显示 `demoN@unilink.test`、收件箱地址、用户名 `mailbox` 和密码；请立即保存。
4. 在连接同一 tailnet 的手机或电脑浏览器打开该地址。
5. 登录 Mailpit，打开标题为「UniLink 验证码」的最新邮件。
6. 后续登录时使用同一测试邮箱，发送验证码后刷新收件箱。

端口与邮箱一一对应：

| 邮箱 | 收件箱 |
| --- | --- |
| `demo1@unilink.test` | `http://<Ubuntu Tailscale IPv4>:8026` |
| `demo2@unilink.test` | `http://<Ubuntu Tailscale IPv4>:8027` |
| `demo3@unilink.test` | `http://<Ubuntu Tailscale IPv4>:8028` |
| `demo4@unilink.test` | `http://<Ubuntu Tailscale IPv4>:8029` |

如果当前设备以前领过邮箱，登录页输入对应邮箱后会再次显示收件箱地址和凭据。如果换了设备或清除了浏览器数据，需向管理员索取原凭据；邮箱池只有四个，领取后不会自动回收。

## 常见问题

- 没有「领取内网测试邮箱」按钮：确认 `VITE_DEMO_MAILPIT=true`，然后重启 Vite。
- 收件箱地址打不开：确认两端连接同一 tailnet，并在 Ubuntu 执行 `tailscale status` 和 Compose 的 `ps` 命令。
- 点发送后没有邮件：确认后端容器与 `mailpit-1` 至 `mailpit-4` 位于同一个 `unilink-dev` 网络，并加载了 `deploy/.env.local`。
- 提示邮箱已分配完：四个测试邮箱均已领取，需要管理员清理测试库中的分配记录后再试。
- 只弹出“开发模式验证码”：后端仍启用了 `AUTH_DEV_RETURN_CODE=true`，未走 Mailpit 投递。

测试邮箱不能证明用户真实持有某个校园邮箱，不得用于生产环境。
