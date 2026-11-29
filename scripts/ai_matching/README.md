# UniLink 智能成局算法原型

该目录实现一套可训练、可单测的算法原型，不修改 `functions.md`、数据库迁移、Spring 公共配置或现有找搭子接口。

## 已实现架构

```text
USER / INTENT / POST / ACTIVITY / KEYWORD
                    │
                    ▼
        2-layer Heterogeneous Graph Transformer
                    │
      ┌─────────────┴──────────────┐
      ▼                            ▼
三类两两兼容度预测头       Set Transformer 候选组编码器
意向-意向 / 意向-帖子 / 帖子-帖子       │
                                      ▼
                         Hierarchical Masked PPO
             WAIT / CREATE_GROUP / EDIT_GROUP / SHOW_GROUP
```

核心实现：

- `unilink_matching/models.py`
  - 类型专用输入投影；
  - 两层 HGT，关系专用注意力与消息矩阵；
  - 意向—意向、意向—帖子、帖子—帖子三个独立兼容度预测头；
  - 无位置编码的 Set Transformer 和注意力池化；
  - 四类动作、变长候选指针、Action Mask 与价值网络。
- `unilink_matching/environment.py`
  - 候选组版本控制和自动失效清理；
  - 同校、实体有效性、帖子数量上限、重复展示冷却等硬约束；
  - 同一用户多个实体可共存，但用户席位按 `userId` 去重；
  - 帖子合并需要所有发布者确认，并创建带 `sourcePostIds` 的新正式活动。
- `unilink_matching/policy.py`
  - 分层动作采样；
  - 只计算当前动作所需参数的联合概率；
  - 为 PPO 重新计算动作 log-probability 和 entropy。
- `unilink_matching/training.py`
  - GAE；
  - PPO clipped objective、价值损失和熵奖励。
- `unilink_matching/synthetic_data.py`
  - 读取固化后的最终标签配置；
  - 生成用户、意向、帖子、异构图边和三类两两兼容样本；
  - 生成包含未来到达、耐心、接受概率和退出概率的 PPO 场景；
  - 将模型可见记录与模拟器隐藏变量分开保存，防止标签泄漏。
- `unilink_matching/online_simulator.py`
  - 用户按时段变化的泊松过程随机到达；
  - 用户耐心、接受、忽略、响应延迟、退出和帖子合并确认均按隐藏概率发生；
  - 每一步根据实时状态枚举合法的等待、创建、编辑和展示动作；
  - 相同用户可以出现在多个候选组，正式选择后触发失效清理；
  - 用有效组数量、活跃需求覆盖率和成员集合多样性的势能差塑造奖励。
- `unilink_matching/online_model.py`
  - 每次在线决策都从实时 `USER / INTENT / POST / ACTIVITY / KEYWORD` 图运行两层 HGT；
  - 三类兼容度头的输出融合进实体候选表示，并用可见标签增加辅助损失；
  - 每个候选组的成员集合经 Set Transformer 编码后交给 PPO 指针头。
- `unilink_matching/online_training.py`
  - 直接从在线环境收集 rollout；
  - 使用动态分层动作分布、兼容度辅助损失、GAE 和 PPO clipped objective 更新整套模型；
  - 将一个 minibatch 的异构图拼成无跨图边的 disjoint graph，一次完成 HGT/兼容度头/Set Transformer 的 GPU 前向与反向；
  - 每轮用固定留出种子做可复现的温度 + top-k 评估，并按留出奖励保存最佳 checkpoint；
  - 不需要提前生成固定 PPO 轨迹。

具体动作概率采用条件分解，不再把所有组合摊平成一个大分类：

```text
动作类型
├─ WAIT → 等待时长
├─ CREATE_GROUP → 实体
├─ EDIT_GROUP → 候选组 → 添加/移除 → 实体
└─ SHOW_GROUP → 候选组 → 用户
```

PPO 使用各层条件概率之和作为联合 log-probability，并用熵的链式法则计算精确联合熵。动态合法性掩码仍来自同一套业务状态机。

## 与最终标签方案的对应

模型输入保留活动类别、开始/结束时间、人数容量、关键词和历史行为。以下内容不进入图特征或 PPO 状态：

- 校园地点和距离；
- 拼车出发地、目的地及额外出发时间窗；
- 饮食安全和饮食偏好。

