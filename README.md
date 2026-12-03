# 轻聊聊天室系统（ChatRoom）

课程：非关系型数据库技术　项目：轻聊聊天室系统　开发形式：两人小组
技术方案：Spring Boot + MongoDB + Redis + Thymeleaf + WebSocket（与《轻聊聊天室系统数据库设计文档》一致）

> **v2 更新（公共聊天室改造初版）**：登录后默认进入**全员共享的公共大厅**，右侧实时显示在线成员；保留「按唯一 ID 加好友 → 私聊」，并支持**同一账号多窗口同时在线**。技术栈与原有私聊 / 好友 / 管理后台均未改动。
> 详见 **`LOBBY_REFACTOR_REPORT.md`**（改造报告：改动清单、协议、实测结果、已知限制）。

---

## 一、快速开始

```bash
# 1. 初始化 MongoDB（创建 chat_system 库、6 个集合、索引与示例数据，见设计文档附录 A）
mongosh "mongodb://localhost:27017" --file db/init-chat-system.js

# 2. 启动 Redis（可用 redis-cli ping 验证返回 PONG）
redis-cli ping

# 3. 编译并启动应用
mvn spring-boot:run
# 或：mvn clean package && java -jar target/chat-room-1.0.0.jar

# 4. 浏览器访问
http://localhost:8080
```

示例账号（由初始化脚本插入，密码均为 `123456`）：

| 用户名 | 密码 | 说明 |
|---|---|---|
| `zhangsan` | `123456` | 示例用户（与 `lisi` 已是好友，含一条示例消息） |
| `lisi` | `123456` | 示例用户 |
| `admin` | `123456` | 系统管理员（可访问 `/admin`） |

> **没装 mongosh 也能拿到这三个账号**：启动时加参数
> `--chat.bootstrap.demo-data=true`（`config/DemoDataBootstrap.java`，默认关闭、幂等，
> 已存在 `admin` 时自动跳过），效果与执行 `db/init-chat-system.js` 相同。
> 也可以直接通过 `/register` 注册新账号联调；注册后如需管理员权限，执行：
> ```javascript
> db.users.updateOne({username: "你的用户名"}, {$set: {role: "ADMIN"}})
> ```

---

## 二、工程结构总览

```
ChatRoom/
├── pom.xml                         依赖与构建（附录 B.1）
├── db/init-chat-system.js          MongoDB 初始化脚本（附录 A.1）
├── src/main/resources/
│   ├── application.yml             数据源与业务参数（附录 B.2）
│   ├── templates/                  Thymeleaf 页面（表示层）
│   └── static/                     CSS / JavaScript
└── src/main/java/com/example/chat/
    ├── ChatRoomApplication.java    启动类
    ├── common/                     统一响应、异常、游标分页、编号生成
    ├── config/                     索引初始化、密码编码器、MVC 拦截器、WebSocket
    ├── security/                   会话校验、管理员校验、登录频率限制
    ├── entity/                     6 个集合对应的文档实体 + 枚举（v2 新增 lobby_messages）
    ├── repository/                 Spring Data MongoDB 数据访问
    ├── service/                    业务模块 Service + Redis 状态服务 + 公共大厅 Service
    ├── websocket/                  WebSocket 处理器、会话注册表（多连接）、空闲清理
    ├── dto/                        表单与视图对象
    └── controller/                 页面控制器与 REST 接口
```

---

## 三、文件作用与设计文档对应关系

