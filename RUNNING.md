# 运行手册（Windows · 本机实测版）

> 适用环境：Windows 11 + IntelliJ IDEA 2024.3 + JDK 17/21 + MongoDB 8.2 + Redis 3.2
> 实测日期：2026-12-03　结论：`mvn clean package` 成功，`mvn spring-boot:run` 与 `java -jar` 两种方式均可启动，页面、注册登录、好友、消息、管理后台全部可用。

---

## 0. 先看清三件事

| 组成 | 本机情况 | 需要做什么 |
|---|---|---|
| MongoDB | 已注册为 Windows 服务 `MongoDB`，开机自启，监听 `127.0.0.1:27017` | 一般无需操作 |
| Redis | 服务 `Redis` 存在但被**禁用**；当前 6379 是手动启动的进程 | 重启电脑后要手动启动 |
| JDK | `JAVA_HOME=D:\java\Java-jdk`（JDK 21），另有 `D:\java\jdk-17.0.18` | 必须 17 及以上 |
| Maven | `D:\Javaweb\maven\apache-maven-3.6.3-bin\apache-maven-3.6.3`（可用） | IDEA 已内置，命令行用这个 |

> JDK 21 可以正常运行本项目（Spring Boot 3.3.5 支持 17–21），但 `pom.xml` 的编译目标是 17，JDK 8 一定失败。

---

## 1. 启动 MongoDB（约 5 秒）

**方式 A：作为服务启动（推荐，本机已装服务）**

以管理员身份打开 CMD：

```bat
sc query MongoDB
net start MongoDB
```

看到 `SERVICE_NAME: MongoDB` 且 `STATE: 4 RUNNING` 即可。

**方式 B：手动启动（服务不可用时）**

```bat
"C:\Program Files\MongoDB\Server\8.2\bin\mongod.exe" --config "C:\Program Files\MongoDB\Server\8.2\bin\mongod.cfg"
```

数据目录与日志路径写在该配置文件里（`D:\MongoDB\Server\8.2\data`、`D:\MongoDB\Server\8.2\log\mongod.log`），**不要**随意改动。

**验证**（无需 mongosh）：

```bat
netstat -ano | findstr :27017
```

出现 `LISTENING` 即正常。若起动失败，先看 `D:\MongoDB\Server\8.2\log\mongod.log` 末尾 20 行。

---

## 2. 启动 Redis（约 3 秒）

**方式 A：手动启动（本机当前就是这种方式）**

```bat
cd /d D:\redis
redis-server.exe redis.windows.conf
```

窗口保持不关，另开一个窗口验证：

```bat
D:\redis\redis-cli.exe ping
```

返回 `PONG` 即成功（本机 Redis 未设密码，`application.yml` 里也不需要填 password）。

**方式 B：改成 Windows 服务（可选，需管理员）**

```bat
sc config Redis start= auto
net start Redis
```

> 该服务当前是 `Disabled`，改完若启动失败，直接用方式 A 即可，不影响项目运行。

---

## 3. 准备数据库（三种选一，都行）

### 3.1 直接注册（最省事，推荐）
什么都不做。应用启动时会自动创建 `chat_system` 库、5 个集合和 8 个索引（`config/MongoIndexInitializer.java`），你在页面上注册账号即可。

### 3.2 用初始化脚本（需要 mongosh）
本机只有 `mongod`、没有 `mongosh`。若要按设计文档附录 A 建演示数据，先安装 MongoDB Shell，再执行：

```bat
mongosh "mongodb://127.0.0.1:27017/chat_system" --file db\init-chat-system.js
```

### 3.3 用应用内置的演示数据开关（不需要 mongosh）
启动时加一个参数即可，效果与 3.2 相同：

```bat
java -jar target\chat-room-1.0.0.jar --chat.bootstrap.demo-data=true
```

它会写入 `admin`、`zhangsan`、`lisi` 三个账号（密码都是 `123456`），让 `zhangsan` 与 `lisi` 成为好友、带一条示例私聊消息，并往**公共大厅**插入一条欢迎消息。该开关默认关闭，且 `admin` 已存在时自动跳过，可反复启动。

演示账号：

| 用户名 | 密码 | 用途 |
|---|---|---|
| `admin` | `123456` | 管理员，可进 `/admin` |
| `zhangsan` | `123456` | 普通用户，已与 lisi 是好友 |
| `lisi` | `123456` | 普通用户 |

---

## 4. 启动应用

### 4.1 IDEA 启动（你当前使用的方式）

1. `File → Open`，选择 `D:\springboot\ChatRoom`（或直接选 `pom.xml`，选 **Open as Project**）。
2. 等右下角 Maven 依赖导入结束。若下载很慢：`Settings → Build, Execution, Deployment → Build Tools → Maven`，把 **Local repository** 指向本机已有仓库 `D:\Javaweb\maven\maven_repository`，勾选 **Work offline** 后重新导入。
3. `File → Project Structure → Project`：**SDK 选 17 或 21**，**Language level 选 17**。
4. 打开 `src/main/java/com/example/chat/ChatRoomApplication.java`，点左侧绿色三角 → **Run 'ChatRoomApplication'**。
5. 控制台出现以下两行即成功：

