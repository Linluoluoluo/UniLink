# 功能 05：Tailscale 邮箱验证码联调

此方案在 Ubuntu 服务器上用 Mailpit 接收测试邮件。邮件只进入 Mailpit 网页收件箱，**不会投递到真实邮箱**；校园邮箱认证在此模式下只能做流程联调，不能证明用户持有该邮箱。

## Ubuntu 上启动收件箱

在仓库根目录运行：

```bash
docker compose -f deploy/mailpit.compose.yml up -d
```

Mailpit 的网页端口 `8025` 只绑定在服务器的 `127.0.0.1`；SMTP 端口 `1025` 只在 Docker 的 `unilink-dev` 网络内提供给后端容器。启动后端容器时设置：

```bash
export AUTH_DEV_RETURN_CODE=false
export SPRING_MAIL_HOST=mailpit
export SPRING_MAIL_PORT=1025
export APP_MAIL_FROM=noreply@unilink.local
```

将这些变量传给**包含邮件发送代码的新版本**服务端容器。SMTP 没配置时发送验证码会失败，不再误报“已发送”。`AUTH_DEV_RETURN_CODE=true` 仍是本地开发回显验证码模式，不发送邮件。

## 手机和电脑查看验证码

手机和 Ubuntu 主机先加入同一 tailnet。在 Ubuntu 上为 Mailpit 网页界面单独开一个 Tailscale Serve 端口，避免占用 API 的 443：

```bash
tailscale serve --bg --https=8443 http://127.0.0.1:8025
tailscale serve status
```

按 `tailscale serve status` 显示的域名，在手机或电脑浏览器打开 `https://<Ubuntu 的 MagicDNS 域名>:8443/`。Tailscale Serve 只面向 tailnet；能访问该界面的成员可以看到所有测试邮件及验证码，应按 tailnet ACL 限制访问。

## 联调顺序

1. 在 app 注册页输入尚未注册的邮箱并发送验证码。
2. 在 Mailpit 网页收件箱读取验证码，完成注册。
3. 退出登录，使用同一邮箱再次获取验证码并登录。
4. 如需测试校园邮箱认证，使用 `school.email_domain` 白名单内的地址；Mailpit 不会验证该地址实际归属。

正式向真实校园邮箱投递时，需要改用可对公网投递的 SMTP 服务，并配置域名与投递信誉；Mailpit 只适合开发和联调。
