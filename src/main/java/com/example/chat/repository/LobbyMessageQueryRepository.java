package com.example.chat.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.example.chat.entity.LobbyMessage;

/**
 * 公共大厅历史消息游标分页。
 *
 * <p>与私聊历史一致：按 {@code sendTime desc, _id desc} 排序，以本页最旧一条作为下一页游标，
 * 不使用 skip，避免新消息持续写入时翻页重复。对应索引 idx_lobby_messages_time_id。</p>
 */
@Repository
public class LobbyMessageQueryRepository {

    private final MongoTemplate mongoTemplate;

    public LobbyMessageQueryRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public List<LobbyMessage> findPage(Instant beforeTime, String beforeId, int limit) {
        Query query = new Query();
        if (beforeTime != null && beforeId != null) {
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("sendTime").lt(beforeTime),
                    Criteria.where("sendTime").is(beforeTime).and("_id").lt(beforeId)));
        }
        query.with(Sort.by(Sort.Direction.DESC, "sendTime")
                        .and(Sort.by(Sort.Direction.DESC, "_id")))
                .limit(limit);
        return mongoTemplate.find(query, LobbyMessage.class);
    }

    /** 管理统计与容量评估使用。 */
    public long countAll() {
        return mongoTemplate.count(new Query(), LobbyMessage.class);
    }
}
