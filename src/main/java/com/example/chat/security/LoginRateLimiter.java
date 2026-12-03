package com.example.chat.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 登录频率限制器（设计文档 6：对登录接口进行频率限制）。
 *
 * <p>按「用户名 + 客户端 IP」维护一个滑动窗口失败计数：窗口内失败次数达到阈值后，
 * 该组合在窗口剩余时间内被拒绝登录，避免暴力破解。计数保存在应用内存中，
 * 单机部署下足够；多实例部署时应改用 Redis 实现。</p>
 */
@Component
public class LoginRateLimiter {

    private final int maxAttempts;
    private final long windowMillis;

    /** key -> 最近失败时间戳队列。 */
    private final Map<String, Deque<Long>> failures = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${chat.security.login-max-attempts:5}") int maxAttempts,
            @Value("${chat.security.login-window-seconds:60}") long windowSeconds) {
        this.maxAttempts = maxAttempts;
        this.windowMillis = windowSeconds * 1000L;
    }

    /**
     * 检查是否允许继续尝试登录。
     *
     * @param key 用户名 + IP 组成的键
     * @return true 表示允许
     */
    public boolean isAllowed(String key) {
        Deque<Long> queue = failures.get(key);
        if (queue == null) {
            return true;
        }
        synchronized (queue) {
            evictExpired(queue);
            return queue.size() < maxAttempts;
        }
    }

    /** 记录一次登录失败。 */
    public void recordFailure(String key) {
        Deque<Long> queue = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (queue) {
            evictExpired(queue);
            queue.addLast(System.currentTimeMillis());
        }
    }

    /** 登录成功后清除失败记录。 */
    public void reset(String key) {
        failures.remove(key);
    }

    /** 剩余可尝试次数，用于提示。 */
    public int remainingAttempts(String key) {
        Deque<Long> queue = failures.get(key);
        if (queue == null) {
            return maxAttempts;
        }
        synchronized (queue) {
            evictExpired(queue);
            return Math.max(0, maxAttempts - queue.size());
        }
    }

    private void evictExpired(Deque<Long> queue) {
        long deadline = System.currentTimeMillis() - windowMillis;
        while (!queue.isEmpty() && queue.peekFirst() < deadline) {
            queue.pollFirst();
        }
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }
}
