# UniLink 校园社交交友平台

手机 App（安卓 / iOS / 鸿蒙）+ 服务端的校园社交平台：找搭子（两小时退局保护 + 智能成局）、竞赛与科研组队、私聊（陌生人确认 + 图片 + 未读提醒 + 名片）、树洞（匿名评论）。

> 课堂验收演示：见 [`docs/demo-script.md`](docs/demo-script.md)（演示账号、灌数据脚本、逐模块演示顺序与改进清单）。

## 目录

```
UniLink/
├── app/          # 移动端：uni-app + Vue 3 + TypeScript + Pinia
├── server/       # 服务端：Java 17 + Spring Boot 3.5 + MyBatis-Plus + MySQL 8
├── admin/        # 后台管理前端：Vue 3 + Vite + Element Plus（端口 5174）
├── functions.md  # 功能清单与验收标准（唯一需求来源）
├── AGENTS.md     # 项目守则
└── README.md     # 本文件
```

## 环境要求

| 工具 | 版本 | 用途 |
| --- | --- | --- |
| Node.js | 22.x（npm 11） | app / admin |
| JDK | 17 | server |
| Maven | 3.9.x | server 构建与启动 |
| Conda + PyTorch | 项目现有 `RL` 环境 | 仅用于训练与重新导出模型，启动项目不需要 |
| MySQL | 8.x | 本地数据库 `unilink` |
| Tailscale | 当前稳定版 | 让手机和其他电脑访问本机服务 |
| Mailpit | 当前稳定版 Windows amd64 | 本机接收验证码邮件，无需 Docker |

## 本机启动：仅走 Tailscale 路线

所有进程都运行在当前 Windows 电脑上，不依赖 Linux 主机：

```text
其他 tailnet 设备
  ├─ http://<本机 Tailscale IP>:5173  → app H5 → 本机后端 127.0.0.1:8080
  ├─ http://<本机 Tailscale IP>:5174  → admin  → 本机后端 127.0.0.1:8080
  ├─ http://<本机 Tailscale IP>:8025  → Mailpit 验证码收件箱
  └─ Spring（JVM 内 ONNX Runtime）→ HGT + Set Transformer + PPO
```

### 0. 首次准备

确认 Tailscale 已登录，并记下本机 IP。若普通 PowerShell 提示访问被拒绝，请改用管理员 PowerShell：

```powershell
tailscale status
tailscale ip -4
```

当前开发机的 Tailscale IP 是 `100.78.4.119`。IP 变化时，以 `tailscale ip -4` 的实际输出为准。

MySQL 中创建数据库（只执行一次）：

```sql
CREATE DATABASE unilink DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

按 [`server/README.md`](server/README.md) 创建不入库的 `server/src/main/resources/application-local.yml`，填写本机 MySQL 账号和密码。

从 [Mailpit Releases](https://github.com/axllent/mailpit/releases) 下载最新的 `mailpit-windows-amd64.zip`，解压为 `C:\Application\mailpit\mailpit.exe`。

项目本机配置已统一为：

`app/.env.local`

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=http://127.0.0.1:8080
VITE_DEMO_MAILPIT=false
```

`admin/.env.local`

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=http://127.0.0.1:8080
```

### 1. 终端一：启动验证码收件箱

```powershell
$tailscaleIp = (tailscale ip -4 | Select-Object -First 1)
New-Item -ItemType Directory -Force "$env:LOCALAPPDATA\UniLink" | Out-Null
$env:MP_UI_AUTH = 'admin:change-this-password'
& 'C:\Application\mailpit\mailpit.exe' --smtp '127.0.0.1:1025' --listen "${tailscaleIp}:8025" --database "$env:LOCALAPPDATA\UniLink\mailpit.db"
```

保持终端运行。网页收件箱为 `http://<本机 Tailscale IP>:8025`，用户名为 `admin`，密码是上面设置的 `MP_UI_AUTH` 密码。SMTP 只监听 `127.0.0.1:1025`，tailnet 中其他设备不能直接向 SMTP 投递邮件。

### 2. 终端二：启动后端（包含智能成局模型）

