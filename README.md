# UniLink 校园社交交友平台

手机 App（安卓 / iOS / 鸿蒙）+ 服务端的校园社交平台：找搭子、组队科研、地图定位帖与时间胶囊、私聊与群、树洞、靠谱值、校友组队回校。

## 目录

```
UniLink/
├── app/          # 移动端：uni-app + Vue3 + TypeScript + Pinia
├── server/       # 服务端：Java 17 + Spring Boot 3.5 + MyBatis-Plus + MySQL 8
├── admin/        # 后台管理前端：Vue3 + Vite + TS + Element Plus（端口 5174）
├── functions.md  # 功能清单与验收标准（唯一需求来源）
├── AGENTS.md     # 项目守则（所有人 + AI 助手必读）
└── README.md     # 本文件
```

## 环境要求

| 工具 | 版本 | 说明 |
| --- | --- | --- |
| Node.js | 22.x（npm 11） | app / admin 构建 |
| JDK | 17 | server 端 |
| Maven | 3.9.x | server 端构建 |
| MySQL | 8.x | 数据库名 `unilink` |
| Docker + Compose | 当前稳定版 | Ubuntu 上运行测试收件箱 |
| Tailscale | 当前稳定版 | 唯一保留的跨设备联调路线 |

## 运行：仅使用 Tailscale 路线

> Tailscale 本身不提供邮箱。项目使用 **Mailpit 测试收件箱**接收验证码，Tailscale 只负责让手机、开发电脑和 Ubuntu 服务器安全互通。

### 1. Ubuntu 服务器

先让服务器加入 tailnet：

```bash
sudo tailscale up
tailscale status
tailscale ip -4
```

首次启用四个独立测试收件箱时，在仓库根目录执行：

```bash
docker network create unilink-dev
bash deploy/setup-mailpit-demo.sh
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml up -d
docker compose --env-file deploy/.env.local -f deploy/mailpit-demo.compose.yml ps
```

`docker network create` 只需执行一次；若提示网络已存在，直接继续。以后重启收件箱只需再次执行两条 `docker compose` 命令。

按服务器现有部署方式启动后端，确认 `http://127.0.0.1:8080/api/health` 可访问，再启用 tailnet 内的 HTTPS 入口：

```bash
./scripts/network/enable-tailscale-serve.sh
```

记下命令输出的 `https://<服务器名>.<tailnet>.ts.net` 地址。后端容器必须加入 `unilink-dev` Docker 网络，并加载 `deploy/.env.local` 中的 `DEMO_MAILPIT_*` 与 `TAILSCALE_IP` 配置，才能向四个独立收件箱投递验证码。

### 2. Windows 开发电脑

Windows 和 Ubuntu 登录同一个 tailnet。在 `app/.env.local` 写入：

```dotenv
VITE_API_BASE_URL=
VITE_PROXY_TARGET=https://<服务器名>.<tailnet>.ts.net
VITE_DEMO_MAILPIT=true
```

然后启动 H5：

```powershell
cd app
npm install
npm run dev:h5
```

需要让同一 tailnet 中的手机打开 H5 时，改用：

```powershell
npm run dev:h5 -- --host 0.0.0.0
```

后台管理端在 `admin/.env.local` 填同一个 `VITE_PROXY_TARGET`，再启动：

```powershell
cd admin
npm install
npm run dev
```

### 3. 打开收件箱并查看验证码

1. 确保手机或电脑上的 Tailscale 已连接到同一 tailnet。
2. 首次使用时，在登录页点「没有账号？去注册」，再点「领取内网测试邮箱并发送验证码」。
3. 页面会显示邮箱、收件箱地址、用户名和密码；复制收件箱地址，在浏览器打开。
4. 使用页面显示的用户名 `mailbox` 和对应密码登录 Mailpit，打开最新邮件查看 6 位验证码。
5. 后续登录时输入同一个 `demoN@unilink.test` 邮箱并点「发送验证码」，再回到该收件箱刷新。

四个收件箱地址为 `http://<Ubuntu 的 Tailscale IPv4>:8026` 至 `:8029`。如果登录页仍显示普通邮箱框而没有「领取」按钮，检查 `app/.env.local` 是否包含 `VITE_DEMO_MAILPIT=true`，然后完全停止并重新执行 `npm run dev:h5`。

更详细的排错见 [`docs/05-email-mailpit.md`](docs/05-email-mailpit.md) 和 [`docs/remote-network.md`](docs/remote-network.md)。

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

1. 从最新 `main` 拉取功能分支，分支名遵循 `feat/<功能编号>-<模块名>` 或 `fix/<功能编号>-<问题>`。
2. 同一功能同时完成 app、server 和 admin 对应部分。
3. 对照 `functions.md` 验收并执行三端检查。
4. 使用 Conventional Commits 提交，推送功能分支并发 PR；禁止直接 push `main`。

## 关键红线（完整版见 AGENTS.md）

- 所有内容查询强制 `schoolId` 隔离。
- 树洞前台接口不得返回真实身份。
- 密钥与隐私数据不入库。
- 数据库结构变更只走 Flyway，已合入迁移不再修改。