这些长尾信息仍由候选组详情和私聊承接。时间采用公共空闲时长、时间差、区间覆盖率等连续特征，可以学习模糊匹配，不要求完全重叠。

## 本地运行

本机已有 `RL` Conda 环境和 PyTorch 2.8，可直接运行：

```powershell
cd scripts/ai_matching
conda activate RL
python -m unittest discover -s tests -v
python demo.py
python generate_data.py --output generated/default
python benchmark_action_distribution.py --output training_runs/stress/active-demand-32-64-128.json
python train_online.py --train-id graph-001 --updates 8 --rollout-steps 96 --eval-seeds 4 --entropy-initial 0.01 --entropy-final 0.001 --decode-temperature 0.8 --decode-top-k 2 --log-every 1
python evaluate_online.py --checkpoint training_runs/graph-001/best-checkpoint.pt --seeds 100 --eval-id graph-001-100seed --decode-temperature 0.8 --decode-top-k 2
```

其他机器如果环境中还没有 PyTorch，再根据 `requirements.txt` 安装依赖。

`demo.py` 会完成：

1. 一次 HGT 兼容度监督训练反向传播；
2. 候选组 Set Transformer 编码；
3. 一次分层 Masked PPO 训练反向传播；
4. 多帖子候选组、用户去重、展示详情、发布者确认和正式合并的状态机演示。

该演示只使用小规模随机张量，不是长耗时训练任务。

## 模拟数据输出

`generate_data.py` 默认生成以下文件：

- `users.jsonl`：同校范围、身份资格、活动偏好和可为空的历史反馈；
- `entities.jsonl`：意向与帖子、固定二级项目、一个或多个时间窗、人数、截止时间、组织意愿和 1–5 个关键词；
- `pair_samples.jsonl`：意向—意向、意向—帖子、帖子—帖子兼容样本及六维模型特征；
- `graph.json`：用户、意向、帖子、活动项目和关键词节点及其关系；
- `simulator_hidden.jsonl`：仅供模拟器使用的耐心、接受概率、响应延迟、退出概率和帖子合并接受概率；
- `ppo_scenarios.jsonl`：分学校的实体到达事件、动作集合、奖励和候选组约束；
- `metadata.json`：随机种子、划分比例、字段顺序、数据量和数据集指纹。

标签配置固化在 `data/final_label_schema.json`。活动目录、模型字段和状态机约束分别以最终表格的对应工作表为准。算法输入明细标记为舍弃的字段不会因高层建议表中的旧选择而重新进入模型。

## 在线仿真训练

`train_online.py` 会创建持续变化的校内用户池。基础到达率在每个 episode 随机采样，并按凌晨、午间和晚间时段调整。每位模拟用户拥有仅供环境使用的隐藏行为参数，策略只能观察等待时间、实体状态、候选组、曝光次数和供需状态。

新训练默认使用 `--model graph`，即完整的 HGT + 兼容度头 + Set Transformer + PPO。只有在复现实验或加载早期 PPO-only 架构时才使用 `--model legacy`。已经生成的 `baseline-001` 属于 legacy checkpoint；它的正式评估不能反向证明图模型效果，完整图模型需要另起 train-id 重新训练。

环境不会预先保存固定轨迹。PPO 每次执行一个动作后，环境推进时间、产生新用户、处理延迟响应、模拟退出和清理失效实体，再返回下一状态和奖励。检查点和日志默认保存在对应的 `training_runs/<train-id>/` 目录，该目录不会提交到 Git。

### 科研竞赛组队

在本目录用同一套训练、评估和压测入口启动科研竞赛域：

```powershell
python train_online.py --domain team --train-id team-001 --device cuda
python evaluate_online.py --checkpoint training_runs/team-001/best-checkpoint.pt --seeds 100 --eval-id team-001
python benchmark_action_distribution.py --domain team --tiers 32,64,128
```

