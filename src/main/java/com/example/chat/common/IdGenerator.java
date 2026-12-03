package com.example.chat.common;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

/**
 * 业务主键生成器（设计文档 4.1：文档 _id 为带前缀的业务编号，如 U10001 / M10001 / C10001）。
 *
 * <p>编号由「前缀 + 毫秒时间戳 + 三位序列号」组成，保证：
 * 单机内唯一、按生成时间递增（便于以 _id 作为排序的次级键）、不依赖外部服务。</p>
 *
 * <p>设计文档 5.2 要求「消息由服务端生成唯一编号和时间」，因此客户端传入的编号一律忽略。</p>
 */
@Component
public class IdGenerator {

    /** 用户编号前缀。 */
    public static final String PREFIX_USER = "U";
    /** 好友关系编号前缀。 */
    public static final String PREFIX_FRIENDSHIP = "F";
    /** 好友申请编号前缀。 */
    public static final String PREFIX_FRIEND_REQUEST = "R";
    /** 消息编号前缀。 */
    public static final String PREFIX_MESSAGE = "M";
    /** 会话编号前缀。 */
    public static final String PREFIX_CONVERSATION = "C";

    private final AtomicInteger sequence = new AtomicInteger();

    /**
     * 生成下一个业务编号。
     *
     * @param prefix 业务前缀，见本类常量
     * @return 形如 M1733123456789001 的编号
     */
    public String next(String prefix) {
        long now = System.currentTimeMillis();
        int seq = Math.floorMod(sequence.getAndIncrement(), 1000);
        return prefix + now + String.format("%03d", seq);
    }

    public String nextUserId() {
        return next(PREFIX_USER);
    }

    public String nextFriendshipId() {
        return next(PREFIX_FRIENDSHIP);
    }

    public String nextFriendRequestId() {
        return next(PREFIX_FRIEND_REQUEST);
    }

    public String nextMessageId() {
        return next(PREFIX_MESSAGE);
    }

    public String nextConversationId() {
        return next(PREFIX_CONVERSATION);
    }
}
