# 轻聊聊天室系统 · 公共大厅改造报告（初版 v2）

> 报告日期：2026-12-03　｜　代码位置：`D:\springboot\ChatRoom`　｜　状态：**初版已完成，并已在本机真实环境联调通过**
>
> 需求来源（用户口述）：每个人登录都进入一个大聊天室，里面是所有使用这个网页的人；也可以根据唯一 ID 添加好友进行私聊；整体类似早期互联网聊天室；技术栈按 `设计文档.docx`；补充要求「最好可以多窗口打开」。

---

## 一、结论摘要

在**不更换任何技术组件、不破坏原有私聊 / 好友 / 会话 / 管理后台**的前提下，新增了一条完全独立的「公共大厅」消息链路：

- 登录后**默认进入全员共享的公共大厅**，所有人看到同一份消息流；
- 右侧**实时在线成员列表**，点击成员即可把对方 ID 填入加好友框；
- 左侧保留好友与私聊，并新增**按唯一 ID 精确查找 → 发起好友申请**的入口，顶部展示并支持复制「我的 ID」；
- **同一账号可同时打开多个窗口**，每个窗口独立 WebSocket 连接，都能收发大厅消息；在线成员按用户去重；**只有最后一个窗口关闭**才判定离线。

技术栈与《轻聊聊天室系统数据库设计文档》保持一致，未引入任何新的第三方依赖。

---

## 二、技术栈核对（严格遵循设计文档）

| 层次 | 设计文档要求 | 本次改造后 | 是否变更 |
|---|---|---|---|
| 后端框架 | Spring Boot（Web / Validation） | Spring Boot 3.x | 否 |
| 数据库 | MongoDB（`chat_system`） | MongoDB，新增第 6 个集合 `lobby_messages` | 仅增集合 |
| 缓存 / 状态 | Redis（`online:user` / `ws:user` / `unread` / `cache:user`） | 四类 Key 语义与 `RedisChatStateService` 原样保留 | 否 |
| 模板 | Thymeleaf 服务端渲染 | 仍是 `templates/*.html` + 原生 JS | 否 |
| 实时通信 | 原生 WebSocket（`/ws/chat`），握手校验 HttpSession | 同一端点，新增 3 种消息类型 | 否（扩展协议） |
| 安全 | BCrypt、会话校验、管理员校验、登录限流 | 全部保留，大厅接口同样受 `AuthInterceptor` 保护 | 否 |
| 构建 | Maven、JDK 17 | Maven，无新增依赖 | 否 |
| 分页 | 游标分页（`sendTime desc, _id desc`）、20 条/页 | 大厅复用同一套游标分页实现 | 否 |

---

## 三、改造前 vs 改造后

| 维度 | 改造前 | 改造后（初版） |
|---|---|---|
| 登录后首屏 | 空白会话区，必须点好友才能聊天 | **直接是公共大厅**，加载最近 20 条大厅历史 |
| 消息流 | 仅两人私聊（`messages` 集合，按 `conversationId` 隔离） | 大厅（`lobby_messages`，全员共享）+ 私聊（`messages`，两人隔离），两套数据互不干扰 |
| 推送方式 | 定向推送给收发双方 | 大厅走 `broadcast()` 全员推送；私聊仍走定向推送 |
| 在线感知 | 只向好友广播 `PRESENCE` | 额外向全员广播 `LOBBY_MEMBERS` 完整名单 |
| 用户身份 | 用户名 / 昵称搜索加好友 | 增加**唯一 ID 展示、复制、精确查找、按 ID 加好友** |
| 多窗口 | 新连接会踢掉旧连接（单端在线） | 允许多连接并存，最后窗口关闭才离线 |
| 界面 | 两栏（侧栏 + 会话区） | 三栏（侧栏 + 会话区 + **在线成员面板**） |

**大厅消息顺序（与文档附录 B.4/B.5「先落库后推送」一致）**：
校验内容长度与封禁状态 → 服务端生成 `L` 前缀编号与 `Instant` 时间 → 写入 `lobby_messages` → **持久化成功后**才 `broadcast(LOBBY_MESSAGE)`。落库失败直接抛 503，不广播，避免出现「别人看到了但库里没有」的幽灵消息。

---

## 四、改动清单

### 4.1 新增文件（8 个）

