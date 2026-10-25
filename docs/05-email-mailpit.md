# 功能 05：Tailscale 邮箱验证码联调

此方案在 Ubuntu 服务器上用 Mailpit 接收测试邮件。邮件只进入 Mailpit 网页收件箱，**不会投递到真实邮箱**；校园邮箱认证在此模式下只能做流程联调，不能证明用户持有该邮箱。

## Ubuntu 上启动收件箱

先运行 `bash deploy/setup-mailpit-demo.sh`，它会创建不入库的 `deploy/.env.local`，自动生成管理员密码和四个不同的测试收件箱密码。随后在仓库根目录运行：

```bash
docker compose --env-file deploy/.env.local -f deploy/mailpit.compose.yml up -d
```

Compose 使用 Mailpit 官方 GHCR 镜像；部分网络无法连接 Docker Hub 时可直接从 GHCR 拉取。

共享 Mailpit 的网页端口 `8025` 只绑定在服务器的 Tailscale IPv4，并要求管理员专用密码；SMTP 端口 `1025` 只在 Docker 的 `unilink-dev` 网络内提供给后端容器。启动后端容器时设置：

```bash
export AUTH_DEV_RETURN_CODE=false
export SPRING_MAIL_HOST=mailpit
export SPRING_MAIL_PORT=1025
export APP_MAIL_FROM=noreply@unilink.local
```

将这些变量传给**包含邮件发送代码的新版本**服务端容器。SMTP 没配置时发送验证码会失败，不再误报“已发送”。`AUTH_DEV_RETURN_CODE=true` 仍是本地开发回显验证码模式，不发送邮件。

## 手机和电脑查看验证码

手机和 Ubuntu 主机先加入同一 tailnet。在手机或电脑浏览器打开 `http://<Ubuntu 的 Tailscale IPv4>:8025/`，使用用户名 `admin` 和管理员密码登录。浏览器使用 HTTP，但设备间链路由 Tailscale 加密。共享收件箱仅供管理员和旧联调账号使用；新测试用户访问各自独立的 8026–8029 端口。

## 联调顺序

1. 在 app 注册页输入尚未注册的邮箱并发送验证码。
2. 在 Mailpit 网页收件箱读取验证码，完成注册。
3. 退出登录，使用同一邮箱再次获取验证码并登录。
4. 如需测试校园邮箱认证，使用 `school.email_domain` 白名单内的地址；Mailpit 不会验证该地址实际归属。

正式向真实校园邮箱投递时，需要改用可对公网投递的 SMTP 服务，并配置域名与投递信誉；Mailpit 只适合开发和联调。

## 独立测试收件箱（四位测试者）

单个 Mailpit 的多个网页登录账号仍共享邮件，因此独立收件箱使用四个 Mailpit 实例，分别保存数据并设置不同密码。后台在「认证审核」下方显示四个邮箱的分配状态，网页收件箱分别使用 Tailscale 地址的 8026–8029 端口。

1. 若尚未运行，执行 `bash deploy/setup-mailpit-demo.sh`；也可以手动复制 `deploy/mailpit-demo.env.example` 为不入库的 `deploy/.env.local` 并填入互不相同的密码与 Ubuntu 的 Tailscale IPv4。
2. Ubuntu 执行 `docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml up -d`。四个 SMTP 端口只在 Docker 的 `unilink-dev` 网络内提供。
3. 后端容器使用同一份 env 文件，并设置 `AUTH_DEV_RETURN_CODE=false`、`APP_MAIL_FROM=noreply@unilink.local`。原有共享 Mailpit 仍可用于管理员旧账号和校园邮箱流程。
4. 本机 H5 的 `app/.env.local` 设置 `VITE_DEMO_MAILPIT=true`，重启 Vite。注册页先点「领取内网测试邮箱并发送验证码」，会展示邮箱地址、网页收件箱、用户名和密码。保存凭据，在手机上用 Tailscale 加浏览器收信。验证码后续登录也发到该独立收件箱。

启用演示邮箱模式时，校园邮箱即时认证关闭，学生身份由学生证提交和 admin 人工审核决定；关闭演示模式后仍保留原有校园邮箱流程。

本机同时运行 H5 和 admin 开发页时，可先开一条到 Ubuntu 的 SSH 端口转发，让两端已有的 Vite `/api` 代理都访问本机 `8080`，避免改动公共 Vite 配置：

```powershell
C:\Windows\System32\OpenSSH\ssh.exe -N -L 127.0.0.1:8080:127.0.0.1:8080 <Ubuntu用户名>@<Ubuntu的Tailscale-IP>
```

另开终端分别运行 `cd app; npm run dev:h5` 和 `cd admin; npm run dev`。H5 在 `http://127.0.0.1:5173/`，admin 在 `http://127.0.0.1:5174/`；保持 SSH 转发终端运行。`app/.env.local` 需有 `VITE_DEMO_MAILPIT=true` 与 `VITE_API_PROXY_TARGET=http://127.0.0.1:8080`。收件箱本身仍从手机或电脑通过 Ubuntu 的 Tailscale 地址访问。

这四个邮箱是固定容量的演示池，领取后不会自动回收。邮箱凭据由注册页一次性发给领取者，并保存在当前设备的本地存储；换设备需使用自己保存的凭据。分配邮箱是测试环境的便利功能，不能证明领取者的现实身份；学生身份仍通过 admin 人工审核。不要将这个公开领取入口用于生产环境。
