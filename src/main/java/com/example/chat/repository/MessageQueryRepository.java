package com.example.chat.repository;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import com.example.chat.entity.Message;

/**
 * 消息的复杂查询（设计文档 4.1.4、5.2、7.2）。
 *
 * <p>游标分页条件：{@code sendTime < cursorTime} 或 {@code (sendTime = cursorTime 且 _id < cursorId)}，
 * 排序 {@code sendTime desc, _id desc}，可命中索引 idx_messages_conversation_time_id，
 * 避免 skip 偏移分页在消息持续写入时出现重复或漏读。</p>
 */
@Repository
public class MessageQueryRepository {

    private final MongoTemplate mongoTemplate;

    public MessageQueryRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * 按会话查询一页历史消息（时间倒序）。
     *
     * @param conversationId 会话编号
     * @param beforeTime     游标时间，首页传 null
     * @param beforeId       游标消息编号，首页传 null
     * @param limit          查询条数（通常为 size + 1，用于判断是否还有下一页）
     */
    public List<Message> findPage(String conversationId, Instant beforeTime, String beforeId, int limit) {
        Query query = new Query(Criteria.where("conversationId").is(conversationId));
        if (beforeTime != null && beforeId != null) {
            Criteria cursor = new Criteria().orOperator(
                    Criteria.where("sendTime").lt(beforeTime),
                    Criteria.where("sendTime").is(beforeTime).and("_id").lt(beforeId));
            query.addCriteria(cursor);
        }
        query.with(Sort.by(Sort.Direction.DESC, "sendTime")
                        .and(Sort.by(Sort.Direction.DESC, "_id")))
                .limit(limit);
        return mongoTemplate.find(query, Message.class);
    }

    /**
     * 会话内文本关键词检索（设计文档 2.2 历史消息管理模块：支持基础文本关键词查询）。
     *
     * <p>关键词使用 {@link Pattern#quote(String)} 转义，防止正则注入；返回时间倒序的前 limit 条。</p>
     */
    public List<Message> searchByKeyword(String conversationId, String keyword, int limit) {
        Pattern pattern = Pattern.compile(Pattern.quote(keyword), Pattern.CASE_INSENSITIVE);
        Query query = new Query(Criteria.where("conversationId").is(conversationId)
                .and("content").regex(pattern));
        query.with(Sort.by(Sort.Direction.DESC, "sendTime")
                        .and(Sort.by(Sort.Direction.DESC, "_id")))
                .limit(limit);
        return mongoTemplate.find(query, Message.class);
    }

    /** 统计某接收方在某会话中的未读消息数（Redis 未读计数丢失后用于重建）。 */
    public long countUnread(String receiverId, String conversationId) {
        Query query = new Query(Criteria.where("receiverId").is(receiverId)
                .and("conversationId").is(conversationId)
                .and("readStatus").is(false));
        return mongoTemplate.count(query, Message.class);
    }

    /**
     * 把某会话中发给指定用户的未读消息批量置为已读。
     *
     * @return 更新的文档数量
     */
    public long markRead(String receiverId, String conversationId) {
        Query query = new Query(Criteria.where("receiverId").is(receiverId)
                .and("conversationId").is(conversationId)
                .and("readStatus").is(false));
        Update update = new Update().set("readStatus", true);
        return mongoTemplate.updateMulti(query, update, Message.class).getModifiedCount();
    }

    /** 统计消息总数（管理后台基础统计）。 */
    public long countAll() {
        return mongoTemplate.count(new Query(), Message.class);
    }
}
