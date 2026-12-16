-- Creates the tables. Flyway runs this file ONE time per database and remembers that it did.
-- Never edit this file after real users have data. To change the tables, add a new file: V2__....sql
-- The same SQL works in MySQL (production) and H2 (local runs and tests).

CREATE TABLE users (
    id            BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(30) NOT NULL,
    password_hash VARCHAR(60) NOT NULL,               -- BCrypt hash, never the password
    CONSTRAINT uk_users_username UNIQUE (username)
);

CREATE TABLE rooms (
    id   BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(30) NOT NULL,
    CONSTRAINT uk_rooms_name UNIQUE (name)
);

-- One room has many messages. One user has many messages.
CREATE TABLE messages (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    room_id        BIGINT        NOT NULL,
    sender_id      BIGINT        NOT NULL,
    encrypted_text VARCHAR(4100) NOT NULL,            -- AES-GCM + Base64, never the plain text
    sent_at        DATETIME(6)   NOT NULL,            -- always in UTC
    CONSTRAINT fk_messages_room   FOREIGN KEY (room_id)   REFERENCES rooms (id),
    CONSTRAINT fk_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id)
);

-- We always search by room and then by time, so this index makes both queries fast.
CREATE INDEX idx_messages_room_time ON messages (room_id, sent_at);

-- Everyone starts in this room.
INSERT INTO rooms (name) VALUES ('general');
