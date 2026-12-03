package com.example.chat.config;

import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * 网盘配额字段初始化：为存量用户补 usedBytes / quotaBytes，并按 user_files 重新核算。
 * 幂等，MongoDB 不可用时只警告，不阻塞启动。
 */
@Component
@Order(3)
public class DriveQuotaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DriveQuotaInitializer.class);

    private final MongoTemplate mongoTemplate;
    private final long defaultQuotaBytes;

    public DriveQuotaInitializer(MongoTemplate mongoTemplate,
                                 @Value("${chat.drive.quota-bytes:1073741824}") long defaultQuotaBytes) {
        this.mongoTemplate = mongoTemplate;
        this.defaultQuotaBytes = defaultQuotaBytes;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            mongoTemplate.updateMulti(
                    Query.query(Criteria.where("usedBytes").exists(false)),
                    new Update().set("usedBytes", 0L), "users");
            mongoTemplate.updateMulti(
                    Query.query(Criteria.where("quotaBytes").exists(false)),
                    new Update().set("quotaBytes", defaultQuotaBytes), "users");

            Aggregation aggregation = Aggregation.newAggregation(
                    Aggregation.match(Criteria.where("status").is("ACTIVE")),
                    Aggregation.group("ownerId").sum("size").as("total"));
            AggregationResults<Document> results =
                    mongoTemplate.aggregate(aggregation, "user_files", Document.class);
            for (Document row : results.getMappedResults()) {
                String ownerId = row.getString("_id");
                if (ownerId == null) {
                    continue;
                }
                Object value = row.get("total");
                long total = value instanceof Number number ? number.longValue() : 0L;
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(ownerId)),
                        new Update().set("usedBytes", total), "users");
            }
            log.info("网盘配额字段检查完成");
        } catch (Exception ex) {
            log.warn("网盘配额初始化失败（不影响应用启动）：{}", ex.getMessage());
        }
    }
}
