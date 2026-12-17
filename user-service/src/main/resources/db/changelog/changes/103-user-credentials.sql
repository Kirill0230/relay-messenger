--liquibase formatted sql
--changeset relay:103-user-credentials
ALTER TABLE users ADD COLUMN display_name VARCHAR(80);
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);
