-- Apply once to an existing MySQL database; CREATE TABLE IF NOT EXISTS in schema.sql
-- does not add indexes to an already existing chat_messages table.
CREATE INDEX idx_chat_private_history
    ON chat_messages (message_type, sender, receiver, sent_at, id);
CREATE INDEX idx_chat_private_reverse_history
    ON chat_messages (message_type, receiver, sender, sent_at, id);
CREATE INDEX idx_chat_group_history
    ON chat_messages (message_type, group_id, sent_at, id);