| 文件 | 作用 | 对应设计文档 |
|---|---|---|
| `entity/LobbyMessage.java` | `@Document("lobby_messages")`，字段：`_id / senderId / senderNickname / senderUsername / content / sendTime` | 4.1 文档型集合设计（第 6 个集合） |
| `dto/LobbyMessageView.java` | 大厅消息视图（含 `sendTimeMillis` 与 `sendTimeText`） | 3.1 表示层契约 |
| `dto/LobbyMessageSendRequest.java` | HTTP 兜底发言请求体，`@NotBlank` + 长度校验 | 2.2 实时聊天模块 |
| `repository/LobbyMessageRepository.java` | Spring Data MongoDB 基础 CRUD | 4.1 |
| `repository/LobbyMessageQueryRepository.java` | 大厅游标分页（`sendTime < cursor` 或 `sendTime = cursor 且 _id < cursorId`）、`countAll()` | 5.2 游标分页、7.2 索引验证 |
| `service/LobbyService.java` | 大厅核心：发送 / 历史 / 在线成员 / 成员名单广播 / 消息计数，按用户去重 | 2.2 实时聊天与在线状态模块 |
| `controller/LobbyApiController.java` | `GET|POST /api/lobby/messages`、`GET /api/lobby/members`，均需登录 | 2.2、6 会话权限校验 |
| `test/.../LobbyServiceTest.java` | 4 个单元测试（空内容、超长、封禁禁言、正常发送且落库失败不广播） | 2.3 可靠性、7.4 异常验证 |

### 4.2 修改文件（10 个）

| 文件 | 改动 |
|---|---|
| `websocket/WebSocketSessionRegistry.java` | `register()` 不再关闭旧连接；新增 `onlineUserIds()`、`broadcast()` 遍历**所有用户的所有连接**；`isConnected()` 改为「该用户是否还有任意连接」 |
| `websocket/ChatWebSocketHandler.java` | 连接建立 / 最后窗口关闭时广播成员名单；新增 `LOBBY_TEXT` 分支；注入 `LobbyService` |
| `service/UserService.java` | 新增 `findByExactId()`，按 `_id` 精确查找并返回带好友/申请状态的 `UserView` |
| `controller/UserApiController.java` | 新增 `GET /api/users/by-id/{userId}` |
| `config/MongoIndexInitializer.java` | 新增 `idx_lobby_messages_time_id (sendTime:-1, _id:-1)` 索引，启动日志同步列出 `lobby_messages` |
| `templates/chat.html` | 重写为三栏：顶部「我的 ID + 复制」、按 ID 加好友表单、好友/申请/私聊列表；中间默认公共大厅；右侧在线成员面板；多窗口提示 |
| `static/js/chat.js` | 重写：初始化即加载大厅历史、`LOBBY_MESSAGE` / `LOBBY_MEMBERS` 处理、大厅↔私聊切换与大厅未读徽标、点击成员填入 ID、按 ID 查找与发起申请 |
| `static/css/app.css` | 新增三栏布局、成员面板、ID 卡片、大厅消息气泡与响应式样式 |
| `config/DemoDataBootstrap.java` | 演示数据开关额外写入一条大厅欢迎消息（与脚本等价） |
| `db/init-chat-system.js` | 集合列表与索引新增 `lobby_messages`，并插入一条示例欢迎消息 |

### 4.3 明确未改动（保证原功能不回退）

私聊实体与查询、好友关系与申请、会话摘要与越权校验、消息检索与已读/未读、管理后台与封禁、Redis 状态服务与降级门面、登录限流与会话固定防护、WebSocket 握手鉴权、空闲连接清理、Thymeleaf 其余页面。

---

## 五、数据模型与协议

### 5.1 新增集合 `lobby_messages`

| 字段 | 类型 | 说明 |
|---|---|---|
| `_id` | String | `L` 前缀业务编号（服务端生成，前缀 + 毫秒时间戳 + 序列） |
| `senderId` | String | 发送者用户 ID（取自 HttpSession，禁止客户端伪造） |
| `senderNickname` / `senderUsername` | String | 冗余展示字段，避免渲染时逐条回查 `users` |
| `content` | String | 正文，去空白后非空、最长 500 字（沿用 `chat.message.max-length`） |
| `sendTime` | Instant | 服务端时间，游标分页排序键 |

索引：`idx_lobby_messages_time_id { sendTime: -1, _id: -1 }`（与 `messages` 的复合索引设计同构）。
`explain("executionStats")` 实测：`nReturned=20 / docsExamined=20 / keysExamined=20`，命中该索引，无全表扫描。

> 大厅消息**不写入** `conversations`，也不产生未读数；因此不会污染会话列表、未读统计与好友摘要。

### 5.2 WebSocket 协议扩展（端点仍为 `/ws/chat`）

| 方向 | 类型 | 载荷 | 说明 |
|---|---|---|---|
| 上行 | `LOBBY_TEXT` | `{content}` | 向公共大厅发言 |
| 下行 | `LOBBY_MESSAGE` | `LobbyMessageView` | 广播给**所有在线用户的所有窗口**（含发送者自己的每个窗口） |
| 下行 | `LOBBY_MEMBERS` | `List<UserView>` | 成员上线 / 最后一个窗口离线时广播去重后的完整名单 |

