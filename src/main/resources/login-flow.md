# 登录流程说明

本文档概述 Netty Chat 项目基于 JWT 的认证流程、涉及的接口以及前端在浏览器环境下的最佳实践。

## 1. 角色说明
- **Client**：前端应用或第三方调用方。
- **AuthController** (`/api/auth`): 负责注册、登录、刷新令牌、注销。
- **UserService**：处理用户鉴权、刷新令牌的签发与吊销。
- **JWT**：JSON Web Token，分为访问令牌 (`accessToken`) 与刷新令牌 (`refreshToken`)。
- **Refresh Token Store**：Redis，使用键前缀 `auth:refresh:*` 持久化当前有效的刷新令牌。

## 2. 配置概览
`application.yaml` 中 `jwt` 配置项控制令牌签发行为：

```yaml
jwt:
  secret: "change-me-please-change-me-please-change"
  issuer: "netty-chat"
  access-token-ttl: "PT30M"  # 访问令牌有效期 30 分钟
  refresh-token-ttl: "P7D"   # 刷新令牌有效期 7 天
```

Redis 在 `spring.data.redis` 节点下配置，`RefreshTokenService` 会基于这些属性读写令牌。

## 3. REST 接口清单
| 场景 | 方法 | 路径 | 请求体 | 响应重点 |
| ---- | ---- | ---- | ------ | -------- |
| 注册 | POST | `/api/auth/register` | `{ "username": "...", "password": "...", "nickname": "..." }` | 返回用户基本信息 |
| 登录 | POST | `/api/auth/login` | `{ "username": "...", "password": "..." }` | `accessToken`, `refreshToken`, `username`, `nickname` |

| 刷新 | POST | `/api/auth/refresh` | `{ "refreshToken": "..." }`（或仅依赖刷新令牌 Cookie） | 同登录响应 |
| 查询当前用户 | GET | `/api/auth/me` | Header 或 Cookie 携带访问令牌 | `username`, `nickname` |
| 注销 | POST | `/api/auth/logout` | Header 或 Cookie 携带访问/刷新令牌 | 操作结果 |

聊天消息包含持久化的 `messageId`。客户端处理私聊或群聊 WebSocket 消息后发送
`{"type":"ack","messageType":"chat","messageId":123}` 或将 `messageType` 设为 `group`。
服务端只确认当前登录用户的消息；未确认的消息在下次连接时再次投递。客户端应按 `messageId` 去重。

> 大多数业务接口（好友、聊天等）都会自动从请求头 **或** 浏览器 Cookie 中解析访问令牌，前端无需在刷新页面后手动恢复登录态。

## 4. 登录与令牌签发流程
1. Client 调用 `/api/auth/login`，提交用户名与密码。
2. `UserService#login` 校验凭证，调用 `JwtTokenService#issueTokenPair` 生成访问令牌和刷新令牌。
3. 刷新令牌元数据写入 Redis：
   - `auth:refresh:token:{tokenId}` 保存用户名及 TTL；
   - `auth:refresh:user:{username}` 维护该用户持有的刷新令牌集合。
4. 后端在响应体返回令牌，同时通过 `Set-Cookie` 写入 `accessToken`、`refreshToken` 两个 HttpOnly Cookie，供浏览器自动携带。

## 5. 访问令牌校验
业务接口会调用 `UserService#requireUserByToken`：
- 先通过 `JwtTokenService#parseAccessToken` 验证签名、发行方、过期时间和令牌类型；
- 根据 `subject` 查询数据库用户；
- 失败时抛出 `BusinessException`，由全局异常处理器转换成统一的错误响应。

## 6. 刷新令牌流程
当访问令牌过期时，前端可直接调用 `/api/auth/refresh`：
1. 控制器优先采用请求体中的 refreshToken，若为空则回退读取 `refreshToken` Cookie。
2. `UserService#refreshTokens` 解析刷新令牌、验证 Redis 记录并轮换令牌。
3. 新的访问/刷新令牌写入响应体与 Cookie，前端无需额外处理。

## 7. 注销与 Cookie 清理
调用 `/api/auth/logout` 时，后端会：
1. 从请求头或 Cookie 中读取访问/刷新令牌。
2. 调用 `UserService#logout` 吊销对应的刷新令牌。
3. 通过 `Set-Cookie` 清空浏览器中的 `accessToken` 与 `refreshToken`。

## 8. 浏览器最佳实践
- 登录成功后无需手动存储令牌，浏览器会自动持久化 HttpOnly Cookie；刷新页面仍可访问受保护接口。
- 在请求失败并提示“凭证无效”时，前端应优先调用 `/api/auth/refresh`。若刷新失败，则跳转登录页。
- 若前端需要在内存中缓存令牌（例如 WebSocket 鉴权），仍可以从登录/刷新响应体中读取，但请与 Cookie 内的版本保持一致。

## 9. 错误处理
- 认证失败：`BusinessException("用户名或密码错误")`
- 缺少或无效访问令牌：`BusinessException("缺少身份凭证")` 或 `BusinessException("凭证无效，请重新登录")`
- 刷新失败：`BusinessException("刷新凭证无效，请重新登录")`
- 其它业务错误：保持已有的国际化/中文提示。

## 10. Redis 键说明
- `auth:refresh:token:{tokenId}`：值为用户名，TTL 等于刷新令牌有效期。
- `auth:refresh:user:{username}`：集合中的元素为该用户持有的刷新令牌 `tokenId`，TTL 与最近的刷新令牌保持一致。

