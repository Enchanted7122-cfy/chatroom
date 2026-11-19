-- 初始化聊天消息表结构
CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_type VARCHAR(20) NOT NULL,
    sender VARCHAR(64) NOT NULL,
    receiver VARCHAR(64),
    content TEXT NOT NULL,
    sent_at BIGINT NOT NULL,
    is_read TINYINT(1) DEFAULT 0,
    group_id BIGINT DEFAULT NULL,
    INDEX idx_chat_private_history (message_type, sender, receiver, sent_at, id),
    INDEX idx_chat_private_reverse_history (message_type, receiver, sender, sent_at, id),
    INDEX idx_chat_group_history (message_type, group_id, sent_at, id)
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

-- 群聊表
CREATE TABLE IF NOT EXISTS chat_groups (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_name VARCHAR(128) NOT NULL,
    owner_username VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_group_name UNIQUE (group_name),
    CONSTRAINT fk_chat_group_owner FOREIGN KEY (owner_username) REFERENCES chat_users(username)
);

-- 群成员表
CREATE TABLE IF NOT EXISTS chat_group_members (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    member_username VARCHAR(64) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'member',
    joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_group_member UNIQUE (group_id, member_username),
    CONSTRAINT fk_chat_group_member_group FOREIGN KEY (group_id) REFERENCES chat_groups(id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_group_member_user FOREIGN KEY (member_username) REFERENCES chat_users(username)
);

-- 群聊创建邀请表
CREATE TABLE IF NOT EXISTS chat_group_invitations (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    inviter_username VARCHAR(64) NOT NULL,
    invitee_username VARCHAR(64) NOT NULL,
    group_name VARCHAR(128) NOT NULL,
    invitation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    responded_at TIMESTAMP NULL DEFAULT NULL,
    result_group_id BIGINT DEFAULT NULL,
    CONSTRAINT fk_chat_group_invite_inviter FOREIGN KEY (inviter_username) REFERENCES chat_users(username),
    CONSTRAINT fk_chat_group_invite_invitee FOREIGN KEY (invitee_username) REFERENCES chat_users(username),
    CONSTRAINT fk_chat_group_invite_group FOREIGN KEY (result_group_id) REFERENCES chat_groups(id)
);

-- 群消息已读回执表
CREATE TABLE IF NOT EXISTS chat_group_message_receipts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_id BIGINT NOT NULL,
    member_username VARCHAR(64) NOT NULL,
    read_flag TINYINT(1) DEFAULT 0,
    read_at TIMESTAMP NULL DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_group_message_receipt UNIQUE (message_id, member_username),
    CONSTRAINT fk_group_message_receipt_message FOREIGN KEY (message_id) REFERENCES chat_messages(id) ON DELETE CASCADE,
    CONSTRAINT fk_group_message_receipt_user FOREIGN KEY (member_username) REFERENCES chat_users(username)
);

CREATE TABLE IF NOT EXISTS chat_group_join_requests (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    requester_username VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    responded_at TIMESTAMP NULL DEFAULT NULL,
    responded_by VARCHAR(64) DEFAULT NULL,
    CONSTRAINT fk_chat_join_group FOREIGN KEY (group_id) REFERENCES chat_groups(id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_join_requester FOREIGN KEY (requester_username) REFERENCES chat_users(username)
);
