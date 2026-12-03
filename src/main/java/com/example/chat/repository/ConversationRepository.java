package com.example.chat.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import com.example.chat.entity.Conversation;

/**
 * conversations 集合数据访问接口（设计文档 4.1.5）。
 */
public interface ConversationRepository extends MongoRepository<Conversation, String> {

    /**
     * 查询同时包含指定两个用户编号的会话，用于「查询前先检查会话是否存在」。
     * $all 命中 idx_conversations_users_lasttime 索引。
     */
    @Query("{ 'userIds': { $all: ?0 } }")
    List<Conversation> findByUserIdsContainingAll(List<String> userIds);

    /** 查询某用户参与的全部会话，按最近消息时间倒序（会话列表）。 */
    @Query(value = "{ 'userIds': ?0 }", sort = "{ 'lastMessageTime': -1 }")
    List<Conversation> findByUserIdsOrderByLastMessageTimeDesc(String userId);
}
