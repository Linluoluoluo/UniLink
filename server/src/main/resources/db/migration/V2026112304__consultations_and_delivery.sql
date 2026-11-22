ALTER TABLE conversation ADD COLUMN request_state VARCHAR(16) NOT NULL DEFAULT 'new';
ALTER TABLE conversation ADD COLUMN initiator_id BIGINT NULL;
ALTER TABLE conversation ADD COLUMN context_post_id BIGINT NULL;
ALTER TABLE conversation ADD COLUMN context_title VARCHAR(120) NULL;
ALTER TABLE conversation ADD COLUMN context_summary VARCHAR(300) NULL;
-- 保留历史会话的使用权；新建会话执行咨询接受规则。
UPDATE conversation SET request_state='accepted' WHERE EXISTS(SELECT 1 FROM chat_message m WHERE m.conversation_id=conversation.id);
ALTER TABLE chat_message ADD COLUMN client_id VARCHAR(80) NULL;
ALTER TABLE chat_message ADD UNIQUE KEY uk_message_client (school_id,sender_id,client_id);
ALTER TABLE chat_group_member ADD COLUMN muted BOOLEAN NOT NULL DEFAULT FALSE;
