--liquibase formatted sql

--changeset relay:102-group-chats
CREATE TABLE group_chats (
    id         UUID PRIMARY KEY,
    title      VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE group_members (
    chat_id   UUID NOT NULL REFERENCES group_chats (id) ON DELETE CASCADE,
    user_id   UUID NOT NULL,
    role      VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'MEMBER')),
    joined_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (chat_id, user_id)
);
CREATE INDEX group_members_user_id_idx ON group_members (user_id);
--rollback DROP TABLE group_members; DROP TABLE group_chats;

--changeset relay:102-direct-chats
CREATE TABLE direct_chats (
    id         UUID PRIMARY KEY,
    user_a     UUID NOT NULL,
    user_b     UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CHECK (user_a < user_b),
    UNIQUE (user_a, user_b)
);
CREATE INDEX direct_chats_user_b_idx ON direct_chats (user_b);
--rollback DROP TABLE direct_chats;