- `data/team_label_schema.json` 保存最终输入决议、82 项竞赛和 46 个科研方向。三个待定项暂缓，竞赛等级仅作为目录属性。短关键词、具体空闲时段、个人匹配截止、导师或学院加权等已舍弃字段不进入此域模型。
- 复用 HGT、Set Transformer、分层 PPO、熵退火、留出评估、最佳检查点和温度／top-k 解码。新增岗位、技能、赛道节点和带 `gapId` 的意向—岗位辅助头。岗位对的兼容度标签是仿真评分，正式匹配效果以留出场景和后续真实反馈验证。
- 默认每轮仿真覆盖 7 天，以 30 分钟为基础时间步。三档等待为 30 分钟、12 小时和 24 小时，均可采样。需求充足时的长等待成本通过奖励处理。续训需保留 `--domain team`。
- 候选组可比较多个招募去向，每个去向独立计算岗位覆盖，同一个人至多占一个席位。模拟器按申请、邀请预留、确认、拒绝或到期推进，培养策略关注真实入队和岗位填补。意向组可展示，正式新建队伍暂未接入。日志的 `events(A/I/J)` 分别表示申请、邀请和接受。
- 压测分别报告已构图时的模型决策延迟和包含观察构建的总延迟。科研竞赛检查点由评估脚本自动识别。现有搭子 ONNX 导出与 Java 接口继续使用搭子专用张量协议。

#### GPU 训练

`--device cuda` 默认在支持的显卡上启用 BF16，并批量处理多个独立仿真环境的图；每轮 rollout 总样本数及每个环境单独计算 GAE 的口径保持一致。默认会在能整除 rollout 样本数的 1、2、4、8 中选择最多的环境数。PPO 概率、熵和损失使用 FP32；日志含采样、更新和留出评估的分段耗时 `R/U/E`。

```bash
conda activate lerobot
python train_online.py --domain team --device cuda --rollout-envs 8 --rollout-steps 96 \
  --minibatch-size 32 --train-id team-cuda
```

上面的环境名对应本次 ROG 验证机器，可换成已有的 CUDA PyTorch 环境。显存不足时把 `--minibatch-size` 降到 16，再按需降低 `--rollout-envs`。需要 FP32 对照时使用 `--precision fp32`；需要复现单环境采样口径时使用 `--rollout-envs 1`。

满载训练和匹配质量验证可追加 `--active-users 128`。每个仿真场景开局有 128 名不同用户，并发人数上限也是 128，之后仍会出现退出和新用户到达。同一用户可以拥有意向和招募帖，需求数可超过人数。每步从活跃需求池预筛最多 32 条需求，动作头最多定位 24 名用户。检查点会记录人数设置，独立评估会自动使用同一设置。

`--dense-training` 使用 128 人开局和并发上限，低于 112 人时加快补充。每步轮换关注用户，最多观察 64 条需求、48 名用户和 10 个候选组。可用 `--updates 100 --end-update 20 --fast-feedback` 跑快速反馈试训，之后以 `--resume-from` 恢复并去掉快速反馈选项。正常反馈的固定留出评估每轮执行，优先按填岗数、重复展示数和回报依次保存最佳权重。诊断发现有效展示很少时，可用 `--demonstration-steps 4096 --demonstration-epochs 12` 从仿真规则示范预热，之后 PPO 继续自主采样。

密集场景的新有效展示指一次发给申请者、至少包含一个新可申请岗位的候选组展示。申请、邀请和入队分别奖励 0.10、0.25 和 3.00，首次有效展示成本 0.005，12 小时内只包含未变化且已展示岗位的重复展示成本 0.05。长等待通过奖励处理。可在 `evaluate_online.py` 追加 `--effective-show-budget` 给所有策略施加相同的有效展示上限，同时记录实际用量、每百次有效展示填岗数及共同达到预算的种子。

长跑可追加 `--checkpoint-every 1`，每轮原子替换 `latest-checkpoint.pt`，重启时可从该文件续训并保留最佳模型。续训时可以显式调低 `--learning-rate`，配合 `--target-kl 0.03` 在 minibatch 估计的 PPO KL 超过阈值时提前结束本轮更新。

等预算评估达到展示上限后，统一将已有申请和邀请推进到该场结束，避免继续运行只会影响候选组状态的策略推理。

#### 科研竞赛后端推理

Spring 随包加载 `models/unilink-team-matching.onnx` 和赛事、科研方向目录。在 App 的「科研组队 → 匹配推荐」中，后端用技能卡作为意向、在同校目标赛事下仍可申请的招募作为帖子构建图。当前表单未采集的赛道、协作方式等字段按未知处理。每次最多预筛 128 个队伍，为当前申请者保留最多 63 个队伍及其岗位进入 ONNX。Java 原生推理在候选组中按温度 0.8、分层 top-2 采样，优先展示选中的组内队伍，其余名额按同一模型的岗位分数补充。申请、邀请与入队走既有流程。

