# 03 找搭子与 08 靠谱值

本实现位于 `feat/03-buddy`，包含 server、app 和 admin。需求来源为 `functions.md` 功能 3、功能 8，以及统一帖子与学校隔离约定。

## 使用入口

- app：完成认证后，主页的「找搭子」进入列表。支持活动类型筛选、正在招募 / 我参加的 / 我发起的列表、分页、发布、详情、加入和退出。
- app：主页显示「赴约 X 次，鸽过 Y 次」、靠谱值与本月豁免状态；「我参加的搭子局 / 赴约确认」进入历史活动。详情中可确认其他成员赴约或缺席。
- admin：「搭子局管理」按学校查看、下架、恢复与检查成员；「靠谱值与赴约记录」查看成员计数、判定结果与标记人明细。

## 业务规则与本次明确的默认值

- 活动人数包含发起人，上限允许 2–100 人；发起人自动加入，不能自行退出。普通成员仅在活动时间前可加入或退出。
- 校友可以查看本校搭子内容和既有活动记录；发布和加入均由服务端拒绝，HTTP 403，同时保留统一响应 `code=40300`。
- 达到人数上限自动标记 `full`，退出后恢复 `recruiting`。活动到时从招募查询中立即过滤；前台每秒更新到期展示，定时扫描同步 `ended`。
- 确认期限默认 7 天；可用 `punctuality.confirm-days` 配置为 1–30 天。期限精确到北京时间，达到截止时间即停止评价，未生效记录转为 `abandoned`，不加不扣。
- 每局、每名被评价人，赴约只累计一次；同一个标记人只能提交一次评价，不能重复或修改。
- 发起人标记缺席，或两个不同的其他成员标记缺席后，缺席判定生效。发起人本人缺席也由其他两名成员判定。
- 当月首次有效缺席自动使用豁免，不增加缺席次数，并向当事人写入「已使用本月请假豁免」通知。第二次起增加缺席次数。
- 若同一局此前已记录赴约，后续满足有效缺席条件时先撤销该局赴约计数，避免同一局同时累计赴约和缺席。
- 靠谱值定义为 `max(successCount - noShowCount, 0)`，达到 10 时帖子排序优先并展示「靠谱置顶」。
- 月度豁免按 `Asia/Shanghai` 日历月计算。统一扫描更新月份，评价事务也在锁定用户行后检查月份，处理漏跑扫描及不同活动并发评价。
- 所有新内容查询都有学校条件。新接口的用户、帖子、通知和记录 ID 均作为字符串返回，避免 JavaScript 对雪花 ID 的精度损失。

## 数据模型与迁移

新增 `V2026100301__buddy_and_punctuality.sql`，不修改已合入的认证迁移。

- `post`：统一帖子底座，以 `type` 区分模块，预留地图、胶囊、标签、淡出、回校局字段。本次开放的接口仅查询 `type=buddy`。
- `post_member`：活动成员，唯一约束 `(post_id,user_id)`。
- `punctuality_vote`：标记人、被评价人、活动、结果与时间，唯一约束防重复投票。
- `punctuality_record`：每局每人的最终结算记录，唯一约束防重复结算。
- `punctuality_notice`：豁免通知与已读状态。
- `unilink_user`：追加 `success_count`、`no_show_count`、`exempt_used`、`exempt_month`。使用本模块独立映射，不修改认证模块的 User/VO/store。

新表及用户计数表明确使用 InnoDB。部分开发环境默认存储引擎为 MyISAM，不能依赖默认引擎实现事务或行锁。迁移会将用户表转换为 InnoDB。

`UnifiedLifecycleScheduler` 是唯一新增的 `@Scheduled` 扫描。后续模块通过 `LifecycleStep` 注册扫描阶段，复用同一调度，不另起轮询。当前实现搭子/回校到期、地图淡出、豁免重置及确认超时；胶囊和群的完整功能由对应模块接入。

## 接口

