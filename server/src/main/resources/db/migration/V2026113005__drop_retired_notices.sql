-- 清理已下线功能留下的通知：
-- consultation：旧版陌生人私聊确认通知，新版改为在「消息 · 私聊」里用未读红点提示，不再生成；
-- group-message 等 group- 开头：群聊已下线。
DELETE FROM workflow_notice WHERE kind = 'consultation' OR kind LIKE 'group-%';
