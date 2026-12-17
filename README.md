# UniLink 校园社交与协作平台

面向高校实名认证学生的校园社交与轻协作平台，覆盖手机客户端（Android / iOS / 鸿蒙）与网页端：身份认证与同校隔离、找同伴（开场前两小时退局保护 + 智能成局）、竞赛与科研组队、防骚扰私聊（陌生人确认 + 图片 + 未读提醒 + 校园名片）、匿名树洞（固定代号评论串 + 后台举报溯源）。

## 线上正式环境

| 入口 | 地址 | 说明 |
| --- | --- | --- |
| 官方网站（Home 页） | https://unilink.rimeportalva.com/home/ | 产品介绍、交互式功能预览、隐私政策与下载入口 |
| 网页端（App H5） | https://unilink.rimeportalva.com/ | 电脑 / 平板 / 手机浏览器免安装直达，与客户端数据互通 |
| 管理后台（Admin） | https://unilink-admin.rimeportalva.com/ | 高校认证审核、同伴邀约与组队管理、树洞举报溯源、候选组策略审计 |
| Android 客户端（APK） | https://unilink.rimeportalva.com/UniLink.apk | Android 8.0+ 正式版安装包（同步发布于 [GitHub Releases](https://github.com/Linluoluoluo/UniLink/releases/latest)） |
| 服务端健康检查 | https://unilink.rimeportalva.com/api/health | 线上 API 网关与 Spring Boot 服务状态 |

> 演示账号、测试数据脚本与核心业务走查流程见 [`docs/demo-script.md`](docs/demo-script.md)。

## 目录结构

```text
UniLink/
├── app/          # 移动端与网页端：uni-app + Vue 3 + TypeScript + Pinia + TDesign
├── server/       # 服务端：Java 17 + Spring Boot 3.5 + MyBatis-Plus + Flyway + MySQL 8 + ONNX Runtime
├── admin/        # 后台管理前端：Vue 3 + Vite + Element Plus
├── website/      # 官方介绍网站：纯静态 HTML / CSS / ES Module（产品预览、协议页与下载引导）
├── deploy/       # 线上部署配置：Caddy 反向代理与静态托管示例、备份定时任务等
├── rl/           # 智能匹配模型训练与 ONNX 导出脚本（线上推理直接由后端 JVM 加载，无需 Python 环境）
├── functions.md  # 功能需求与验收清单
├── AGENTS.md     # 项目架构说明与开发约定
└── README.md     # 本文件
```

## 线上服务器部署架构

生产环境运行于 Linux 云服务器，由 Caddy 统一处理自动 HTTPS（TLS 证书签发与续期）、静态资源托管与 API / WebSocket 反向代理（配置模板见 [`deploy/Caddyfile.example`](deploy/Caddyfile.example)）：

```text
https://unilink.rimeportalva.com
  ├─ /home/*        -> 静态托管 website/（官方介绍主页）
  ├─ /UniLink.apk   -> Android 客户端正式版安装包分发（关闭重压缩）
  ├─ /api/*         -> 反向代理 Spring Boot 服务端（含 WebSocket 私聊实时推送）
  └─ /*             -> 静态托管 app H5 构建产物（SPA 路由回退）

https://unilink-admin.rimeportalva.com
  └─ /*             -> 静态托管 admin 管理后台构建产物

服务端内部组件（Linux）
  ├─ Spring Boot 3.5（Java 17）+ Flyway 自动数据库迁移
  ├─ JVM 原生 ONNX Runtime（内置找同伴与组队匹配模型，异常时自动降级为 heuristic-v1）
  ├─ MySQL 8（同校 schoolId 隔离）+ 持久化上传目录（UNILINK_UPLOAD_DIR）
  └─ Resend SMTP（noreply@rimeportalva.com 真实高校邮箱验证码投递）
```

### 生产构建与发布要点

