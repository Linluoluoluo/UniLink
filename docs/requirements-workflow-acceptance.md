# 需求分析流程实现与验收

本轮以队长确认的最终需求分析 PPT 和逐页讲稿为基准。数据库通过新增 Flyway 迁移更新；不修改已合入的迁移。

## 业务流程

- 活动开始和结束分开；满员是人数条件。时间地点变更通知成员，确认期限早于原、新开始时间。接受保留名额，退出或超时保留退出原因并释放名额。发起人取消通知成员；转让由接任者确认。
- 科研申请必须指定岗位。审批通过产生邀请和预留，不立即入队；接受、拒绝、撤回和过期在队伍行锁下完成。已加入加预留不得超过名额，换岗确认前保持原岗位。
- 缺席报告先核实，单方面报告不直接扣分。用户可补充说明或申诉；后台确认或更正时更新唯一当前结果，并以差量修正累计次数，保存操作者、理由及前后结果。
- “我的活动”汇总变更、邀请与赴约核实待办。业务通知持久化，在线消息仅作提示。普通群消息按群汇总，静音设置独立保存。
- 新咨询等待接受或回复；等待中不因时间经过而恢复发送，拒绝后停止触达。客户端消息标识用于重试去重。
- 树洞封禁只限制树洞发言，校园认证保持有效。匿名响应不含真实身份字段；处置写审计历史。

## 接口兼容说明

- 搭子与回校局详情增加 `endTime`。`status` 增加 `ongoing` 与 `cancelled`，人数已满由 `joinedCount >= capacity` 判断。
- 组队申请增加必填 `gapId`、`availability` 和选填作品链接；通过申请返回 `invited`，不再返回立即入队的 `accepted`。
- 岗位邀请确认接口 `/team/invitations/{id}/response`；关闭原因保存在 `closeReason`。
- 原赴约标记接口仍可调用，但改为提交核实报告，不直接改变计数。
- 新咨询的发送限制不再返回24小时倒计时。好友体系保持独立。

## 邮件与手机地图配置

复用 main 已合入的 SMTP 和测试收件箱，配置参见 `docs/05-email-mailpit.md`。实际外部邮件需要有效 SMTP 凭据；密钥只放环境变量或不入库的本地配置。

手机地图使用 `/static/mobile-map/index.html` 的 web-view，地图脚本随包发布，帖子与地点通过数据桥传入，URL 不携带令牌。可通过 `VITE_MAP_TILES_URL` 指定支持范围请求的 PMTiles HTTPS 地址；WebGL 或瓦片不可用时保留地点和内容列表。安卓、iOS、鸿蒙需要分别实机验收；H5 构建不代表实机验收通过。

## 可复现的质量验收

1. 服务端 `mvn compile`、`mvn test`；app 的 lint、type-check、build:h5；admin 的 lint、type-check、build。
2. 设置 `WORKFLOW_MYSQL_TEST=true` 后运行 `mvn -Dtest=WorkflowMysqlTest test`。测试创建并仅清理独立的 `unilink_workflow_verify_` 数据库，覆盖真实迁移、事务、并发邀请、成员历史、申诉和消息去重。
3. 定期备份：用系统定时器调用 `python scripts/quality/backup_restore.py backup --database unilink --file <新的备份路径>`。数据库连接由 `DB_HOST`、`DB_PORT`、`DB_USERNAME`、`DB_PASSWORD` 提供；按部署环境设置 `MYSQL_BIN` 和 `MYSQLDUMP_BIN`。
4. 恢复演练：`python scripts/quality/backup_restore.py restore --database unilink_restore_<唯一名称> --file <备份路径>`，拒绝覆盖现有数据库，校验成员、人数、孤立关系和岗位预留，并输出耗时报告。恢复库保留供核对，不自动删除。
5. 延迟采样：`sample_latency.py` 最多每路由100次、并发5，要求填写设备、网络、数据量等环境说明。令牌只读 `UNILINK_TEST_TOKEN`；报告标明仅是 API 延迟，页面主要内容显示时间须在浏览器或实机单独记录。
6. 人工易用性：邀请5名已认证新用户，无操作提示，记录能否在1分钟内完成报名并找到结果；达到4人通过才算达标。不得把自动化测试写成真实用户测试结果。

## 人工验收记录

| 验收项 | 设备与网络 | 数据量与负载 | 操作结果与用时 | 证据 |
| --- | --- | --- | --- | --- |
| 安卓地图与列表降级 | 待实机填写 | 待填写 | 待验收 | 待填写 |
| iOS地图与消息重试 | 待实机填写 | 待填写 | 待验收 | 待填写 |
| 鸿蒙地图降级 | 待实机填写 | 待填写 | 待验收 | 待填写 |
| 5名新用户报名测试 | 待填写 | 待填写 | 待验收 | 待填写 |
| 列表详情 P95 显示时间 | 待填写 | 待填写 | 待验收 | 待填写 |

官方参考：[Spring 邮件发送](https://docs.spring.io/spring-boot/reference/io/email.html)、[uni-app web-view](https://en.uniapp.dcloud.io/component/web-view.html)。
