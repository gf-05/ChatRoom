package com.example.chat.service;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis 状态访问门面，为 {@link RedisChatStateService} 提供故障降级（设计文档 5.1、5.4）。
 *
 * <p>设计文档要求「Redis 主要保存可重新生成的数据，Redis 故障时应允许用户资料回源 MongoDB，
 * 在线状态在用户重新连接后恢复」。因此本类对每个 Redis 调用做异常隔离：
 * Redis 不可用时在线状态按离线处理、未读计数退化为 0、资料缓存直接穿透到 MongoDB，
 * 保证聊天主流程（MongoDB 持久化 + WebSocket 推送）不因缓存故障中断。</p>
 */
@Service
public class ChatStateFacade {

    private static final Logger log = LoggerFactory.getLogger(ChatStateFacade.class);

    private final RedisChatStateService redisChatStateService;
    private final StringRedisTemplate redisTemplate;

    public ChatStateFacade(RedisChatStateService redisChatStateService, StringRedisTemplate redisTemplate) {
        this.redisChatStateService = redisChatStateService;
        this.redisTemplate = redisTemplate;
    }

    public void markOnline(String userId) {
        try {
            redisChatStateService.markOnline(userId);
        } catch (RuntimeException ex) {
            logRedisFailure("markOnline", ex);
        }
    }

    public void markOffline(String userId) {
        try {
            redisChatStateService.markOffline(userId);
        } catch (RuntimeException ex) {
            logRedisFailure("markOffline", ex);
        }
    }

    /** 在线状态查询；Redis 不可用时按离线处理。 */
    public boolean isOnline(String userId) {
        try {
            return redisChatStateService.isOnline(userId);
        } catch (RuntimeException ex) {
            logRedisFailure("isOnline", ex);
            return false;
        }
    }

    public void saveConnectionId(String userId, String connectionId) {
        try {
            redisChatStateService.saveConnectionId(userId, connectionId);
        } catch (RuntimeException ex) {
            logRedisFailure("saveConnectionId", ex);
        }
    }

    public void increaseUnread(String userId, String conversationId) {
        try {
            redisChatStateService.increaseUnread(userId, conversationId);
        } catch (RuntimeException ex) {
            logRedisFailure("increaseUnread", ex);
        }
    }

    public void clearUnread(String userId, String conversationId) {
        try {
            redisChatStateService.clearUnread(userId, conversationId);
        } catch (RuntimeException ex) {
            logRedisFailure("clearUnread", ex);
        }
    }

    public long getUnread(String userId, String conversationId) {
        try {
            return redisChatStateService.getUnread(userId, conversationId);
        } catch (RuntimeException ex) {
            logRedisFailure("getUnread", ex);
            return 0L;
        }
    }

    /**
     * 重建未读计数（Redis 数据丢失后由 MongoDB 重算）。
     *
     * <p>附录 B.3 的 RedisChatStateService 只提供 increment/clear，没有“写回定值”的方法，
     * 这里按同一 Key 规则（unread:{userId}:{conversationId}）直接写回重算结果。</p>
     */
    public void resetUnread(String userId, String conversationId, long value) {
        try {
            redisTemplate.opsForValue().set(
                    "unread:" + userId + ":" + conversationId,
                    String.valueOf(Math.max(value, 0)));
        } catch (RuntimeException ex) {
            logRedisFailure("resetUnread", ex);
        }
    }

    public void cacheUserProfile(String userId, String username, String nickname, String avatar, String signature) {
        try {
            redisChatStateService.cacheUserProfile(userId, username, nickname, avatar, signature);
        } catch (RuntimeException ex) {
            logRedisFailure("cacheUserProfile", ex);
        }
    }

    /** 读取资料缓存；Redis 不可用或未命中时返回 null，由调用方回源 MongoDB。 */
    public Map<Object, Object> getCachedUserProfile(String userId) {
        try {
            Map<Object, Object> cached = redisChatStateService.getCachedUserProfile(userId);
            return (cached == null || cached.isEmpty()) ? null : cached;
        } catch (RuntimeException ex) {
            logRedisFailure("getCachedUserProfile", ex);
            return null;
        }
    }

    public void evictUserProfile(String userId) {
        try {
            redisChatStateService.evictUserProfile(userId);
        } catch (RuntimeException ex) {
            logRedisFailure("evictUserProfile", ex);
        }
    }

    private void logRedisFailure(String operation, RuntimeException ex) {
        log.debug("Redis 操作 {} 失败，已降级处理：{}", operation, ex.getMessage());
    }
}