1. **服务端（`server/`）**
   - 通过环境变量注入生产配置：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`AUTH_TOKEN_SECRET`、`UNILINK_UPLOAD_DIR`、`SPRING_MAIL_*`、`APP_MAIL_FROM`、`AI_MATCHING_ENABLED=true`。
   - 构建可执行包：`cd server && mvn clean package -DskipTests`，Flyway 在启动时自动执行 `src/main/resources/db/migration/` 下的增量迁移。
2. **网页端（`app/`）与管理后台（`admin/`）**
   - 同源反向代理部署时 `VITE_API_BASE_URL` 留空（跨子域部署则设为 `https://unilink.rimeportalva.com/api`）：
     ```bash
     cd app && npm ci && npm run build:h5
     cd ../admin && npm ci && npm run build
     ```
   - 将 `app/dist/build/h5/`、`admin/dist/` 与 `website/` 分别同步至 Caddy 对应的站点目录。
3. **Android 安装包（`app/android-shell/`）**
   - 原生 WebView 壳内置 H5 构建产物，需指定完整线上 HTTPS API 地址后打包签名：
     ```powershell
     cd app
     $env:VITE_API_BASE_URL = 'https://unilink.rimeportalva.com/api'
     npm run build:h5
     npm run build:apk
     ```
   - 产物输出至 `app/dist/android/UniLink.apk`（可通过 `UNILINK_KEYSTORE`、`UNILINK_KEYSTORE_PASS`、`UNILINK_KEY_ALIAS` 指定正式签名密钥库）。

---

## 本地二次开发与快速启动

### 1. 环境要求

| 工具 | 版本 | 用途 |
| --- | --- | --- |
| JDK | 17 | `server` 编译与运行（以及 Android APK 打包） |
| Maven | 3.9.x | `server` 构建 |
| MySQL | 8.x | 本地数据库 |
| Node.js | 22.x（npm 11） | `app` 与 `admin` 前端开发构建 |
| Android SDK | build-tools + platform（可选） | 仅本地重新打包 `UniLink.apk` 时需要 |
| Python + PyTorch | 可选 | 仅重训 `rl/` 模型时需要，运行项目不需要 |

### 2. 初始化数据库

在本地 MySQL 8 中创建空库（仅首次执行，表结构与学校初始字典由后端启动时 Flyway 自动创建）：

```sql
CREATE DATABASE unilink DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

如需导入现成的演示账号、同伴邀约、科研竞赛队伍与树洞测试数据，可在后端首次启动建表完成后执行 `server/scripts/seed-*.sql`（详见 [`docs/demo-script.md`](docs/demo-script.md)）。

### 3. 启动服务端（`server/`）

默认连接 `localhost:3306/unilink`（默认账号密码 `root/root`，可通过环境变量或新建不入库的 `server/src/main/resources/application-local.yml` 覆盖）。本地开发开启 `AUTH_DEV_RETURN_CODE=true` 后无需配置 SMTP 邮件服务器，点击发送验证码会直接在前端弹窗回显：

```powershell
cd server
$env:DB_PASSWORD = '你的本地MySQL密码'
$env:AUTH_DEV_RETURN_CODE = 'true'
$env:AI_MATCHING_ENABLED = 'true'
mvn spring-boot:run
```

如需在本地模拟真实邮件收件箱或跨设备局域网联调，参见 [`docs/05-email-mailpit.md`](docs/05-email-mailpit.md) 与 [`docs/remote-network.md`](docs/remote-network.md)。

### 4. 启动网页端（`app/`）与管理后台（`admin/`）

开发服务器默认将 `/api` 与 WebSocket 代理至本机后端，无需额外创建 `.env.local`：

```powershell
# 终端 A：启动移动端 / H5 网页（默认 http://localhost:5173）
cd app
npm install
npm run dev:h5

# 终端 B：启动管理后台（默认 http://localhost:5174）
cd admin
npm install
npm run dev
```

## 提交前质量检查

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

## 关键红线

- 所有内容查询强制 `schoolId` 同校数据隔离。
- 树洞面向前台的任何接口与 VO 不得返回真实身份字段。
- 真实密钥、证书与隐私配置不入库。
- 数据库结构变更统一追加 Flyway 迁移脚本，不篡改已执行迁移。
