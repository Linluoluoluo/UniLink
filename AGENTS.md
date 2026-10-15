# UniLink 项目守则（AGENTS.md）

> 本文件是项目级系统提示词，对**所有人**和**所有 AI 编码助手**（opencode / Claude Code / Copilot 等）生效。动手前先读完本文件；个人习惯与本文件冲突时，一律以本文件为准。

## 1. 项目是什么

UniLink——校园社交交友平台。手机 App（安卓 / iOS / 鸿蒙）+ 服务端 + 后台管理前端（admin）。功能包括：身份认证、地图定位帖（含时间胶囊）、找搭子、组队科研、私聊/好友/破冰卡、建群、校园信息聚合、靠谱值、树洞、校友与组队回校。

**功能需求的唯一来源是 `functions.md`。** 开发任何功能前，先读它的对应小节（数据模型、核心功能、验收标准都在里面）；实现顺序按其结尾的「实现顺序」。修改 `functions.md` 本身需队长批准。

## 2. 目录与技术栈（不要擅自变更）

- `app/`：移动端。uni-app + Vue 3 + TypeScript + Pinia + Vite，一套代码编译安卓 / iOS / 鸿蒙；H5 模式用于日常联调与自测。
- `server/`：服务端。Java 17 + Spring Boot 3.5.x + MyBatis-Plus + Flyway + MySQL 8 + WebSocket；定时任务统一用 Spring `@Scheduled`。
- `admin/`：后台管理前端。Vue 3 + TypeScript + Vite + Element Plus + Pinia（hash 路由，dev 端口 5174，proxy 同 app 模式）；**所有功能的后台管理界面（审核、录入、举报处理等）都实现在这里**。
- 根目录：`functions.md`（需求）、`AGENTS.md`（本文件）、`README.md`（上手指南）、`.editorconfig`。

## 3. 分支与提交（多人并行、单人全栈）

- `main` 是稳定分支：**禁止直接 push**，只能通过 PR 合入，由队长（或其委托人）review。
- 每人从最新 `main` 拉功能分支，命名 `feat/<功能编号>-<模块名>` 或 `fix/<功能编号>-<问题>`，如 `feat/05-auth`、`fix/02-icebreaker-limit`。**分支名不用中文。**
- 你负责的功能要**同时完成 app 端、server 端与 admin 后台管理界面，三端缺一不可**，放在同一个分支 / PR 里；admin 侧指该功能对应的管理面（审核台、数据录入、举报处理等，参考已有 `admin/src/views/` 与 `LayoutView.vue` 的菜单结构）。
- 每天开工先同步：`git checkout main` → `git pull` → 切回自己分支 `git rebase main`。
- 分支寿命尽量 ≤ 3 天；做不完就先把已完成可交付的部分提 PR 合入，再开新分支继续，避免长命分支与 main 越走越远、rebase 冲突不可解。
- 降低 merge 冲突：`ErrorCode`、`pages.json`、`admin/src/views/LayoutView.vue` 菜单、`application.yml` 这类人人追加的公共文件，改前先 pull 最新 main，改动**单独成一个小 commit**，不要混进大功能提交。
- commit 遵循 Conventional Commits，scope 用功能编号：`feat(05): 邮箱验证码注册登录`、`fix(02): 修正24小时限流计算`。
- PR 描述必须包含：改动内容、对照 functions.md 的自测结果、是否动了公共底座；**破坏性变更（接口路径 / VO 字段 / 错误码含义变更）必须单独列清单，并 @受影响模块负责人确认后才能合并**——语义冲突 git 发现不了，靠这条纪律拦。

## 4. 模块负责制与公共底座

- 模块 = functions.md 的功能编号。只改自己模块的代码；需要改别人模块时，在群里 @负责人，由负责人改。
- **公共底座**（改动影响所有人）：修改前必须先在群里知会队长，并走单独 PR：

  - server：`common/`（统一响应 R、ErrorCode、BizException、全局异常处理）、`config/`、`entity/BaseEntity`、`resources/application.yml`、已合入 main 的 Flyway 迁移
  - app：`src/utils/request.ts`、`src/api/` 公共部分、`src/stores/` 公共 store、`src/pages.json` 全局配置、`vite.config.ts`、ESLint / Prettier 配置
  - admin：`src/utils/request.ts`、`src/router/`、`src/stores/` 公共 store、`src/views/LayoutView.vue`（布局壳与侧边菜单）、`vite.config.ts`、ESLint / Prettier 配置

- 数据库迁移只增不改：文件名 `V<yyyyMMddNN>__<描述>.sql`，合入 main 后**禁止再修改**；新建迁移前先看 main 上当天的最大序号并递增取号，同天多人建迁移时在群里报备序号，避免 Flyway duplicate version。

## 5. server 约定