```
Started ChatRoomApplication in 2.5 seconds
MongoDB 索引检查完成（users / friendships / friend_requests / messages / conversations）
```

### 4.2 命令行启动

```bat
cd /d D:\springboot\ChatRoom
set JAVA_HOME=D:\java\jdk-17.0.18
set MAVEN_OPTS=-Dfile.encoding=UTF-8

REM 打包（第一次会下载依赖，约 1–3 分钟）
D:\Javaweb\maven\apache-maven-3.6.3-bin\apache-maven-3.6.3\bin\mvn.cmd clean package

REM 运行
java -jar target\chat-room-1.0.0.jar
```

也可以不打包直接跑：

```bat
D:\Javaweb\maven\apache-maven-3.6.3-bin\apache-maven-3.6.3\bin\mvn.cmd spring-boot:run
```

> **端口被环境变量改掉的坑**：如果系统里存在 `SERVER_PORT` 环境变量，会覆盖 `application.yml` 的 8080。
> 需要固定端口时显式指定：`java -jar target\chat-room-1.0.0.jar --server.port=8080`

---

## 5. 验收步骤（5 分钟走完，答辩可直接照做）

> v2 起首屏就是**公共大厅**，以下按新界面演示。

1. 浏览器打开 <http://localhost:8080> → 自动跳到登录页，页面标题「轻聊聊天室 · 公共大厅」。
2. 用 `admin / 123456`、`zhangsan / 123456`、`lisi / 123456` 登录，或点「注册」新建账号（密码 ≥ 6 位，两次一致）。
3. **大厅广播**：无痕窗口（或另一浏览器）再登录一个账号，两个窗口在公共大厅发言，对方**不刷新**即可看到；右侧「在线成员」实时变化。
4. **多窗口**：用同一账号再开一个窗口，两个窗口都保持连接、都能收发大厅消息；在线成员里该账号只显示 1 人；关掉其中一个窗口仍在线，关掉最后一个才从名单消失。
5. **按唯一 ID 加好友**：顶部复制「我的 ID」；另一账号在左侧「输入对方唯一 ID」框粘贴 → 查找 → 发送申请（也可**直接点击右侧在线成员**自动填入 ID）。
6. 对方侧出现好友申请红点 → 点「接受」→ 好友列表出现对方（绿色在线点）。
7. **私聊**：点击好友进入私聊，发一条消息，对方不刷新即可收到；私聊不会出现在公共大厅。
8. 点「返回公共大厅」切回大厅，期间大厅新消息以未读徽标提示；向上滚动加载更早的历史（每页 20 条，游标分页，不重复）。
9. 未读与已读：未打开私聊会话时好友项显示未读数；点开后清零。
10. 管理后台：退出后用 `admin / 123456` 登录 → 访问 <http://localhost:8080/admin> → 可看到用户总数、消息总数、Mongo/Redis 状态，能封禁/解封用户。
11. 后台数据：`D:\redis\redis-cli.exe keys *` 能看到 `online:user:*`、`unread:*`、`cache:user:*`、`ws:user:*` 四类 Key。
12. 大厅集合：`lobby_messages` 与 `idx_lobby_messages_time_id` 索引由应用启动时自动创建，可用 MongoDB Compass 查看。

### 5.1 多端口 / 多实例运行

同一个 jar 可以用不同 `--server.port` 起多个实例，它们**共用同一个 MongoDB 与 Redis**：

```bat
REM 窗口 1：8080
java -jar target\chat-room-1.0.0.jar --server.port=8080

REM 窗口 2：8081（必须显式指定，否则会撞端口；SERVER_PORT 环境变量也会覆盖 yml）
java -jar target\chat-room-1.0.0.jar --server.port=8081

REM 窗口 3：任意端口
java -jar target\chat-room-1.0.0.jar --server.port=9000
```

Maven / IDEA 方式：

```bat
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```

IDEA：`Run → Edit Configurations → Program arguments` 填 `--server.port=8081`，并勾选 `Allow multiple instances`（或复制一份配置）。

**多实例能共享什么、不能共享什么（实测）**：

| 能力 | 是否跨实例共享 | 说明 |
|---|---|---|
| 用户、好友、私聊消息、大厅历史 | ✅ 共享 | 都存 MongoDB，任一实例写入其他实例刷新即可见 |
| Redis 在线标记 / 未读数 / 资料缓存 | ✅ 共享 | 同一套 Key，`online:user:*` 等是全局的 |
| 登录会话（HttpSession） | ❌ 不共享 | 每个 JVM 各有自己的内存 HttpSession；浏览器 Cookie 按「域名 + 路径」隔离而**不按端口隔离**，`localhost:8080` 与 `localhost:8081` 共用同一个 `JSESSIONID`，后登录的账号会覆盖前一个 Cookie，回到旧端口就被踢回 `/login` |
| **公共大厅实时广播** | ❌ 不共享 | 广播基于各实例内存的 `WebSocketSessionRegistry`（`ConcurrentHashMap`），8081 发的消息 8080 的窗口**实时收不到**（刷新页面才能在 MongoDB 历史里看到） |
| 私聊实时推送 | ❌ 不共享 | 同上：发送方所在实例找不到接收方的 WebSocketSession，推送失败；消息仍落库，但接收方要刷新才看得到 |
| 在线成员名单 / 好友上线提醒 | ❌ 不共享 | `members()` 与本实例连接数、PRESENCE 广播都只覆盖本实例的会话 |

