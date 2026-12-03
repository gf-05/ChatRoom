package com.example.chat.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 登录频率限制测试（设计文档 6：对登录接口进行频率限制）。
 */
class LoginRateLimiterTest {

    @Test
    void 连续失败达到阈值后应拒绝继续尝试() {
        LoginRateLimiter limiter = new LoginRateLimiter(3, 60);
        String key = "zhangsan|127.0.0.1";

        assertTrue(limiter.isAllowed(key));
        limiter.recordFailure(key);
        limiter.recordFailure(key);
        assertTrue(limiter.isAllowed(key), "未达到阈值时仍允许尝试");

        limiter.recordFailure(key);
        assertFalse(limiter.isAllowed(key), "达到阈值后应拒绝");
        assertEquals(0, limiter.remainingAttempts(key));
    }

    @Test
    void 登录成功后应清零失败记录() {
        LoginRateLimiter limiter = new LoginRateLimiter(2, 60);
        String key = "lisi|127.0.0.1";
        limiter.recordFailure(key);
        limiter.recordFailure(key);
        assertFalse(limiter.isAllowed(key));

        limiter.reset(key);
        assertTrue(limiter.isAllowed(key), "登录成功后应恢复可尝试状态");
    }

    @Test
    void 不同用户名应互不影响() {
        LoginRateLimiter limiter = new LoginRateLimiter(1, 60);
        limiter.recordFailure("a|1.1.1.1");
        assertFalse(limiter.isAllowed("a|1.1.1.1"));
        assertTrue(limiter.isAllowed("b|1.1.1.1"));
    }
}