原有 `PING / PONG / TEXT / SENT / READ / READ_DONE / ERROR / PRESENCE / MESSAGE` 全部保持不变。

### 5.3 新增 / 保留 REST 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/lobby/messages?cursor=&size=` | 大厅历史游标分页（默认 20、上限 50，返回时间正序） |
| POST | `/api/lobby/messages` | HTTP 兜底发言（同样「先落库后广播」） |
| GET | `/api/lobby/members` | 当前在线成员（按用户去重） |
| GET | `/api/users/by-id/{userId}` | 按唯一 ID 精确查找，附带好友/待处理申请状态 |
| POST | `/api/friends/requests` | 复用原接口，把查到的 ID 作为 `toUserId` 发起申请 |

### 5.4 Redis 的处理（未新增 Key）

在线成员名单以**应用内存的 `WebSocketSessionRegistry`** 为准（设计文档 4.2 明确「Session 仍由应用内存管理」）。Redis 的 `online:user:{userId}`、`ws:user:{userId}` 仍由 `OnlineStatusService` 维护，用于好友在线状态、心跳续期与故障降级；`ws:user` 保存最近一次连接标识，仅作辅助，**不参与多窗口在线判定**，否则会出现「关掉一个窗口就被判离线」的误判。

---

## 六、多窗口支持的实现要点

1. `register(userId, session)` 以 `Map<userId, Map<sessionId, session>>` 保存连接，**移除原先「关闭旧连接」的逻辑**；每个窗口仍用 `ConcurrentWebSocketSessionDecorator` 包装，支持并发发送。
2. `broadcast()` 遍历 `onlineUserIds()` 再遍历该用户的全部 session；因此同一账号的每个窗口都能收到大厅消息与成员名单。
3. `isConnected(userId)` 判断该用户是否还存在任意连接；`afterConnectionClosed()` 仅在 `false` 时执行 `markOffline`、广播 `PRESENCE` 与刷新成员名单。
4. `members()` / `onlineUserIds()` 按 userId 去重，所以 N 个窗口只显示 1 个成员。
5. 心跳 `PING` 与 90 秒空闲清理仍按**连接**粒度工作，某个窗口假死只清理那一条连接，不影响同账号其他窗口。

---

## 七、验证结果（本机 JDK 17 + MongoDB 8.2 + Redis）

### 7.1 构建与单元测试

- `mvn clean package` → **BUILD SUCCESS**，产出 `target/chat-room-1.0.0.jar`。
- `mvn test` → **13 个测试全部通过，0 失败 / 0 错误**（原有 9 个 + 新增 `LobbyServiceTest` 4 个）。
- 前端 `chat.js` 通过 `node --check` 语法检查。

### 7.2 端到端实测逐项结果

| # | 验证项 | 实测结果 |
|---|---|---|
| 1 | 应用启动 | 日志出现 `Started ChatRoomApplication`，索引检查完成（含 `lobby_messages`） |
| 2 | 页面渲染 | `/` 返回 200；`公共大厅` / `在线成员` / `我的 ID` / 多窗口提示均在；`myUserId` 正确渲染为 `U1796274089086000`；CSS/JS 均 200 |
| 3 | 大厅广播 | 张三窗口 1 发 `LOBBY_TEXT`，**两个张三窗口 + admin + lisi 全部收到** `LOBBY_MESSAGE` |
| 4 | 私聊隔离 | 同一连接发 `TEXT` 私聊，只有李四收到 `MESSAGE`，admin/大厅其他成员收不到 |
| 5 | 在线成员去重 | 建立 4 条 WS 连接（admin 1 个 + 张三 3 个窗口），`/api/lobby/members` 返回 **2 人**：张三、系统管理员 |
| 6 | 多窗口离线判定 | 关闭张三窗口 2 → 成员数仍为 3（仍在线）；关闭最后一个张三窗口 → 成员数降为 2（离线）。**两窗口全程不互相踢下线** |
| 7 | 按唯一 ID 查找 | `GET /api/users/by-id/U1796274089514001` 返回张三资料（含 `friend:false`）；不存在的 ID 返回 `code=1 / 未找到该 ID 对应的用户` |
| 8 | 按 ID 加好友 → 私聊 | admin 按 ID 发申请 → 张三待处理列表可见 → 接受 → admin 好友列表出现张三 → 建会话 → 发私聊 → 张三会话摘要显示该消息，**全链路通过** |
| 9 | HTTP 兜底发言 | `POST /api/lobby/messages` 返回 `L…` 编号与 `sendTimeText`，并广播 |
| 10 | 大厅游标分页 | 连续写入 23 条后，第 1 页 20 条 `hasMore=true`，用 `nextCursor` 取第 2 页，**两页消息 ID 重叠数 = 0** |
| 11 | 索引生效 | 命中 `idx_lobby_messages_time_id`；`docsExamined=20 / keysExamined=20 / nReturned=20` |
| 12 | 未登录鉴权 | 未登录访问 `/api/lobby/messages` 返回 **401**；未登录 WS 握手返回 401 |
| 13 | 管理后台未回退 | `admin / 123456` 登录成功，`/admin` 返回 200，`/api/admin/stats` 返回 `mongoStatus:UP, redisStatus:UP` |
| 14 | 可靠性顺序 | 单元测试覆盖「MongoDB 保存失败 → 抛 503 且不触发广播」 |

