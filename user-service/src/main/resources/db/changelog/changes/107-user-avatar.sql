--liquibase formatted sql

--changeset relay:107-user-avatar
ALTER TABLE users ADD COLUMN avatar BYTEA;
--rollback ALTER TABLE users DROP COLUMN avatar;