**不改动代码时的临时验证办法**（只是让两个账号能各自登录，仍不能跨端口实时收消息）：

1. 用两个不同的浏览器（或一个普通窗口 + 一个无痕窗口），Cookie 相互隔离；
2. 或者一个端口用 `localhost`，另一个用 `127.0.0.1`（浏览器按主机名隔离 Cookie）；
3. 或者给每个实例指定不同的 Session Cookie 名，例如：
   `java -jar target/chat-room-1.0.0.jar --server.port=8081 --server.servlet.session.cookie.name=JSESSIONID_8081`
   这样两个登录态可以同时存在，但实时推送依旧各管各的。

**要真正互通（同一大厅 + 跨端口实时私聊），需要代码级改造**：

1. 用 Redis Pub/Sub（或 MongoDB Change Stream）做跨实例事件总线：任一实例发消息/上下线后发布事件，所有实例订阅并推给自己本地的 WebSocketSession；
2. 公共大厅在线名单改为汇总 Redis 的 `ws:user:*` / `online:user:*`，而不是只读本实例内存；
3. 会话若要跨实例复用，引入 Spring Session + Redis，并给不同端口配置不同 Cookie 名避免互相覆盖。

> 结论：多端口适合「并行跑多套环境 / 演示不同分支 / 压测单机多实例」，但它**不是同一个聊天室**。
> 跨域实时互通属于《公共大厅改造报告》第十节列出的下一步方向（Redis Pub/Sub / MongoDB Change Streams）。

各实例日志分开写，便于排查：`logs\app.log`（默认 8080）、`logs\app-8081.log` 等。

---

## 6. 常见问题速查

| 现象 | 原因 | 解决 |
|---|---|---|
| `Port 8080 was already in use` | 已有一个实例在跑（IDEA 里没停） | `netstat -ano \| findstr :8080` 找到 PID → `taskkill /F /PID 该PID`，或换端口 `--server.port=8081` |
| 启动报 `MongoTimeoutException` / `Exception opening socket` | MongoDB 没启动或端口不是 27017 | 回到第 1 步 |
| 日志大量 `RedisConnectionFailureException`，但页面能用 | Redis 没启动（设计文档 5.1 允许降级） | 回到第 2 步；此时在线状态、未读数会退化 |
| 登录提示「用户名或密码错误」 | 账号不存在 / 密码错 | 用自己注册的账号；或先执行第 3 步拿到 `admin/123456` |
| 登录提示「登录失败次数过多」 | 1 分钟内输错 5 次触发限流 | 等 60 秒再试 |
| IDEA 报 `invalid target release: 17` 或 `class file version 61.0` | 项目 SDK 指向了 JDK 8 | Project Structure 改 SDK 为 17/21 |
| 页面没样式、按钮错乱 | 浏览器缓存了旧 CSS | `Ctrl + F5` 强制刷新 |
| 消息发出但对方收不到 | 对方 WebSocket 断线（会话超时/网络） | 刷新对方页面；服务端 90 秒无心跳会清理空闲连接 |
| 控制台中文乱码 | Windows 控制台代码页 | `chcp 65001`，或 IDEA 设置 `File Encoding = UTF-8`（不影响网页显示） |
| `mvn` 不是内部或外部命令 | 没配 PATH | 用完整路径 `D:\Javaweb\maven\apache-maven-3.6.3-bin\apache-maven-3.6.3\bin\mvn.cmd` |
| 依赖下载卡住 | 中央仓库网络慢 | IDEA 里用本机仓库 `D:\Javaweb\maven\maven_repository` 并开离线模式 |

---

## 7. 停止与重置

```bat
REM 停止应用：IDEA 里点红色方块；命令行窗口 Ctrl + C

REM 停止 Redis（会丢弃未落盘数据）
D:\redis\redis-cli.exe shutdown nosave

REM 停止 MongoDB 服务（管理员）
net stop MongoDB
```

**清空业务数据重来**：用 mongosh 或 MongoDB Compass 删除 `chat_system` 库即可：

```javascript
use chat_system
db.dropDatabase()
```

> 不建议手工删 `D:\MongoDB\Server\8.2\data` 下的文件，容易损坏 WiredTiger 存储。

---

## 8. 一分钟自检命令

```bat
netstat -ano | findstr ":27017 :6379 :8080"    REM 三个端口都应有 LISTENING
D:\redis\redis-cli.exe ping                     REM 期望 PONG
curl http://localhost:8080/login                REM 期望返回 HTML，含「轻聊聊天室」
```