- 分层 `controller → service → mapper`：controller 只做参数校验与调度，业务逻辑全部在 service。
- 出入参用 `dto/` 的 `XxxReq` / `XxxVO`，**禁止把 Entity 直接返回给前端**。
- 所有接口返回统一响应 `R<T>`（`{ code, msg, data }`）：成功 `R.ok(data)`；业务失败抛 `BizException(ErrorCode.XXX)`，由全局异常处理转成响应，不要在 controller 手拼错误 JSON。
- **数据隔离红线**：所有内容查询必须带 `schoolId` 条件（认证模块负责提供上下文），严禁出现跨校数据的接口。
- 统一帖子表：地图帖 / 搭子帖 / 组队回校 / 树洞共用一张帖子表，`type` 字段区分；帖子淡出、搭子过期、胶囊解锁、群休眠、豁免重置等定时逻辑**共用一套 @Scheduled 扫描**，不要各写各的轮询。
- 库表结构变更只走 Flyway 迁移，禁止手动改库。
- 敏感配置走环境变量或 `application-local.yml`（不入库）；`application.yml` 不出现真实密钥。
- 树洞匿名红线：面向前台的任何接口与 VO **不得**返回真实身份字段。
- **Linux 兼容红线**：服务端部署目标是 Linux，所有代码必须兼容 Linux：路径禁止出现 Windows 盘符与 `\`（一律用 `/` 或 `java.nio` / `ClassLoader` 资源加载）；文件名与类名大小写严格一致（Linux 文件系统大小写敏感，Windows 下编译通过不代表 Linux 通过）；时间统一按 `Asia/Shanghai` 时区取值（参考 `config/MyMetaObjectHandler`），禁止裸用 `LocalDateTime.now()` 等依赖系统默认时区的 API；源码与资源文件一律 UTF-8；不依赖 Windows 特有 API 与换行符。

## 6. app 约定

- 页面放 `src/pages/<模块>/`，新建页面必须同步注册 `src/pages.json`；公共组件放 `src/components/`。
- 所有请求走 `src/utils/request.ts`（含 baseURL、token、统一错误提示），**禁止页面里直接 `uni.request`**。
- API 定义按模块放 `src/api/<模块>.ts`，路径与 server 的 controller 对齐。
- 全局状态用 `src/stores/`（Pinia）；环境差异走 `src/config/`，不要把测试地址硬编码进页面。
- 三端兼容：不要只顾 H5 效果；用到 uni API 先确认安卓 / iOS / 鸿蒙三端支持（地图为 OpenStreetMap 自建瓦片方案，见 functions.md 技术选型与 `docs/01-map-osm-tiles.md`；鸿蒙 web-view 渲染受限时按 functions.md 的降级方案做「预设地点库 + 列表」）。

## 7. 完成标准（不达标不提 PR）

- server：在 `server/` 目录执行 `mvn compile` 与 `mvn test` 全绿。
- app：在 `app/` 目录执行 `npm run lint`、`npm run type-check` 与 `npm run build:h5` 成功。
- admin：在 `admin/` 目录执行 `npm run lint`、`npm run type-check` 与 `npm run build` 成功。
- 对照 functions.md 对应功能的「验收」清单逐条自测，结果写进 PR 描述。
- CI（GitHub Actions）会在 PR 与 main push 时自动跑 server `mvn test` 与 app / admin 的 `lint / type-check / build`：**PR 全绿是请求 review 的前置条件**，红了先修再说话。
- 禁止 `eslint-disable`、`@ts-ignore`、绕过类型检查的 `any`；Java 侧禁止吞异常。

## 8. 给 AI 助手的附加规则

- 动手前先读 `functions.md` 对应小节与将要修改的文件；修改保持最小必要。
- 公共底座（第 4 节）默认不改；确有必要时停下来提醒用户走「知会队长 + 单独 PR」流程。
- 对配置、源码、环境行为下结论要有证据；不确定就问，不要猜。
- 不运行长耗时任务（训练、压测、全量爬虫等）；`npm install` / `mvn compile` 等常规构建可以运行。
- 网络提醒：本机 git 配置了 `127.0.0.1:7897` 代理（Clash Verge），访问 GitHub 需代理在运行；直连 Gitee / npm / Maven Central 需临时用 `git -c "http.proxy=" -c "https.proxy=" <命令>` 绕过。

## 9. 分工快照（认领后由队长更新本表）

| 功能 | 内容 | 认领人 | 分支 |
| --- | --- | --- | --- |
| 05 | 身份认证（地基） | 刘沛东（队长） | feat/05-auth |
| 03 + 帖子底座 | 统一帖子表 + 找搭子 | 吴品灼 | feat/03-buddy |
| 08 | 靠谱值 | 吴品灼 | feat/08-punctuality |
| 02 | 私聊 / 好友 / 拉黑 / 破冰卡 | 袁汶科 | feat/02-chat |
| 06 | 建群 | 袁汶科 | feat/06-group |
| 01 + 校友 | 地图帖 + 时间胶囊 + 回校局 | 李锦涛 | feat/01-map |
| 09 | 树洞 | 李锦涛 | feat/09-treehole |
| 04 | 组队科研竞赛 | 刘沛东 | feat/04-team |
| 07 | 校园信息聚合 | 刘沛东 | feat/07-info |