后台「组队科研管理」会显示模型状态。模型加载失败、推理失败或繁忙时，接口可用规则推荐。可通过 `TEAM_MATCHING_ENABLED=false` 切换规则推荐，或设置 `TEAM_MATCHING_MODEL_PATH` 指定兼容权重文件。更换模型后重启后端即可。

```bash
python export_team_onnx.py --checkpoint training_runs/team-128-v2-local/best-checkpoint.pt \
  --output ../../server/src/main/resources/models/unilink-team-matching.onnx
```

### 多候选组奖励

候选组塑形奖励使用动作前后的状态势能差，不会因为候选组单纯存活或反复等待而持续加分。势能由三部分组成：

- 有效组数量：有效组至少包含 2 个实体和 2 个去重用户，目标数量随活跃需求数动态变化，上限为候选组窗口大小；
- 活跃需求覆盖率：统计被至少一个有效候选组覆盖的去重意向/帖子；
- 成员集合多样性：使用候选组实体集合间平均 Jaccard 距离。

成员集合完全相同的候选组只计为一个有效组，因此复制候选组不能刷数量或覆盖奖励；近似重复组会因多样性低而少得奖励。创建单例组只有操作成本，把它编辑成有效组后才会产生正向势能增量。三个系数固化在 `data/final_label_schema.json`。

### 长等待软约束

当状态中没有有效候选组，但至少存在一对来自不同用户、未拉黑、容量可容纳且兼容度不低于 0.5 的活跃需求时，选择 30/120 分钟等待会额外产生每 30 分钟 `-0.15` 的塑形惩罚。这个判断只进入奖励：三种等待时长的 mask 始终保持可用，不会在训练或部署时用规则强行屏蔽长等待。

### 熵退火、留出评估与约束解码

训练默认把 entropy 系数从 `0.01` 线性退火到 `0.001`。每个 update 完成后，使用同一组固定留出种子和固定采样器种子执行完整 episode，因此不同 update 的指标可以直接比较且可重复。推理不再使用纯 argmax，而是在动作树的每一层先保留合法 top-2，再以温度 0.8 采样；Action Mask 仍然优先应用，非法动作不会因 top-k 而恢复。

每个训练目录同时保存：

```text
training_runs/<train-id>/train.log
training_runs/<train-id>/checkpoint.pt
training_runs/<train-id>/best-checkpoint.pt
```

`checkpoint.pt` 是最后一轮状态，`best-checkpoint.pt` 是固定留出集平均奖励最高的一轮，正式评估和部署优先使用后者。

训练中断后可用新的 `train-id` 从已有 checkpoint 续跑；`--updates` 表示续跑后的总轮数，模型、AdamW 状态、历史轮次和熵退火进度都会恢复：

```powershell
python train_online.py --train-id graph-001-resume --updates 50 --resume-from training_runs/graph-001/best-checkpoint.pt --device cuda
```

### 32/64/128 活跃需求压力测试

`benchmark_action_distribution.py` 默认构造 10 个候选组、24 个候选用户以及 32/64/128 个活跃意向或帖子的最坏全合法动作窗口。每档分别测量：

- Actor-only 前向；
- 分层具体动作分布；
- HGT + 兼容度头 + Set Transformer + PPO 的完整决策；
- P50/P95 延迟、具体动作数和 P95 吞吐量。

默认 CPU P95 预算为 100 ms，任一档超过预算时脚本以非零状态退出；可用 `--p95-budget-ms` 调整。默认每档预热 10 次、正式测量 50 次，JSON 结果可通过 `--output` 保存。

### 训练进度与日志

不传 `--train-id` 时，程序按北京时间和随机种子生成，例如 `train-20261125-173000-s20261125`。每次训练写入独立目录：

```text
training_runs/<train-id>/train.log
training_runs/<train-id>/checkpoint.pt
training_runs/<train-id>/best-checkpoint.pt
```

