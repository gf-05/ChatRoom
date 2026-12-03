package com.example.chat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * 业务编号生成器测试（设计文档 4.1、5.2：服务端生成唯一编号）。
 */
class IdGeneratorTest {

    @Test
    void 生成的编号应带业务前缀且互不重复() {
        IdGenerator generator = new IdGenerator();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            ids.add(generator.nextMessageId());
        }
        assertEquals(5000, ids.size(), "5000 次生成不应出现重复编号");

        String messageId = generator.nextMessageId();
        assertTrue(messageId.startsWith("M"), "消息编号应以 M 开头");
        assertTrue(generator.nextUserId().startsWith("U"));
        assertTrue(generator.nextConversationId().startsWith("C"));
        assertTrue(generator.nextFriendRequestId().startsWith("R"));
        assertTrue(generator.nextFriendshipId().startsWith("F"));
    }

    @Test
    void 不同前缀生成的编号应不同() {
        IdGenerator generator = new IdGenerator();
        assertNotEquals(generator.nextMessageId().substring(1), generator.nextConversationId().substring(1));
    }
}
