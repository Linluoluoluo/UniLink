# 功能 05：Windows 本机 Mailpit 验证码联调

Tailscale 不提供邮箱。UniLink 使用运行在当前 Windows 电脑上的 Mailpit 接收测试验证码；Tailscale 仅用于让同一 tailnet 的手机和电脑打开 Mailpit 网页。

## 1. 安装 Mailpit

本机未安装 Docker，因此使用官方 Windows 单文件版本：

1. 打开 [Mailpit Releases](https://github.com/axllent/mailpit/releases)。
2. 下载最新的 `mailpit-windows-amd64.zip`。
3. 解压为 `C:\Application\mailpit\mailpit.exe`。

Mailpit 默认提供 SMTP 1025 和 Web UI 8025；本项目显式限制 SMTP 为本机回环地址，并把 Web UI 绑定到 Tailscale IP。

## 2. 启动 Mailpit

新开 PowerShell：

```powershell
$tailscaleIp = (tailscale ip -4 | Select-Object -First 1)
New-Item -ItemType Directory -Force "$env:LOCALAPPDATA\UniLink" | Out-Null
$env:MP_UI_AUTH = 'admin:change-this-password'
& 'C:\Application\mailpit\mailpit.exe' --smtp '127.0.0.1:1025' --listen "${tailscaleIp}:8025" --database "$env:LOCALAPPDATA\UniLink\mailpit.db"
```

不要关闭此终端。邮件保存在 `%LOCALAPPDATA%\UniLink\mailpit.db`，重启 Mailpit 后仍保留。

## 3. 启动后端的邮件配置

在启动 Spring Boot 的同一个 PowerShell 中设置：

```powershell
cd C:\Documents\2026_second_half\UniLink\server
$env:SERVER_ADDRESS = '127.0.0.1'
$env:AUTH_DEV_RETURN_CODE = 'false'
$env:DEMO_MAILPIT_ENABLED = 'false'
$env:SPRING_MAIL_HOST = '127.0.0.1'
$env:SPRING_MAIL_PORT = '1025'
$env:APP_MAIL_FROM = 'noreply@unilink.local'
mvn.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

关键配置：

- `AUTH_DEV_RETURN_CODE=false`：验证码不在接口中回显，而是发送到 SMTP。
- `DEMO_MAILPIT_ENABLED=false`：使用一个共享本机收件箱，不启用四个 Linux 容器邮箱池。
- `SPRING_MAIL_HOST/PORT`：后端投递到本机 Mailpit。
- `APP_MAIL_FROM`：设置合法的测试发件人。

## 4. App 配置

`app/.env.local`：

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=http://127.0.0.1:8080
VITE_DEMO_MAILPIT=false
```

`VITE_DEMO_MAILPIT=false` 是正确配置：注册页使用普通邮箱输入框，所有收件人邮件仍会被 Mailpit 捕获。

## 5. 启动管理员后台

新开 PowerShell：

```powershell
cd C:\Documents\2026_second_half\UniLink\admin
npm.cmd install
$tailscaleIp = (tailscale ip -4 | Select-Object -First 1)
npm.cmd run dev -- --host $tailscaleIp
```

`npm.cmd install` 只需在首次运行或依赖变化后执行。启动后，本机或同一 tailnet 中的设备打开：

```text
http://100.78.4.119:5174
```

管理员邮箱使用 `admin@unilink.local`。点击发送验证码后，在 Mailpit 网页收件箱查看邮件。

## 6. 查看验证码

1. 在 app 或 admin 输入测试邮箱并点击发送验证码。
2. 本机或同一 tailnet 设备打开 `http://<本机 Tailscale IP>:8025`。
3. 用户名是 `admin`，密码是启动 Mailpit 时在 `MP_UI_AUTH` 中设置的密码。
4. 打开最新的「UniLink 验证码」邮件。

当前电脑的示例地址：

```text
http://100.78.4.119:8025
```

## 7. 常见问题

- 页面无法访问：执行 `tailscale ip -4`，确认 Mailpit 的 `--listen` 使用同一个 IP。
- 后端提示邮件服务未配置：确认环境变量是在启动 Maven 的同一个终端中设置的。
- 点击发送后没有邮件：检查 Mailpit 终端是否仍在运行，以及 `127.0.0.1:1025` 是否监听。
- 接口直接显示验证码：`AUTH_DEV_RETURN_CODE` 没有设为 `false`，或后端没有重启。
- 登录提示邮箱未注册：先走注册流程；登录验证码只会发送给数据库中已注册的邮箱。
- 60 秒内重复发送失败：这是验证码限流，等待倒计时结束后再试。

Mailpit 仅用于开发测试，邮件不会投递到真实邮箱，也不能证明用户真实持有某个校园邮箱。