### 3.1 构建与配置

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `pom.xml` | Maven 构建：`spring-boot-starter-web / thymeleaf / data-mongodb / data-redis / websocket / validation` + `spring-security-crypto`（BCrypt），JDK 17 | 1.4 开发环境、附录 B.1 Maven 依赖 |
| `src/main/resources/application.yml` | MongoDB URI `mongodb://localhost:27017/chat_system`、Redis `localhost:6379/db0/3s`、端口 8080、消息长度与分页大小、心跳与登录限流参数 | 附录 B.2 application.yml 配置、2.3 非功能需求 |
| `db/init-chat-system.js` | 创建 `chat_system` 与 users/friendships/friend_requests/messages/conversations/**lobby_messages** 六个集合、9 个索引、示例用户/好友/会话/私聊消息/大厅欢迎消息，全部使用 `upsert + $setOnInsert` 可重复执行 | 附录 A.1 初始化脚本（v2 增第 6 集合） |
| `src/main/java/.../ChatRoomApplication.java` | 启动类，开启定时任务（在线状态超时清理） | 3.1 系统架构 |

### 3.2 数据访问层（MongoDB）

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `entity/User.java` | `users` 文档：`_id/username/passwordHash/nickname/avatar/signature/status/createTime/updateTime`，另加 `role` | 4.1.1 users 用户集合 |
| `entity/Friendship.java` | `friendships` 文档：`_id/userId/friendId/createTime`，双向关系 | 4.1.2 friendships 好友关系集合 |
| `entity/FriendRequest.java` | `friend_requests` 文档：`_id/fromUserId/toUserId/status/createTime/updateTime` | 4.1.3 friend_requests 好友申请集合 |
| `entity/Message.java` | `messages` 文档：`_id/conversationId/senderId/receiverId/content/messageType/sendTime/readStatus` | 4.1.4 messages 聊天消息集合 |
| `entity/Conversation.java` | `conversations` 文档：`_id/userIds/lastMessageId/lastMessageContent/lastMessageTime/createTime` | 4.1.5 conversations 会话集合 |
| `entity/LobbyMessage.java` **（v2 新增）** | `lobby_messages` 文档：`_id/senderId/senderNickname/senderUsername/content/sendTime`，全员共享，不写 conversations、不产生未读 | 4.1 集合设计（第 6 个集合） |
| `entity/UserStatus.java` `UserRole.java` `RequestStatus.java` `MessageType.java` | `NORMAL/BANNED`、`USER/ADMIN`、`PENDING/ACCEPTED/REJECTED`、`TEXT` | 4.1.1、4.1.3、2.1、2.3 |
| `repository/UserRepository.java` | 用户名查询/唯一性判断、用户名或昵称模糊搜索、分页、按状态统计 | 4.1.1、2.2 用户管理模块 |
| `repository/FriendshipRepository.java` | 好友列表查询、好友关系判断、双向删除 | 4.1.2 |
| `repository/FriendRequestRepository.java` | 待处理申请查询、重复申请判断、申请数量统计 | 4.1.3 |
| `repository/ConversationRepository.java` | `$all` 查询两人会话、按最近消息时间排序的会话列表 | 4.1.5 |
| `repository/MessageRepository.java` | messages 集合基础 CRUD | 4.1.4 |
| `repository/MessageQueryRepository.java` | **游标分页**（`sendTime < cursor` 或 `sendTime = cursor 且 _id < cursor`，排序 `sendTime desc, _id desc`）、关键词检索（正则转义）、未读统计、批量标记已读 | 4.1.4 复合索引、5.2 分页、7.2 索引验证 |
| `repository/LobbyMessageRepository.java` `LobbyMessageQueryRepository.java` **（v2 新增）** | 大厅消息基础 CRUD + 同构的游标分页与 `countAll()` | 5.2 分页、7.2 索引验证 |
| `config/MongoIndexInitializer.java` | 启动时按附录 A 的索引名与字段顺序创建 9 个索引（原 8 个 + v2 的 `idx_lobby_messages_time_id`），与脚本保持一致 | 附录 A、7.2 索引验证 |
| `config/DemoDataBootstrap.java` | 无 mongosh 时用 `--chat.bootstrap.demo-data=true` 写入等价演示数据：3 个账号 + 双向好友 + 1 条私聊 + 1 条大厅欢迎消息（默认关闭、幂等） | 附录 A 等价实现 |

### 3.3 Redis 部分

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `service/RedisChatStateService.java` | 附录 B.3 的**原样实现**：`markOnline/markOffline/isOnline/saveConnectionId/getConnectionId/increaseUnread/clearUnread/getUnread/cacheUserProfile/getCachedUserProfile/evictUserProfile`，Key 为 `online:user:{userId}`、`ws:user:{userId}`、`unread:{userId}:{conversationId}`、`cache:user:{userId}` | 4.2 Redis 数据结构设计、附录 B.3 |
| `service/ChatStateFacade.java` | Redis 故障隔离/降级：Redis 不可用时在线状态按离线、未读按 0、资料缓存穿透回源 MongoDB；另提供 `resetUnread` 支持未读重建 | 5.1 高可用（Redis 故障可回源）、4.2 未读可从 MongoDB 重算 |
| `service/OnlineStatusService.java` | 上线/心跳续期/下线/在线查询 + 向好友广播在线状态 | 2.2 在线状态管理模块、4.2 TTL 续期 |

### 3.4 业务模块（Service）

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `service/UserService.java` | 注册（用户名唯一、BCrypt 哈希、唯一索引兜底）、登录校验（存在/未封禁/密码匹配）、资料修改（清缓存）、用户搜索、公开资料视图 | 2.2 用户管理模块、2.4 用户注册登录、6 密码哈希 |
| `service/FriendService.java` | 发送/接受/拒绝好友申请、好友列表（含在线状态与会话摘要）、删除好友（双向）、好友关系校验 | 2.2 好友管理模块、2.4 主要业务流程 |
| `service/ConversationService.java` | 按固定顺序存储双方编号、查询后创建避免重复、会话摘要更新、**会话成员越权校验** | 4.1.5、2.4 历史消息查询、6 权限校验 |
| `service/MessageService.java` | 历史消息游标分页（默认 20 条/页）、关键词检索、标记已读、未读统计与重建 | 2.2 历史消息管理模块、5.2 分页 |
| `service/ChatService.java` | 实时发送：校验身份与好友关系 → 服务端生成编号与时间 → **写 MongoDB** → 更新会话摘要 → 未读 +1 → WebSocket 推送；持久化失败直接失败不推送 | 2.4 实时聊天、附录 B.4/B.5 消息处理顺序、2.3 可靠性要求 |
| `service/AdminService.java` | 用户分页查询、封禁/解封（不能封自己）、基础统计与 MongoDB/Redis 运行状态（`ping`） | 2.2 系统管理模块、7.4 异常验证 |
| `service/LobbyService.java` **（v2 新增）** | 公共大厅核心：校验 → 落库 → 全员广播；历史游标分页；在线成员（按用户去重）与名单广播；消息计数预留 | 2.2 实时聊天 / 在线状态、附录 B.4 消息顺序 |

### 3.5 安全与权限

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `security/AuthInterceptor.java` | HTTP 会话校验：页面未登录跳转 `/login`，接口未登录返回 401 JSON | 6 HTTP 与 WebSocket 均需验证身份 |
| `security/AdminInterceptor.java` | `/admin/**`、`/api/admin/**` 管理员权限校验，非管理员返回 403 | 2.1 系统角色、6 管理员权限验证 |
| `security/LoginRateLimiter.java` | 登录频率限制：按「用户名 + IP」滑动窗口，默认 60 秒内最多 5 次失败 | 6 登录频率限制 |
| `security/CurrentUser.java` | 从 HttpSession 取当前用户编号/角色，禁止客户端传入身份 | 6 会话权限校验、伪造发送身份防护 |
| `config/PasswordConfig.java` | BCryptPasswordEncoder Bean | 6 密码哈希存储 |

### 3.6 WebSocket 实时通信

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `config/WebSocketConfig.java` | 注册 `/ws/chat` 端点并挂载握手拦截器 | 2.2 实时聊天模块 |
| `websocket/WebSocketHandshakeInterceptor.java` | 握手阶段从 HttpSession 取用户编号，未登录拒绝握手 | 6 WebSocket 身份验证 |
| `websocket/ChatWebSocketHandler.java` | 连接建立注册会话并上线、广播大厅成员名单；处理 `PING/TEXT/LOBBY_TEXT/READ`；**仅最后一个窗口关闭**才下线并刷新名单；错误统一回包 | 2.2、4.2、附录 B.4 调用示例 |
| `websocket/WebSocketSessionRegistry.java` | 应用内存中的 Session 注册表（`ConcurrentWebSocketSessionDecorator` 并发发送、活跃时间记录）；**v2 改为同一用户多连接**，新增 `onlineUserIds()` 按用户去重与 `broadcast()` 全员广播 | 4.2「ws:user:{userId} 保存连接标识，Session 仍由应用内存管理」 |
| `websocket/IdleSessionReaper.java` | 每 30 秒清理超过 90 秒无心跳的连接并置为离线（按连接粒度，不影响同账号其他窗口） | 2.2 异常断线超时清理、7.4 异常验证 |
| `websocket/WsInboundMessage.java` `WsOutboundMessage.java` | 上行/下行 JSON 协议：原有 `MESSAGE/SENT/ERROR/PRESENCE/PONG/READ`，v2 增加 `LOBBY_TEXT`（上行）、`LOBBY_MESSAGE`、`LOBBY_MEMBERS`（下行） | 2.2 实时聊天模块 |

### 3.7 表示层与接口

| 文件 | 作用 | 设计文档对应 |
|---|---|---|
| `controller/AuthController.java` | 注册、登录（含限流与会话固定防护）、退出 | 2.2、2.4 |
| `controller/PageController.java` | 聊天主页面、个人资料页（GET/POST）、管理后台页 | 3.1 Thymeleaf 服务端渲染 |
| `controller/UserApiController.java` | `GET /api/users/search`、`GET /api/users/me`、`GET /api/users/{id}`、v2 新增 `GET /api/users/by-id/{userId}`（按唯一 ID 精确查找）、`POST /api/users/heartbeat` | 2.2 用户管理 |
| `controller/FriendApiController.java` | 好友列表、申请列表、发送/接受/拒绝申请、删除好友 | 2.2 好友管理 |
| `controller/MessageApiController.java` | 会话列表、按好友取会话、历史消息分页、关键词检索、已读标记、未读数、HTTP 发送兜底 | 2.2 实时聊天 + 历史消息 |
| `controller/AdminApiController.java` | 用户分页、封禁/解封、统计接口 | 2.2 系统管理 |
| `controller/LobbyApiController.java` **（v2 新增）** | `GET/POST /api/lobby/messages`（大厅历史 / HTTP 兜底发言）、`GET /api/lobby/members`（在线成员，按用户去重） | 2.2 实时聊天 / 在线状态 |
| `common/ApiResponse.java` | 统一响应 `{code, message, data}` | 3.1 表示层契约 |
| `common/GlobalExceptionHandler.java` | 业务异常/参数校验/唯一索引冲突/数据库不可用（503，不返回发送成功）统一处理 | 2.3 可靠性、7.4 异常验证 |
| `common/CursorPage.java` | 游标分页结果 `{items, nextCursor, hasMore}` | 2.4、4.1.4 |
| `common/IdGenerator.java` | 服务端生成 `U/F/R/M/C` 前缀业务编号（前缀 + 毫秒时间戳 + 序列） | 4.1 文档 _id、5.2 消息编号由服务端生成 |
| `common/TimeText.java` | 时间展示格式化 | 4.1 时间字段 |
| `templates/login.html` `register.html` | 登录、注册页 | 2.2 用户管理 |
| `templates/chat.html` | **v2 三栏主界面**：左侧「我的 ID + 复制 / 按 ID 加好友 / 用户搜索 / 申请 / 好友私聊列表」，中间**默认公共大厅**（可切私聊），右侧**在线成员面板**；含未读徽标与消息搜索 | 2.2 实时聊天与好友管理 |
| `templates/profile.html` | 个人资料查看与修改 | 1.3 个人资料管理 |
| `templates/admin.html` | 管理后台：统计卡片 + 用户表格 + 封禁操作 | 2.2 系统管理 |
| `templates/error.html` | 统一错误页 | — |
| `static/css/app.css` | 全局样式（浅色主题、响应式） | 3.1 表示层 |
| `static/js/chat.js` | WebSocket 连接与重连、心跳、大厅历史游标加载、`LOBBY_MESSAGE` / `LOBBY_MEMBERS` 处理、大厅↔私聊切换与大厅未读、点击成员填入 ID、按 ID 查找与发起申请、消息搜索 | 2.2、4.2、5.2 |
| `static/js/admin.js` | 管理后台分页查询、封禁/解封、统计轮询 | 2.2 系统管理 |

---

## 四、Redis Key 与设计文档 4.2 对照

| 用途 | Key 格式 | 本实现位置 |
|---|---|---|
| 在线状态 | `online:user:{userId}` | `RedisChatStateService.markOnline / isOnline` |
| 连接辅助标识 | `ws:user:{userId}` | `RedisChatStateService.saveConnectionId / getConnectionId`，由 `ChatWebSocketHandler` 在连接建立时写入 |
| 未读消息数 | `unread:{userId}:{conversationId}` | `increaseUnread`（新消息 +1）、`clearUnread`（打开会话清零）、`countUnread` 为 0 时按 MongoDB 重算回填 |
| 用户资料缓存 | `cache:user:{userId}` | `cacheUserProfile / getCachedUserProfile / evictUserProfile`（TTL 30 分钟，资料修改后清除） |

---

## 五、主要接口一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/` | 聊天主页面（登录后） |
| GET/POST | `/login`、`/register` | 登录、注册 |
| GET | `/logout` | 退出并清除在线状态 |
| GET/POST | `/profile` | 个人资料 |
| GET | `/admin` | 管理后台 |
| GET | `/api/users/search?keyword=` | 搜索用户（附带好友/申请状态） |
| GET | `/api/users/by-id/{userId}` **（v2）** | 按唯一 ID 精确查找用户（附带好友/申请状态），用于大厅加好友 |
| POST | `/api/users/heartbeat` | HTTP 心跳续期 |
| GET | `/api/friends` | 好友列表（在线状态 + 未读数） |
| POST | `/api/friends/requests` | 发送好友申请 |
| POST | `/api/friends/requests/{id}/accept`、`/reject` | 处理好友申请 |
| DELETE | `/api/friends/{friendId}` | 删除好友 |
| GET | `/api/conversations/with/{friendId}` | 取（或创建）与好友的会话 |
| GET | `/api/conversations/{id}/messages?cursor=&size=` | 历史消息游标分页（默认 20 条） |
| GET | `/api/conversations/{id}/messages/search?keyword=` | 会话内关键词检索 |
| POST | `/api/conversations/{id}/read` | 标记已读并清零未读 |
| POST | `/api/messages` | HTTP 兜底发送私聊消息 |
| GET | `/api/lobby/messages?cursor=&size=` **（v2）** | 公共大厅历史（游标分页，默认 20 条、上限 50） |
| POST | `/api/lobby/messages` **（v2）** | 公共大厅 HTTP 兜底发言（先落库后全员广播） |
| GET | `/api/lobby/members` **（v2）** | 公共大厅在线成员（按用户去重，多窗口只算一人） |
| GET | `/api/admin/users?keyword=&page=&size=` | 用户分页（管理员） |
| POST | `/api/admin/users/{id}/ban`、`/unban` | 封禁/解封（管理员） |
| GET | `/api/admin/stats` | 统计与运行状态（管理员） |

WebSocket 端点：`ws://localhost:8080/ws/chat`（握手校验登录会话）

上行：`{"type":"PING"}`、`{"type":"TEXT","receiverId":"U10002","content":"你好"}`、`{"type":"LOBBY_TEXT","content":"大家好"}`，`{"type":"READ","conversationId":"C10001"}`
下行：`MESSAGE`（私聊新消息）、`SENT`（发送回执）、`ERROR`、`PRESENCE`（好友上下线）、`PONG`、`READ`、**`LOBBY_MESSAGE`（大厅新消息，广播给所有在线用户的所有窗口）**、**`LOBBY_MEMBERS`（大厅在线成员名单，按用户去重）**

---

## 六、与设计文档的对应说明（含少量必要补充）

1. **完全一致的部分**：原有五个集合的字段与类型、原索引名称与字段顺序、Redis 四个 Key 的语义、`RedisChatStateService` 的代码、`application.yml` 的 MongoDB/Redis 配置、消息处理顺序（校验 → 落库 → 摘要 → 未读 → 推送）、游标分页与 20 条/页、BCrypt 哈希、六模块划分。v2 新增的第 6 个集合沿用同一套设计约定。
2. **`users.role` 字段**：设计文档 2.1 定义了“系统管理员”角色、6 要求“管理员操作必须进行权限验证”，但 4.1.1 字段表未列出角色字段，故补充 `role: USER | ADMIN`（默认 `USER`），不改变其余字段。
3. **`admin` 示例账号**：附录 A 只插入两个普通用户，为了让“系统管理模块”可演示，初始化脚本额外插入一个 `role=ADMIN` 的 `admin` 账号（密码 `123456`）。
   初始化脚本中的 `passwordHash` 已替换为真实的 BCrypt 哈希（`123456`），三个账号可直接登录；
   若本机没有 mongosh，用 `--chat.bootstrap.demo-data=true` 启动即可得到同样的数据（`config/DemoDataBootstrap.java`，默认关闭）。
4. **会话创建时机**：设计文档要求“查询前先检查会话是否存在，避免重复创建”。本实现对“点击好友 / 首次发消息”两条路径都先查后建，并用按用户对的本地锁防止并发重复创建。
5. **编号生成**：设计文档只要求“服务端生成唯一编号”，本实现采用 `前缀 + 毫秒时间戳 + 三位序列`，保证唯一且大致递增，同时兼容脚本中的 `U10001`、`M10001` 等示例编号。
6. **Redis 降级**：为满足 5.1「Redis 故障时可回源 MongoDB」，所有 Redis 调用都经过 `ChatStateFacade` 做异常隔离；Redis 停止时聊天主流程仍可用（在线状态显示离线、未读按 MongoDB 重算）。
7. **未实现内容**：群聊、图片/文件消息、修改密码、好友申请历史列表、MongoDB 副本集与分片——与设计文档 2.3「预留但不实现」、5.3「本期不实施集群和分片」一致。
8. **v2 公共大厅改造（本次）**：新增 `lobby_messages` 集合与 `idx_lobby_messages_time_id` 索引、`LOBBY_TEXT / LOBBY_MESSAGE / LOBBY_MEMBERS` 三种 WebSocket 消息、3 个大厅 REST 接口、`/api/users/by-id/{id}` 精确查找接口；在线成员以应用内存会话注册表为准（文档 4.2「Session 仍由应用内存管理」），Redis Key 不变；**单端在线改为同一账号多连接并存**（多窗口需求），最后一个窗口关闭才判定离线。完整改动清单、协议与实测结果见 `LOBBY_REFACTOR_REPORT.md`。

---

## 七、方案验证（设计文档第七章）操作提示

```bash
# 索引验证：确认使用 idx_messages_conversation_time_id
mongosh
use chat_system
db.messages.find({conversationId: "C10001"}).sort({sendTime: -1, _id: -1}).limit(20).explain("executionStats")

# Redis 状态验证
redis-cli keys "online:user:*"
redis-cli ttl "online:user:U10001"     # 心跳期间应持续刷新为 60 秒以内
redis-cli keys "unread:*"
redis-cli keys "cache:user:*"

# 异常验证：停止 Redis 后仍可收发消息；停止 MongoDB 后发送接口返回 503，不会返回“发送成功”
```