---

## 八、怎么体验（现在就能做）

三个服务已在本机运行，直接打开 **http://localhost:8080**：

1. 用 `admin / 123456`、`zhangsan / 123456` 或 `lisi / 123456` 登录（也可注册新账号）；进入即公共大厅。
2. **多窗口**：再开一个普通窗口或无痕窗口登录同一 / 不同账号，在任一窗口发言，所有窗口与所有在线用户同时看到；右侧「在线成员」实时变化。
3. **按 ID 加好友私聊**：顶部复制「我的 ID」发给对方；对方在左侧「输入对方唯一 ID」框粘贴 → 查找 → 发送申请；接受后点击好友进入私聊。也可以**直接点击右侧在线成员**，会自动把对方 ID 填入加好友框。
4. 私聊时点「返回公共大厅」可切回大厅，期间大厅新消息会以未读徽标提示。

---

## 九、与设计文档的对应与必要偏离

| 项 | 说明 |
|---|---|
| 保留 | 5 个原集合字段、原索引名与字段顺序、Redis 四类 Key、`RedisChatStateService` 原样代码、`application.yml` 数据源、消息处理顺序、游标分页、BCrypt、六模块划分、登录限流与管理员校验 |
| 新增集合 | 附录 A 原为 5 个集合，本次新增 `lobby_messages`（第 6 个），命名与索引风格与原脚本一致；`db/init-chat-system.js` 与 `MongoIndexInitializer` 双向同步 |
| 新增协议 | 新增 `LOBBY_TEXT / LOBBY_MESSAGE / LOBBY_MEMBERS` 三种 WebSocket 消息类型与 3 个 REST 接口，未改动任何既有协议 |
| 语义调整 | 原实现「新连接踢掉旧连接（单端在线）」→ 改为「多连接并存」。多窗口是本次明确需求，且设计文档 4.2 未强制单端，仅要求连接标识存 Redis |
| 沿用既有补充 | `users.role` 字段、`admin` 示例账号、`L` 前缀编号、Redis 故障降级等，均为上一版已说明的补充，本次不变 |
| 未实施 | 群聊、图片/文件消息、副本集与分片（设计文档标注「预留 / 本期不实施」），大厅功能同样不涉及 |

---

## 十、初版已知限制与下一步建议

1. **单实例内存注册表**：`WebSocketSessionRegistry` 只在单个 JVM 内有效；若将来多实例部署，大厅广播与在线名单需改为 Redis Pub/Sub 或 MongoDB Change Streams（对应文档 5.1 可扩展方向）。
2. **大厅消息未接入管理后台统计**：`LobbyService.countMessages()` 已预留，可加入 `/api/admin/stats`。
3. **无大厅消息检索 / 撤回 / @提醒 / 敏感词过滤**：可复用 `MessageQueryRepository` 的正则转义检索与 `LoginRateLimiter` 的滑动窗口思路。
4. **无历史清理策略**：如需控制容量，可对 `sendTime` 加 TTL 索引或定期归档。
5. **在线成员以「建立 WebSocket 连接」为准**：仅登录但没打开聊天页的会话不会出现在成员列表（符合「里面装的是所有使用这个网页的人」的语义）。
6. **发送频率**：目前大厅发言只校验长度与封禁状态，未做频控，建议按 userId 加一个短窗口限流。
7. 前端仍是 Thymeleaf + 原生 JS（符合文档 3.1 表示层），未引入 Vue/React 等框架。

---

## 十一、交付物速查

| 文件 | 说明 |
|---|---|
| `LOBBY_REFACTOR_REPORT.md` | 本报告 |
| `README.md` | 项目总说明（已同步 v2 大厅章节与接口表） |
| `RUNNING.md` | 运行手册（按本机实际环境编写） |
| `db/init-chat-system.js` | 初始化脚本（6 集合 / 9 索引） |
| `target/chat-room-1.0.0.jar` | 可直接运行的最新构建产物 |
