package com.example.chat.service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis 数据操作服务（设计文档 附录 B.3 原样实现）。
 *
 * <p>使用 Spring Data Redis 的 StringRedisTemplate，实现在线状态、WebSocket 连接辅助标识、
 * 未读计数和用户资料缓存。对应的 Key 结构见设计文档 4.2：</p>
 *
 * <pre>
 * online:user:{userId}                  String  在线状态，带过期时间
 * ws:user:{userId}                      String  WebSocket 连接辅助标识
 * unread:{userId}:{conversationId}      String  未读消息数
 * cache:user:{userId}                   Hash    用户资料缓存
 * </pre>
 */
@Service
public class RedisChatStateService {

    private final StringRedisTemplate redisTemplate;

    public RedisChatStateService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // 在线状态默认有效期。客户端心跳应在有效期到达前续期。
    private static final long ONLINE_TTL_SECONDS = 60;

    private String onlineKey(String userId) {
        return "online:user:" + userId;
    }

    private String connectionKey(String userId) {
        return "ws:user:" + userId;
    }

    private String unreadKey(String userId, String conversationId) {
        return "unread:" + userId + ":" + conversationId;
    }

    private String userCacheKey(String userId) {
        return "cache:user:" + userId;
    }

    // 用户登录或心跳时设置在线状态，并刷新过期时间。
    public void markOnline(String userId) {
        redisTemplate.opsForValue().set(
            onlineKey(userId),
            "ONLINE",
            ONLINE_TTL_SECONDS,
            TimeUnit.SECONDS
        );
    }

    // 用户退出时清除在线状态。
    public void markOffline(String userId) {
        redisTemplate.delete(onlineKey(userId));
        redisTemplate.delete(connectionKey(userId));
    }

    // 判断用户是否在线；键过期或不存在时返回 false。
    public boolean isOnline(String userId) {
        return Boolean.TRUE.equals(
            redisTemplate.hasKey(onlineKey(userId))
        );
    }

    // 保存当前 WebSocket 连接的辅助标识，并设置过期时间。
    // 单机项目中的实际 WebSocket Session 仍由应用内存管理。
    public void saveConnectionId(String userId, String connectionId) {
        redisTemplate.opsForValue().set(
            connectionKey(userId),
            connectionId,
            ONLINE_TTL_SECONDS,
            TimeUnit.SECONDS
        );
    }

    // 获取连接辅助标识；不存在时返回 null。
    public String getConnectionId(String userId) {
        return redisTemplate.opsForValue().get(connectionKey(userId));
    }

    // 新消息到达时未读数加一，返回增加后的数值。
    public long increaseUnread(String userId, String conversationId) {
        Long result = redisTemplate.opsForValue().increment(
            unreadKey(userId, conversationId)
        );
        return result == null ? 0L : result;
    }

    // 用户打开会话并完成已读处理后清零未读数。
    public void clearUnread(String userId, String conversationId) {
        redisTemplate.opsForValue().set(
            unreadKey(userId, conversationId),
            "0"
        );
    }

    // 读取未读数；键不存在时按 0 处理。
    public long getUnread(String userId, String conversationId) {
        String value = redisTemplate.opsForValue().get(
            unreadKey(userId, conversationId)
        );
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    // 缓存用户公开资料。缓存 30 分钟，减少重复访问 MongoDB。
    public void cacheUserProfile(
        String userId,
        String username,
        String nickname,
        String avatar,
        String signature
    ) {
        String key = userCacheKey(userId);

        redisTemplate.opsForHash().put(key, "username", username);
        redisTemplate.opsForHash().put(key, "nickname", nickname);
        redisTemplate.opsForHash().put(key, "avatar", avatar);
        redisTemplate.opsForHash().put(key, "signature", signature);

        redisTemplate.expire(key, Duration.ofMinutes(30));
    }

    // 读取用户资料缓存；缓存不存在时返回空 Map，由调用方回源 MongoDB。
    public Map<Object, Object> getCachedUserProfile(String userId) {
        return redisTemplate.opsForHash().entries(userCacheKey(userId));
    }

    // 用户资料更新后删除缓存，下一次查询从 MongoDB 重新加载。
    public void evictUserProfile(String userId) {
        redisTemplate.delete(userCacheKey(userId));
    }
}
