package com.example.chat.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.chat.entity.Message;

/**
 * messages 集合基础数据访问接口（设计文档 4.1.4）。
 *
 * <p>游标分页、关键词检索、未读统计等需要组合条件的查询由
 * {@link MessageQueryRepository} 使用 MongoTemplate 实现。</p>
 */
public interface MessageRepository extends MongoRepository<Message, String> {

    /** 统计某会话的消息总数（方案验证 / 管理统计）。 */
    long countByConversationId(String conversationId);
}
