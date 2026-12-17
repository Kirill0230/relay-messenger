--liquibase formatted sql

--changeset relay:108-group-avatar
ALTER TABLE group_chats ADD COLUMN avatar BYTEA;
--rollback ALTER TABLE group_chats DROP COLUMN avatar;
