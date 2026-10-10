-- 功能 6：建群。群消息复用 chat_message，用 group_id 区分私聊。

ALTER TABLE chat_message
    MODIFY conversation_id BIGINT NULL,
    ADD COLUMN group_id BIGINT NULL AFTER conversation_id,
    ADD KEY idx_chat_message_group (school_id, group_id, id),
    ADD CONSTRAINT chk_chat_message_target CHECK (
        (conversation_id IS NOT NULL AND group_id IS NULL)
        OR (conversation_id IS NULL AND group_id IS NOT NULL)
    );

CREATE TABLE chat_group (
    id             BIGINT       NOT NULL PRIMARY KEY,
    school_id      BIGINT       NOT NULL,
    name           VARCHAR(40)  NOT NULL,
    owner_id       BIGINT       NOT NULL,
    source_post_id BIGINT       NULL,
    member_limit   INT          NOT NULL DEFAULT 50,
    last_active_at DATETIME     NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    created_at     DATETIME     NOT NULL,
    updated_at     DATETIME     NOT NULL,
    KEY idx_group_school_status (school_id, status, last_active_at),
    KEY idx_group_source_post (school_id, source_post_id)
) ENGINE=InnoDB;

CREATE TABLE chat_group_member (
    id         BIGINT   NOT NULL PRIMARY KEY,
    school_id  BIGINT   NOT NULL,
    group_id   BIGINT   NOT NULL,
    user_id    BIGINT   NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_group_member (school_id, group_id, user_id),
    KEY idx_group_member_user (school_id, user_id, group_id)
) ENGINE=InnoDB;
