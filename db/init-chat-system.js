// 轻聊聊天室系统 MongoDB 初始化脚本（设计文档 附录 A.1）
// 连接 MongoDB 后执行：mongosh "mongodb://localhost:27017" --file init-chat-system.js
const dbName = "chat_system";
const chatDb = db.getSiblingDB(dbName);

// 仅在首次初始化时创建集合；已有集合不会被删除。
const collections = [
  "users",
  "friendships",
  "friend_requests",
  "messages",
  "conversations",
  // v2 公共聊天室：全体用户共享的大厅消息流
  "lobby_messages"
];

collections.forEach(function (name) {
  if (!chatDb.getCollectionNames().includes(name)) {
    chatDb.createCollection(name);
  }
});

// 用户名唯一，防止重复注册。
chatDb.users.createIndex(
  { username: 1 },
  { unique: true, name: "uk_users_username" }
);

// 用户昵称可重复，普通索引用于昵称搜索。
chatDb.users.createIndex(
  { nickname: 1 },
  { name: "idx_users_nickname" }
);

// 好友关系双向保存；复合唯一索引防止重复关系。
chatDb.friendships.createIndex(
  { userId: 1, friendId: 1 },
  { unique: true, name: "uk_friendships_pair" }
);

// 查询某用户收到的待处理申请。
chatDb.friend_requests.createIndex(
  { toUserId: 1, status: 1, createTime: -1 },
  { name: "idx_requests_receiver_status_time" }
);

// 查询某用户发出的申请。
chatDb.friend_requests.createIndex(
  { fromUserId: 1, status: 1, createTime: -1 },
  { name: "idx_requests_sender_status_time" }
);

// 按会话查询消息，并按时间和编号稳定排序。
chatDb.messages.createIndex(
  { conversationId: 1, sendTime: -1, _id: -1 },
  { name: "idx_messages_conversation_time_id" }
);

// 查询接收方未读消息。
chatDb.messages.createIndex(
  { receiverId: 1, conversationId: 1, readStatus: 1 },
  { name: "idx_messages_receiver_conversation_read" }
);

// 查询用户参与的会话，并按最近消息时间排序。
chatDb.conversations.createIndex(
  { userIds: 1, lastMessageTime: -1 },
  { name: "idx_conversations_users_lasttime" }
);

// 公共大厅历史消息：仅按时间与编号游标翻页。
chatDb.lobby_messages.createIndex(
  { sendTime: -1, _id: -1 },
  { name: "idx_lobby_messages_time_id" }
);

// 以下数据仅用于开发联调。三个示例账号的密码统一为 123456，
// passwordHash 为 BCrypt(强度 10) 生成的可用哈希，可直接登录。
const now = new Date();

chatDb.users.updateOne(
  { _id: "U10001" },
  {
    $setOnInsert: {
      username: "zhangsan",
      passwordHash: "$2a$10$ioqdH7N84YkFabuvSsZB7.rXh.tOEnfnBUDVmrdcPteu/EJp7HXoW",
      nickname: "张三",
      avatar: "/images/default.png",
      signature: "你好，欢迎聊天",
      status: "NORMAL",
      role: "USER",
      createTime: now,
      updateTime: now
    }
  },
  { upsert: true }
);

chatDb.users.updateOne(
  { _id: "U10002" },
  {
    $setOnInsert: {
      username: "lisi",
      passwordHash: "$2a$10$ycfBiIuS/zpjUSnAwJaf2ezio5yYbXu05PUvSLXOjP.l.W0oBLPg2",
      nickname: "李四",
      avatar: "/images/default.png",
      signature: "一起交流学习",
      status: "NORMAL",
      role: "USER",
      createTime: now,
      updateTime: now
    }
  },
  { upsert: true }
);

// 管理员账号（设计文档 2.1 系统角色分析：系统管理员），密码 123456。
// 仅用于本地联调，正式环境请通过应用注册后手工改角色。
chatDb.users.updateOne(
  { _id: "U10009" },
  {
    $setOnInsert: {
      username: "admin",
      passwordHash: "$2a$10$DXa1erdhMR/QELA7O00OM.yHzMcfKtmyegkWLO.2J5rDy7X4feN/G",
      nickname: "系统管理员",
      avatar: "/images/default.png",
      signature: "系统管理账号",
      status: "NORMAL",
      role: "ADMIN",
      createTime: now,
      updateTime: now
    }
  },
  { upsert: true }
);

// 双向好友关系，使用 upsert 保证脚本可重复执行。
chatDb.friendships.updateOne(
  { userId: "U10001", friendId: "U10002" },
  { $setOnInsert: { createTime: now } },
  { upsert: true }
);
chatDb.friendships.updateOne(
  { userId: "U10002", friendId: "U10001" },
  { $setOnInsert: { createTime: now } },
  { upsert: true }
);

// 示例会话。
chatDb.conversations.updateOne(
  { _id: "C10001" },
  {
    $setOnInsert: {
      userIds: ["U10001", "U10002"],
      lastMessageId: "M10001",
      lastMessageContent: "你好，最近怎么样？",
      lastMessageTime: now,
      createTime: now
    }
  },
  { upsert: true }
);

// 示例消息。
chatDb.messages.updateOne(
  { _id: "M10001" },
  {
    $setOnInsert: {
      conversationId: "C10001",
      senderId: "U10001",
      receiverId: "U10002",
      content: "你好，最近怎么样？",
      messageType: "TEXT",
      sendTime: now,
      readStatus: false
    }
  },
  { upsert: true }
);

// 公共大厅示例欢迎消息（v2）。大厅消息不写入 conversations / messages，
// 与私聊数据完全隔离；所有登录用户进入主界面时都能看到这条历史。
chatDb.lobby_messages.updateOne(
  { _id: "L10001" },
  {
    $setOnInsert: {
      senderId: "U10001",
      senderUsername: "zhangsan",
      senderNickname: "张三",
      content: "欢迎来到公共大厅！这里的所有在线用户都能看到你的发言。",
      sendTime: now
    }
  },
  { upsert: true }
);

print("chat_system 初始化完成。");
printjson(chatDb.getCollectionNames());
