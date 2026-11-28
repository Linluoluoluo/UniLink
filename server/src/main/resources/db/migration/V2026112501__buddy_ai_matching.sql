ALTER TABLE post
    ADD COLUMN activity_project VARCHAR(40) NULL,
    ADD COLUMN minimum_people INT NULL,
    ADD COLUMN smart_recruitment BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN matching_deadline DATETIME NULL,
    ADD COLUMN organizer_willingness BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN match_keywords JSON NULL;

UPDATE post
SET minimum_people = 2
WHERE type = 'buddy' AND minimum_people IS NULL;

CREATE TABLE buddy_intent (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    activity_category VARCHAR(16) NOT NULL,
    activity_project VARCHAR(40) NOT NULL,
    time_windows JSON NOT NULL,
    minimum_people INT NOT NULL,
    maximum_people INT NOT NULL,
    matching_deadline DATETIME NOT NULL,
    organizer_willingness BOOLEAN NOT NULL DEFAULT FALSE,
    keywords JSON NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'active',
    committed_group_id BIGINT NULL,
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    KEY idx_buddy_intent_school_status (school_id, status, matching_deadline),
    KEY idx_buddy_intent_owner (school_id, owner_id, status)
) ENGINE=InnoDB;

CREATE TABLE buddy_candidate_group (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    activity_category VARCHAR(16) NOT NULL,
    activity_project VARCHAR(40) NOT NULL,
    suggested_start DATETIME NOT NULL,
    suggested_end DATETIME NOT NULL,
    minimum_people INT NOT NULL,
    maximum_people INT NOT NULL,
    score DECIMAL(7,6) NOT NULL,
    time_score DECIMAL(7,6) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'active',
    version INT NOT NULL DEFAULT 1,
    policy_name VARCHAR(64) NOT NULL,
    active_signature CHAR(64) NULL,
    expires_at DATETIME NOT NULL,
    formalized_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    KEY idx_candidate_group_school_status (school_id, status, expires_at),
    KEY idx_candidate_group_school_created (school_id, created_at),
    UNIQUE KEY uk_candidate_group_active_signature (school_id, active_signature)
) ENGINE=InnoDB;

CREATE TABLE buddy_candidate_entity (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    entity_type VARCHAR(16) NOT NULL,
    entity_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_candidate_group_entity (group_id, entity_type, entity_id),
    KEY idx_candidate_entity_owner (school_id, owner_id, group_id),
    KEY idx_candidate_entity_source (school_id, entity_type, entity_id)
) ENGINE=InnoDB;

CREATE TABLE buddy_candidate_choice (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    decision VARCHAR(16) NOT NULL DEFAULT 'shown',
    decided_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_candidate_choice_group_user (group_id, user_id),
    KEY idx_candidate_choice_user (school_id, user_id, decision)
) ENGINE=InnoDB;

CREATE TABLE buddy_match_commitment (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_match_commitment_user (school_id, user_id),
    KEY idx_match_commitment_group (school_id, group_id)
) ENGINE=InnoDB;

CREATE TABLE buddy_policy_audit (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    action VARCHAR(16) NOT NULL,
    group_id BIGINT NULL,
    policy_name VARCHAR(64) NOT NULL,
    payload JSON NULL,
    created_at DATETIME NOT NULL,
    KEY idx_policy_audit_school_created (school_id, created_at)
) ENGINE=InnoDB;