`train.log` 与终端正常训练输出完全一致。`--log-every 5` 表示每 5 次 update 打印一行；首轮和最后一轮始终打印。表头使用 ASCII，避免 Windows 终端乱码。`events(S/G/M)` 分别表示正式选择、正式成局和帖子合并，`actions(W/C/E/S)` 分别表示等待、创建、编辑和展示。每行同时显示当前奖励、近 10 轮平均奖励、活跃用户、活跃/有效候选组、候选组塑形奖励 `cgR`、loss、兼容度辅助损失、entropy 及其当前系数、KL，以及固定留出集的奖励/选择率/等待占比。留出奖励刷新最佳值时会立即记录 `Best` 行并覆盖保存 `best-checkpoint.pt`。同一个显式 `train-id` 不允许覆盖已有运行。

### 正式评估

`evaluate_online.py` 默认使用互不重复的留出种子，对比三种策略：

- checkpoint 的固定种子温度 + top-k 约束采样策略；
- 只使用产品可见字段的规则启发式策略；
- 先均匀选择动作类型、再均匀选择合法具体动作的随机策略。

规则启发式会根据活动项目、模糊时间兼容、关键词、人数、等待时长、截止时间和候选组状态执行“建组—加人—展示”，不会读取模拟器隐藏的接受概率、忽略概率、耐心或退出概率。结果写入 `training_runs/evaluations/<eval-id>/report.json` 和逐 episode 的 `episodes.csv`，包含均值、标准差、95% 置信区间、分位数及逐种子配对差异。CPU 默认并行使用最多 4 个进程；需要串行复现时传 `--workers 1`。

## Java 原生业务推理

在线业务使用训练留出集表现最好的 checkpoint，而不是最后一次更新。checkpoint 先离线导出为 ONNX；导出命令会同时使用零输入和含真实图边、两类实体、候选组的非零输入，对比 PyTorch 与 ONNX Runtime 的全部动作头：

```powershell
cd C:\Documents\2026_second_half\UniLink\scripts\ai_matching
conda activate RL
python export_onnx.py
```

产物为 `server/src/main/resources/models/unilink-matching.onnx`。Spring 启动时由 JVM 内的 ONNX Runtime 直接加载，不需要启动 `serve_inference.py`、Python 进程或 8091 端口。后端把同校真实有效意向与帖子转换为与训练一致的异构图状态，用温度 0.8、分层 top-2 约束采样执行每次最多 48 个动作、2 次 rollout，并只返回模型已经执行“展示候选组”动作的方案。学校、完整有效需求快照与五分钟时间桶会生成稳定 SHA-256 指纹，同一时间桶内的相同快照直接复用最多 128 份的 JVM 进程内 LRU 结果。需求变化会立即重新推理，需求不变时也会每五分钟重新评估等待时长。该缓存不持久化，进程重启后自动清空。

每个学校单轮最多送入 128 条有效意向/帖子，按创建时间优先处理等待更久的需求；checkpoint 的图观察窗口为 32，策略通过连续动作维护窗口中的候选组。该边界与 32/64/128 活跃需求压力测试一致，超过 128 条的需求会在前面的需求成局、取消或过期后进入下一轮，而不是被丢弃。

模型只提出候选方案，不直接写数据库。Java 动作状态机先限制用户去重、人数容量与每组帖子数；业务服务落库前仍会验证实体来源、时间、分数、重复签名和拉黑关系。跨校隔离、并发版本、正式选择优先级及落库事务继续由 Java/MySQL 负责。ONNX 文件缺失、损坏、版本不兼容或推理异常时，后端明确降级到规则启发式策略，不会让找搭子主流程不可用。

运行参数：

- `AI_MATCHING_ENABLED=true|false`：模型总开关；关闭后直接使用规则启发式策略；
- `AI_MATCHING_MODEL`：可选的外部 ONNX 文件路径，默认使用 JAR 内的 `classpath:/models/unilink-matching.onnx`；
- 温度 0.8、top-k 2、2 次 rollout 与 48 步动作上限固化为本 checkpoint 的部署合同，避免线上配置与正式评估口径漂移。

## 生产接入边界

生产环境保持“一套共享模型、每个后端实例一份 ONNX Session”，用户和正式候选组状态保存在数据库中。当前 Spring 已负责真实标签编码、异构图构造、Action Mask、分层采样和业务二次校验；正式加入、帖子合并和创建新活动继续由 Java 事务服务执行。流量扩大后可横向扩展完整后端实例，并将候选结果缓存放入 Redis，但不应为每个用户各加载一份模型。

本原型的 `CandidateGroupEnvironment` 是训练环境和规则参考，不代替生产数据库事务。

