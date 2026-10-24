# UniLink 校园社交交友平台

手机 App（安卓 / iOS / 鸿蒙）+ 服务端的校园社交平台：找搭子、组队科研、地图定位帖与时间胶囊、私聊与群、树洞、靠谱值、校友组队回校。

## 目录

```
UniLink/
├── app/          # 移动端：uni-app + Vue3 + TypeScript + Pinia
├── server/       # 服务端：Java 17 + Spring Boot 3.5 + MyBatis-Plus + MySQL 8
├── admin/        # 后台管理前端：Vue3 + Vite + TS + Element Plus（端口 5174）
├── functions.md  # 功能清单与验收标准（唯一需求来源）
├── AGENTS.md     # 项目守则（所有人 + AI 助手必读，含分支/提交/规范约定）
└── README.md     # 本文件
```

## 环境要求

| 工具 | 版本 | 说明 |
| --- | --- | --- |
| Node.js | 22.x（npm 11） | app 端构建 |
| JDK | 17 | server 端（Maven 已指向 JDK 17） |
| Maven | 3.9.x | server 端构建 |
| MySQL | 8.x | 本地开发库，库名 `unilink` |
| HBuilderX | 最新 | 真机运行安卓 / iOS / 鸿蒙时使用；日常 H5 联调用浏览器即可 |

## 快速开始

### server（先启动数据库：本地 MySQL 建库 `unilink`；首次使用先创建 `server/src/main/resources/application-local.yml` 写入本机 MySQL 密码——该文件已被 gitignore 不会提交，模板见 `server/README.md`）

```powershell
cd server
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
# 健康检查：GET http://localhost:8080/api/health
```

### app（H5 联调，浏览器即可）

```powershell
cd app
npm install
npm run dev:h5        # 日常开发（浏览器自动打开）
npm run build:h5       # 构建自测（提 PR 前必须通过）
```

真机 / 三端打包：用 HBuilderX 导入 `app/` 目录（详见 uni-app 官方文档）；`npm run dev:app` 也可配合 HBuilderX 使用。

服务器与开发电脑 / 手机不在同一网络时，使用 Tailscale（推荐）、ZeroTier 或公网 HTTPS 的配置见
[`docs/remote-network.md`](docs/remote-network.md)。地址通过 `app/.env.local` 切换，业务代码不硬编码服务器 IP。

### admin（后台管理前端，先启动 server）

```powershell
cd admin
npm install
npm run dev
# 打开 http://localhost:5174 ，管理员账号 admin@unilink.local + 邮箱验证码登录
```

## 协作流程（详见 AGENTS.md，此处速览）

1. `git checkout main && git pull` 同步主线
2. 拉自己的功能分支：`git checkout -b feat/05-auth`（编号对应 functions.md 的功能）
3. 同时完成 app 端、server 端与 admin 后台界面改动（三端缺一不可，详见 AGENTS.md 第 3 节）；本地自测（`mvn test` / app 与 admin 的 lint、type-check、build）
4. push 分支并发 PR 到 `main`，写明改动与对照 functions.md 验收标准的自测结果
5. 队长 review 合并；**禁止直接 push main**

## 关键红线（完整版见 AGENTS.md）

- 所有内容查询强制 `schoolId` 隔离
- 树洞前台接口不得返回真实身份
- 密钥与隐私数据不入库（`.env`、`application-local.yml` 已被 gitignore）
- 数据库结构变更只走 Flyway 迁移，合入 main 后的迁移不再修改
