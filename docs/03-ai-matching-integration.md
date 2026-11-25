# 功能 3：智能成局接入说明

本次接入在现有找搭子生命周期上增加意向、智能招募帖子和候选组，不修改 `functions.md`。活动开始/结束、加入幂等、取消与赴约确认仍由原有业务服务负责。

## 应用闭环

1. 用户可发布一个或多个匹配意向。每条意向包含固定一级类型和二级项目、1–3 个时间段、最少/最多人数、最晚确定时间、组织意愿和 1–5 个关键词。
2. 用户发帖时可开启智能招募。帖子使用活动开始/结束时间作为模型时间窗，集合地点和活动说明只在详情中展示，不进入模型。
3. `BuddyMatchingPolicy` 接收同校有效意向和帖子。当前 `heuristic-v1` 是冷启动策略；训练模型接入时替换该接口的 Spring Bean，业务状态机不变。
4. 策略只提出候选成员集合。Java 服务再次执行同校、实体有效、用户去重、容量、帖子数量和版本约束，然后持久化候选组。
5. 同一用户可同时出现在多个候选组。首次接受候选组后写入唯一承诺记录，并从其他候选组移除；并发选择时数据库唯一键保证先提交者生效。若该候选组随后因成员拒绝、拉黑关系或过期而失效，系统释放承诺并恢复仍在截止时间内的意向/帖子。
6. 候选组达到最少人数且所有当前成员都接受后进入 `selected`。当前版本把它作为正式匹配结果展示，成员可从资料进入私聊；自动建群与多帖子合并为后续跨模块接入点。

## 接口

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/buddy/matching/catalog` | 读取固定活动目录和建议关键词 |
| GET / POST | `/buddy/matching/intents` | 查询或创建我的意向 |
| PUT / DELETE | `/buddy/matching/intents/{id}` | 更新或撤销有效意向 |
| GET | `/buddy/matching/candidate-groups` | 刷新并查看包含我的候选组，同时记录展示 |
| POST | `/buddy/matching/candidate-groups/{id}/decision` | 按候选组版本接受或拒绝 |
| GET | `/admin/buddy/candidate-groups` | 按学校审计策略、版本、成员和确认状态 |

## 模型输入契约

`BuddyMatchingPolicy.MatchingEntity` 与 `scripts/ai_matching/data/final_label_schema.json` 对齐：

- `entityType`、`entityId`、`ownerId`；
- `activityCategory`、`activityProject`；
- `timeWindows`；
- `minimumPeople`、`maximumPeople`；
- `deadline`、`organizerWillingness`、`keywords`。

训练模型可以额外从数据库快照计算等待时长、供需比、候选曝光次数、最优候选分差等 PPO 状态，但不能绕过 Java 事务服务直接写正式选择、成员关系或帖子状态。

## 当前冷启动策略

- 二级项目必须相同；
- 时间段可以重叠，也允许相距不超过 120 分钟的模糊候选；
- 关键词采用 Jaccard 相似度；
- 同一用户在组内只占一个席位；
- 任意方向存在拉黑关系的用户不会进入同一候选组；
- 每个候选组最多包含 3 个帖子；
- 供给不足以达到成员共同要求的最少人数时执行等待，不强行创建候选组。

该策略用于应用联调和展示，不替代正在训练的 HGT + Set Transformer + PPO 模型。
