--liquibase formatted sql

--changeset relay:002-create-group-chats
CREATE TABLE group_chats (
    id         UUID PRIMARY KEY,
    title      VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE group_members (
    chat_id   UUID        NOT NULL REFERENCES group_chats (id) ON DELETE CASCADE,
    user_id   UUID        NOT NULL REFERENCES users (id),
    role      VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'MEMBER')),
    joined_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (chat_id, user_id)
);
CREATE INDEX group_members_user_id_idx ON group_members (user_id);
--rollback DROP TABLE group_members; DROP TABLE group_chats;

--changeset relay:002-create-direct-chats
CREATE TABLE direct_chats (
    id         UUID PRIMARY KEY,
    user_a     UUID        NOT NULL REFERENCES users (id),
    user_b     UUID        NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL,
    CHECK (user_a < user_b),
    UNIQUE (user_a, user_b)
);
CREATE INDEX direct_chats_user_b_idx ON direct_chats (user_b);
--rollback DROP TABLE direct_chats;

--changeset relay:002-migrate-chats
INSERT INTO group_chats (id, title, created_at)
SELECT id, title, created_at FROM chats WHERE type = 'GROUP';

INSERT INTO group_members (chat_id, user_id, role, joined_at)
SELECT m.chat_id, m.user_id, m.role, m.joined_at
FROM chat_members m
JOIN chats c ON c.id = m.chat_id
WHERE c.type = 'GROUP';

INSERT INTO direct_chats (id, user_a, user_b, created_at)
SELECT c.id,
       (array_agg(m.user_id ORDER BY m.user_id))[1],
       (array_agg(m.user_id ORDER BY m.user_id))[2],
       c.created_at
FROM chats c
JOIN chat_members m ON m.chat_id = c.id
WHERE c.type = 'DIRECT'
GROUP BY c.id, c.created_at
ON CONFLICT (user_a, user_b) DO NOTHING;
--rollback DELETE FROM direct_chats; DELETE FROM group_members; DELETE FROM group_chats;

--changeset relay:002-drop-old-chats
DROP TABLE chat_members;
DROP TABLE chats;
