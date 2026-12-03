package com.example.chat.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

/**
 * MongoDB 索引初始化（设计文档 4.1、5.2、7.2 与附录 A）。
 *
 * <p>应用启动时按附录 A 的索引名称与字段顺序创建索引，保证代码与初始化脚本、
 * 设计文档三者的索引完全一致；已存在的同名索引不会被重建。
 * MongoDB 暂时不可用时只记录警告，不阻塞应用启动（Redis/Mongo 恢复后仍可服务）。</p>
 */
@Component
public class MongoIndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    private final MongoTemplate mongoTemplate;

    public MongoIndexInitializer(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureIndexes();
            log.info("MongoDB 索引检查完成（users / friendships / friend_requests / messages / conversations / lobby_messages / user_files）");
        } catch (Exception ex) {
            log.warn("MongoDB 索引初始化失败，请确认 MongoDB 已启动：{}", ex.getMessage());
        }
    }

    private void ensureIndexes() {
        // 用户名唯一，防止重复注册
        mongoTemplate.indexOps("users").ensureIndex(
                new Index().on("username", Sort.Direction.ASC)
                        .unique().named("uk_users_username"));
        // 昵称普通索引，用于昵称搜索
        mongoTemplate.indexOps("users").ensureIndex(
                new Index().on("nickname", Sort.Direction.ASC)
                        .named("idx_users_nickname"));

        // 好友关系双向保存，复合唯一索引防止重复关系
        mongoTemplate.indexOps("friendships").ensureIndex(
                new Index().on("userId", Sort.Direction.ASC)
                        .on("friendId", Sort.Direction.ASC)
                        .unique().named("uk_friendships_pair"));

        // 查询某用户收到的待处理申请
        mongoTemplate.indexOps("friend_requests").ensureIndex(
                new Index().on("toUserId", Sort.Direction.ASC)
                        .on("status", Sort.Direction.ASC)
                        .on("createTime", Sort.Direction.DESC)
                        .named("idx_requests_receiver_status_time"));
        // 查询某用户发出的申请
        mongoTemplate.indexOps("friend_requests").ensureIndex(
                new Index().on("fromUserId", Sort.Direction.ASC)
                        .on("status", Sort.Direction.ASC)
                        .on("createTime", Sort.Direction.DESC)
                        .named("idx_requests_sender_status_time"));

        // 按会话查询消息，并按时间和编号稳定排序
        mongoTemplate.indexOps("messages").ensureIndex(
                new Index().on("conversationId", Sort.Direction.ASC)
                        .on("sendTime", Sort.Direction.DESC)
                        .on("_id", Sort.Direction.DESC)
                        .named("idx_messages_conversation_time_id"));
        // 查询接收方未读消息
        mongoTemplate.indexOps("messages").ensureIndex(
                new Index().on("receiverId", Sort.Direction.ASC)
                        .on("conversationId", Sort.Direction.ASC)
                        .on("readStatus", Sort.Direction.ASC)
                        .named("idx_messages_receiver_conversation_read"));

        // 公共大厅历史消息：仅按时间与编号游标翻页
        mongoTemplate.indexOps("lobby_messages").ensureIndex(
                new Index().on("sendTime", Sort.Direction.DESC)
                        .on("_id", Sort.Direction.DESC)
                        .named("idx_lobby_messages_time_id"));

        // 查询用户参与的会话，并按最近消息时间排序
        mongoTemplate.indexOps("conversations").ensureIndex(
                new Index().on("userIds", Sort.Direction.ASC)
                        .on("lastMessageTime", Sort.Direction.DESC)
                        .named("idx_conversations_users_lasttime"));

        // 个人微云盘：我的文件列表与文件归属校验
        mongoTemplate.indexOps("user_files").ensureIndex(
                new Index().on("ownerId", Sort.Direction.ASC)
                        .on("status", Sort.Direction.ASC)
                        .on("uploadTime", Sort.Direction.DESC)
                        .named("idx_user_files_owner_status_time"));
        mongoTemplate.indexOps("user_files").ensureIndex(
                new Index().on("fileId", Sort.Direction.ASC)
                        .on("ownerId", Sort.Direction.ASC)
                        .unique().named("uk_user_files_file_owner"));
    }
}
