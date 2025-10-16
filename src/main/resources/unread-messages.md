# 未读消息拉取实现说明

## 数据模型调整
- `chat_messages` 表新增 `is_read` 列（默认值 `0`），用于标记私聊消息是否已被接收方读取。
- `ChatMessageEntity` 增加 `readFlag` 属性（通过 `@TableField("is_read")` 映射），`ChatMessageService#recordMessage` 在持久化私聊消息时明确写入 `false`。

## 服务端流程
1. 私聊消息抵达 `UserChatService#sendPrivateMessage` 时即写入数据库，默认标记为未读。
2. 新增的 `UserChatService#fetchUnreadMessages` 会按条件查询 `is_read = 0` 的记录，并在返回前批量标记为已读，避免重复发送。
3. WebSocket 握手成功后，`ChatHandler` 会主动拉取所有未读私聊消息并逐条下发给刚上线的用户，同时把这些消息标记为已读。
4. `UserChatController#loadUnreadPrivateMessages` 对外暴露 REST 接口，支持按好友筛选并设置返回条数上限（默认 50，最大 200）。

## REST 接口
- **Method / Path**：`GET /api/chat/private/unread`
- **查询参数**：
  - `friend`：可选，指定只拉取与该好友的未读私聊。
  - `limit`：可选，默认 50，范围 `[1, 200]`。
- **响应体示例**：

```json
{
  "success": true,
  "data": {
    "messages": [
      {
        "type": "chat",
        "from": "alice",
        "to": "bob",
        "content": "Hi Bob",
        "timestamp": 1734201660000
      }
    ],
    "total": 1
  }
}
```

## 客户端使用建议
- 客户端在用户上线时调用一次未读接口；若需要轮询，可结合 `limit` 做增量。
- 接收成功后可根据返回的消息补齐会话窗口，同时更新本地未读角标。
- 若后续要支持多设备同步，可在消息下行时附带最新时间戳并在客户端缓存最后一次拉取时间。
