--liquibase formatted sql

--changeset relay:101-users
CREATE TABLE users (
    id         UUID PRIMARY KEY,
    username   VARCHAR(32) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL
);
--rollback DROP TABLE users;
