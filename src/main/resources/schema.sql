-- 初始化聊天消息表结构
CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_type VARCHAR(20) NOT NULL,
    sender VARCHAR(64) NOT NULL,
    receiver VARCHAR(64),
    content TEXT NOT NULL,
    sent_at BIGINT NOT NULL,
    is_read TINYINT(1) DEFAULT 0
);

CREATE TABLE IF NOT EXISTS chat_users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL UNIQUE,
    password VARCHAR(128) NOT NULL,
    nickname VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS chat_friendships (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_username VARCHAR(64) NOT NULL,
    friend_username VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_friend UNIQUE (user_username, friend_username),
    CONSTRAINT fk_chat_friend_user FOREIGN KEY (user_username) REFERENCES chat_users(username),
    CONSTRAINT fk_chat_friend_friend FOREIGN KEY (friend_username) REFERENCES chat_users(username)
);

-- 初始化好友申请表结构
CREATE TABLE IF NOT EXISTS chat_friend_requests (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    from_username VARCHAR(64) NOT NULL,
    to_username VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_friend_request UNIQUE (from_username, to_username),
    CONSTRAINT fk_chat_friend_request_from FOREIGN KEY (from_username) REFERENCES chat_users(username),
    CONSTRAINT fk_chat_friend_request_to FOREIGN KEY (to_username) REFERENCES chat_users(username)
);

-- 新增字段用来处理未读信息
ALTER TABLE chat_messages
    ADD COLUMN is_read TINYINT(1) DEFAULT 0;