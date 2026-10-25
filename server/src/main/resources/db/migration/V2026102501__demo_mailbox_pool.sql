CREATE TABLE demo_mailbox (
    slot       INT          NOT NULL PRIMARY KEY,
    email      VARCHAR(128) NULL,
    created_at DATETIME     NULL,
    UNIQUE KEY uk_demo_mailbox_email (email)
);

INSERT INTO demo_mailbox (slot) VALUES (1), (2), (3), (4);
