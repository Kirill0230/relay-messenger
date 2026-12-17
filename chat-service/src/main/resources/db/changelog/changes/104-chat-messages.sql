--liquibase formatted sql

--changeset relay:104-chat-messages
CREATE TABLE chat_messages (
    sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    chat_id UUID NOT NULL,
    sender_id UUID NOT NULL,
    client_id UUID NOT NULL,
    body VARCHAR(4000) NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (chat_id, sender_id, client_id)
);
CREATE INDEX chat_messages_history_idx ON chat_messages (chat_id, sequence DESC);
--rollback DROP TABLE chat_messages;
