--liquibase formatted sql

--changeset relay:105-user-bio
ALTER TABLE users ADD COLUMN bio VARCHAR(300) NOT NULL DEFAULT '';
--rollback ALTER TABLE users DROP COLUMN bio;
