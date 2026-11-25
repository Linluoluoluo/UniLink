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
```

其他机器如果环境中还没有 PyTorch，再根据 `requirements.txt` 安装依赖。

`demo.py` 会完成：

1. 一次 HGT 兼容度监督训练反向传播；
2. 候选组 Set Transformer 编码；
3. 一次分层 Masked PPO 训练反向传播；
4. 多帖子候选组、用户去重、展示详情、发布者确认和正式合并的状态机演示。

该演示只使用小规模随机张量，不是长耗时训练任务。

## 生产接入边界

生产环境应保持“一套共享模型、多份无状态推理实例”，用户和候选组状态保存在数据库或 Redis 中。推荐接入顺序：

1. 将现有帖子与后续意向数据转换为异构图快照；
2. 离线训练 HGT，并把 Top-N 兼容实体写入候选缓存；
3. 使用模拟环境训练 PPO；
4. Spring 服务只执行经过 Action Mask 的命令；
5. 正式加入、帖子合并和创建新活动继续由 Java 事务服务执行。

本原型的 `CandidateGroupEnvironment` 是训练环境和规则参考，不代替生产数据库事务。

