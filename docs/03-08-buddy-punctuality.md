# 03 找搭子与两小时退局保护

## 规则摘要
- 移除原「靠谱值评分」、「本月请假豁免卡」及「赴约争议核实」模块。
- **两小时退局保护**：
  - **开场前 > 2 小时退出**：`DELETE /buddy/posts/{id}/join` 直接自由无责退出并释放名额。
  - **开场前 ≤ 2 小时退出**：直接调用 `DELETE` 返回错误码 `30304`；成员须调用 `POST /buddy/posts/{id}/leave-requests` 填写退出理由，系统自动将退局说明通过私聊发送给发起人，并生成 `kind = 'leave_request'` 的待办确认。
  - **发起人确认**：发起人通过 `POST /activities/changes/{changeId}/response`（`accept` 同意 / `reject` 拒绝）在搭子详情页或「我的活动 - 待处理」中处理；仅在发起人确认同意后才释放名额完成退局。
