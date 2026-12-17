--liquibase formatted sql

--changeset relay:106-chat-read-state
CREATE TABLE chat_read_state (
    chat_id UUID NOT NULL,
    user_id UUID NOT NULL,
    last_read_sequence BIGINT NOT NULL,
    PRIMARY KEY (chat_id, user_id)
);
--rollback DROP TABLE chat_read_state;