```powershell
cd C:\Documents\2026_second_half\UniLink\server
$env:SERVER_ADDRESS = '127.0.0.1'
$env:AUTH_DEV_RETURN_CODE = 'false'
$env:DEMO_MAILPIT_ENABLED = 'false'
$env:SPRING_MAIL_HOST = '127.0.0.1'
$env:SPRING_MAIL_PORT = '1025'
$env:APP_MAIL_FROM = 'noreply@unilink.local'
$env:AI_MATCHING_ENABLED = 'true'
mvn.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

验证：

```powershell
curl.exe http://127.0.0.1:8080/api/health
```

应返回 `code: 0` 和 `status: UP`。

模型已打包在后端 JAR 中，由 Java 原生 ONNX Runtime 直接加载，不需要另开 Python 或 8091 端口。若模型文件损坏或不兼容，后端不会中断找搭子业务，而会明确降级到 `heuristic-v1`。管理员后台的“候选组策略审计”会显示当前是模型在线还是规则降级。

### 3. 终端三：启动 app H5

```powershell
cd C:\Documents\2026_second_half\UniLink\app
npm.cmd install
$tailscaleIp = (tailscale ip -4 | Select-Object -First 1)
npm.cmd run dev:h5 -- --host $tailscaleIp
```

本机或同一 tailnet 中的设备打开：

```text
http://100.78.4.119:5173
```

### 4. 终端四：启动 admin

```powershell
cd C:\Documents\2026_second_half\UniLink\admin
npm.cmd install
$tailscaleIp = (tailscale ip -4 | Select-Object -First 1)
npm.cmd run dev -- --host $tailscaleIp
```

访问：

```text
http://100.78.4.119:5174
```

### 6. 查看登录验证码

1. 在 app 或 admin 输入邮箱并点击发送验证码。
2. 浏览器打开 `http://100.78.4.119:8025`。
3. 使用 `admin` 和启动 Mailpit 时设置的密码登录。
4. 打开最新的「UniLink 验证码」邮件，复制 6 位验证码。

当前使用的是一个本机共享测试收件箱，因此 `VITE_DEMO_MAILPIT=false`；不需要领取 `demo1@unilink.test` 等独立邮箱。注册时可使用普通测试邮箱，所有邮件都会被本机 Mailpit 截获，不会发到真实邮箱。

详细邮件配置见 [`docs/05-email-mailpit.md`](docs/05-email-mailpit.md)，Tailscale 访问与排错见 [`docs/remote-network.md`](docs/remote-network.md)。

### 7. 打安卓安装包（WebView 壳）

安卓包是 `app/android-shell/` 里的原生 WebView 壳，内置 H5 构建产物，通过 `https://appassets.unilink.local` 加载。需要 JDK 17 与 Android SDK（build-tools + platform）。H5 必须用完整的 HTTPS API 地址构建，否则安装包内无法访问后端：

```powershell
cd app
$env:VITE_API_BASE_URL = 'https://<后端域名>/api'; npm run build:h5
npm run build:apk
```

产物在 `app/dist/android/UniLink.apk`。首次构建会在 `app/android-shell/.signing/` 生成本地签名密钥库（不入库，请备份；换密钥后旧包需先卸载才能安装新包）。也可以通过 `UNILINK_KEYSTORE`、`UNILINK_KEYSTORE_PASS`、`UNILINK_KEY_ALIAS` 指定已有密钥库。

## 提交前检查

```powershell
cd server
mvn compile
mvn test

cd ../app
npm run lint
npm run type-check
npm run build:h5

cd ../admin
npm run lint
npm run type-check
npm run build
```

## 协作流程（详见 AGENTS.md）

1. 从最新 `main` 拉取功能分支。
2. 同一功能同时完成 app、server 和 admin 对应部分。
3. 对照 `functions.md` 验收并执行三端检查。
4. 使用 Conventional Commits 提交，通过 PR 合入；禁止直接 push `main`。

## 关键红线

- 所有内容查询强制 `schoolId` 隔离。
- 树洞前台接口不得返回真实身份。
- 密钥与隐私数据不入库。
- 数据库结构变更只走 Flyway，已合入迁移不再修改。