所有路径均位于应用 `/api` 前缀下，登录使用既有 Bearer token。

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/buddy/posts?mode=active&category=study&page=1&pageSize=20` | 本校列表；mode 可为 active/mine/participating |
| POST | `/buddy/posts` | 发布搭子局 |
| GET | `/buddy/posts/{id}` | 详情与成员评价状态 |
| POST / DELETE | `/buddy/posts/{id}/join` | 加入 / 退出 |
| GET | `/punctuality/me` | 当前用户靠谱值与豁免 |
| POST | `/punctuality/posts/{id}/marks` | `{targetId:"...",result:"attended"或"absent"}` |
| GET | `/punctuality/notices` | 未读豁免通知 |
| PUT | `/punctuality/notices/{id}/read` | 标记当前用户通知已读 |
| GET | `/admin/buddy/posts?schoolId=1` | 学校范围内的管理列表 |
| GET | `/admin/buddy/posts/{id}?schoolId=1` | 管理详情 |
| PUT | `/admin/buddy/posts/{id}/moderation` | `{schoolId:1,hidden:true,reason:"..."}` |
| GET | `/admin/punctuality/users?schoolId=1` | 成员靠谱值列表 |
| GET | `/admin/punctuality/records?schoolId=1` | 判定记录 |
| GET | `/admin/punctuality/posts/{id}/votes?schoolId=1` | 标记人明细 |

发布请求示例：

```json
{
  "title": "一起自习",
  "content": "带好自己的学习资料",
  "category": "study",
  "activityTime": "2026-10-10T19:00:00",
  "locationText": "图书馆一楼",
  "capacity": 4,
  "threshold": "菜鸟友好"
}
```

时间须晚于当前北京时间。category 为 meal/sport/study/carpool/other（吃饭/运动/自习/拼车/其他）；threshold 为选填自定义文本，最多 80 字；空白表示不限门槛。历史 beginner/basic 记录继续显示为菜鸟友好/需要基础。新增 V2026100601__buddy_custom_threshold.sql 扩容字段，不修改已有迁移。
按本次需求，发布和筛选选项将「演出」替换为「拼车」。已有 show 记录保留历史分类，不重新归类为拼车。

## 本地启动与验证

已有 MySQL、`unilink` 数据库和 `application-local.yml` 时，在三个 PowerShell 终端分别执行：

```powershell
cd D:\Software_Engineering\UniLink\server
$env:JAVA_HOME = 'E:\Java'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

```powershell
cd D:\Software_Engineering\UniLink\app
npm.cmd run dev:h5
```

```powershell
cd D:\Software_Engineering\UniLink\admin
npm.cmd run dev
```

代码更新后需要重新启动服务端，让 Flyway 执行新迁移。

常规检查：server `mvn compile`、`mvn test`；app `npm run lint`、`npm run type-check`、`npm run build:h5`；admin `npm run lint`、`npm run type-check`、`npm run build`。

真实 MySQL 验证：

```powershell
cd D:\Software_Engineering\UniLink\server
$env:BUDDY_MYSQL_TEST = 'true'
mvn test
Remove-Item Env:BUDDY_MYSQL_TEST
```

`BuddyMysqlTest` 从本机配置读取连接信息，创建带时间戳的独立测试数据库，执行 Flyway 和 HTTP/事务测试，结束后删除该测试数据库。普通 `mvn test` 跳过这组数据库测试，不要求 CI 配置 MySQL。

验收覆盖：满员并发、重复加入、退出后重新招募、到期过滤、跨校隔离、校友 HTTP 403、普通成员两票判定、发起人缺席、月度豁免并发、通知已读、重复计分、超时放弃、排序置顶、管理员权限及学校范围、标记人溯源、HTTP 发布/加入/确认流程及字符串 ID。

## 公共接入与兼容性

公共接入仅包括 `app/src/pages.json` 页面注册、`admin/src/router/index.ts` 两个路由和 `admin/src/views/LayoutView.vue` 两个菜单。按 AGENTS.md 的队长知会与单独 PR 约定审查；对应差异单独导出。

既有接口路径、VO 字段和错误码含义不变；本次只新增模块接口。认证模块源文件、公共请求封装、公共错误码、公共 store、application.yml 和旧迁移均保持原样。

代码回滚会保留已迁移的数据库及数据，旧代码可继续读取原有字段。数据库迁移采用前向修复，不删除已有用户计数或活动证据。
