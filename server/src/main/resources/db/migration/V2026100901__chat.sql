-- 功能 2：好友、拉黑、会话、消息与破冰卡。消息表使用 chat_message，避免与通用 message 混淆。

CREATE TABLE friend_request (
    id           BIGINT       NOT NULL PRIMARY KEY,
    school_id    BIGINT       NOT NULL,
    from_user_id BIGINT       NOT NULL,
    to_user_id   BIGINT       NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   DATETIME     NOT NULL,
    updated_at   DATETIME     NOT NULL,
    KEY idx_friend_request_to (school_id, to_user_id, status, id),
    KEY idx_friend_request_from (school_id, from_user_id, status, id)
) ENGINE=InnoDB;

CREATE TABLE friendship (
    id         BIGINT      NOT NULL PRIMARY KEY,
    school_id  BIGINT      NOT NULL,
    user_low   BIGINT      NOT NULL,
    user_high  BIGINT      NOT NULL,
    status     VARCHAR(16) NOT NULL,
    created_at DATETIME    NOT NULL,
    updated_at DATETIME    NOT NULL,
    UNIQUE KEY uk_friendship_pair (school_id, user_low, user_high),
    CONSTRAINT chk_friendship_order CHECK (user_low < user_high)
) ENGINE=InnoDB;

CREATE TABLE blocklist (
    id         BIGINT   NOT NULL PRIMARY KEY,
    school_id  BIGINT   NOT NULL,
    blocker_id BIGINT   NOT NULL,
    blocked_id BIGINT   NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_block_pair (school_id, blocker_id, blocked_id),
    KEY idx_block_blocked (school_id, blocked_id)
) ENGINE=InnoDB;

CREATE TABLE conversation (
    id         BIGINT   NOT NULL PRIMARY KEY,
    school_id  BIGINT   NOT NULL,
    user_low   BIGINT   NOT NULL,
    user_high  BIGINT   NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_conversation_pair (school_id, user_low, user_high),
    KEY idx_conversation_low (school_id, user_low, updated_at),
    KEY idx_conversation_high (school_id, user_high, updated_at),
    CONSTRAINT chk_conversation_order CHECK (user_low < user_high)
) ENGINE=InnoDB;

CREATE TABLE chat_message (
    id              BIGINT       NOT NULL PRIMARY KEY,
    school_id       BIGINT       NOT NULL,
    conversation_id BIGINT       NOT NULL,
    sender_id       BIGINT       NOT NULL,
    content         VARCHAR(500) NOT NULL,
    created_at      DATETIME     NOT NULL,
    KEY idx_chat_message_conv (school_id, conversation_id, id),
    KEY idx_chat_message_sender (school_id, conversation_id, sender_id, id)
) ENGINE=InnoDB;

CREATE TABLE icebreaker_card (
    id              BIGINT   NOT NULL PRIMARY KEY,
    school_id       BIGINT   NOT NULL,
    conversation_id BIGINT   NOT NULL,
    topics          TEXT     NOT NULL,
    created_at      DATETIME NOT NULL,
    updated_at      DATETIME NOT NULL,
    UNIQUE KEY uk_icebreaker_conversation (school_id, conversation_id)
) ENGINE=InnoDB;
