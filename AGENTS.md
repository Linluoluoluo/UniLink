# UniLink 项目说明与开发约定（AGENTS.md）

> 本文件对本地开发与 AI 编码助手生效。

## 1. 项目概述

UniLink——校园社交交友平台。包含手机 App（安卓 / iOS / 鸿蒙）+ 服务端（server）+ 后台管理前端（admin）。核心模块包括：身份认证、找同伴（含两小时退局保护与智能成局）、竞赛与科研组队、私聊（陌生人确认、图片、未读提醒、点头像看名片）、树洞（在「消息」页内）。地图、校友回校、建群、好友、破冰卡、校园资讯已下线。

- 功能需求与业务规则以 `functions.md` 为准。
- 涉及前后端与管理后台的功能，同步维护 `app/`、`server/` 与 `admin/` 三端代码。

## 2. 目录与技术栈

- `app/`：移动端。uni-app + Vue 3 + TypeScript + Pinia + Vite，一套代码编译安卓 / iOS / 鸿蒙；H5 模式用于日常联调与自测。
- `server/`：服务端。Java 17 + Spring Boot 3.5.x + MyBatis-Plus + Flyway + MySQL 8 + WebSocket；定时任务统一用 Spring `@Scheduled`。
- `admin/`：后台管理前端。Vue 3 + TypeScript + Vite + Element Plus + Pinia（hash 路由，dev 端口 5174）。
- `website/`：官方介绍网站（纯静态 HTML / CSS / ES Module，包含产品交互预览、网页端入口、Android APK 下载与隐私协议页面）。
- 根目录：`functions.md`（功能需求）、`AGENTS.md`（本文件）、`README.md`（上手指南）、`.editorconfig`。

## 3. server 约定

- 分层 `controller → service → mapper`：controller 负责参数校验与调度，业务逻辑放在 service。
- 出入参使用 `dto/` 下的 `XxxReq` / `XxxVO`，不直接将 Entity 返回给前端。
- 所有接口返回统一响应 `R<T>`（`{ code, msg, data }`）：成功 `R.ok(data)`；业务失败抛 `BizException`，由异常处理转成统一响应。
- **数据隔离**：所有内容查询必须带 `schoolId` 条件，保持同校数据隔离。
- 统一帖子表：同伴邀约帖 / 树洞共用 `post` 表，`type` 字段区分；同伴邀约状态流转、待办超时、岗位邀请到期等定时逻辑共用统一 `@Scheduled` 扫描。
- 上传文件（私聊图片）存服务器磁盘，目录由 `unilink.upload-dir`（环境变量 `UNILINK_UPLOAD_DIR`）配置，部署时须指向持久化目录。
- 数据库迁移：库表结构变更通过 `server/src/main/resources/db/migration/` 下的 Flyway SQL 维护；为避免破坏已有本地库的 Flyway 校验和，新增结构变更统一追加新的 `V<yyyyMMddNN>__<描述>.sql` 文件，不篡改历史已执行迁移。
- 敏感配置走环境变量或 `application-local.yml`（不入库）；`application.yml` 不写入真实密钥。
- **树洞匿名**：面向前台的任何接口与 VO 不得返回真实身份字段。
- **跨平台与时区兼容**：路径使用 `/` 或 `java.nio` / `ClassLoader`；文件名与类名大小写严格一致；时间统一按 `Asia/Shanghai` 时区取值，避免裸用依赖系统默认时区的 `LocalDateTime.now()`；源码与资源文件统一 UTF-8。

## 4. app 约定

- 页面放 `src/pages/<模块>/`，增删页面同步更新 `src/pages.json`；公共组件放 `src/components/`。
- 所有请求走 `src/utils/request.ts`（含 baseURL、token、统一错误提示），不在页面里直接调用裸 `uni.request`。
- API 定义按模块放 `src/api/<模块>.ts`，路径与 server 的 controller 对齐。
- 全局状态用 `src/stores/`（Pinia）；环境差异走 `src/config/`。
- 全局私聊连接、未读数与名片弹窗状态在 `src/stores/chat.ts`；带底栏的页面通过 `CoreProductNav` 挂载消息横幅与名片弹窗，无底栏页面需自行放 `<UserCardPopup />`。
- 安卓安装包由 `app/android-shell` 的 WebView 壳内置 H5 构建，见 README「打安卓安装包」。

## 5. 自测与质量标准

- server：在 `server/` 目录执行 `mvn compile` 与 `mvn test` 通过。
- app：在 `app/` 目录执行 `npm run lint`、`npm run type-check` 与 `npm run build:h5` 通过。
- admin：在 `admin/` 目录执行 `npm run lint`、`npm run type-check` 与 `npm run build` 通过。
- 禁止使用 `eslint-disable`、`@ts-ignore`、绕过类型检查的 `any`；Java 侧禁止吞异常。

## 6. 给 AI 助手的说明

- 可直接按需维护任意模块与公共底座代码。
- 对配置、源码、环境行为下结论要有代码依据；不确定意图时先确认。
- 不运行超长耗时任务（如模型训练、全量压测）；`npm install`、`mvn test`、`npm run build` 等常规构建与测试可直接执行。
- 网络提醒：若本机配置了 `127.0.0.1:7897` 代理，直连国内源失败或需绕过代理时可用 `git -c "http.proxy=" -c "https.proxy=" <命令>`。
