-- 初始化聊天消息数据
INSERT INTO chat_messages (message_type, sender, receiver, content, sent_at) VALUES
    ('group', 'alice', NULL, '大家好，欢迎来到聊天室！', 1734201600000),
    ('private', 'alice', 'bob', 'Hi Bob，晚上一起练习编程吗？', 1734201660000),
    ('private', 'bob', 'alice', '好啊，晚上 8 点老时间见。', 1734201720000);

-- 初始化用户数据
INSERT INTO chat_users (username, password, nickname) VALUES
    ('alice', '$2y$12$4PNkRjQnCCoeC3WZu1bFM.RD0rq8z9QyzLPnpqU/LcBzzQ/Mk4E/e', 'Alice'),
    ('bob', '$2y$12$4PNkRjQnCCoeC3WZu1bFM.RD0rq8z9QyzLPnpqU/LcBzzQ/Mk4E/e', 'Bob'),
    ('carol', '$2y$12$4PNkRjQnCCoeC3WZu1bFM.RD0rq8z9QyzLPnpqU/LcBzzQ/Mk4E/e', 'Carol');

-- 初始化好友关系数据（单向记录）
INSERT INTO chat_friendships (user_username, friend_username) VALUES
    ('alice', 'bob'),
    ('bob', 'alice'),
    ('alice', 'carol');

-- 初始化好友申请数据
INSERT INTO chat_friend_requests (from_username, to_username) VALUES
    ('carol', 'alice'),
    ('bob', 'carol');
