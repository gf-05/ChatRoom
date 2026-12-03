package com.example.chat.websocket;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.chat.service.OnlineStatusService;

/**
 * 空闲连接清理任务（设计文档 2.2 在线状态管理模块：异常断线超时清理）。
 *
 * <p>浏览器崩溃、网络中断时 WebSocket 可能来不及正常关闭。服务端定期扫描
 * 超过阈值没有任何上行消息（含心跳）的连接并主动关闭，同时把在线状态置为离线。</p>
 */
@Component
public class IdleSessionReaper {

    private static final Logger log = LoggerFactory.getLogger(IdleSessionReaper.class);

    private final WebSocketSessionRegistry sessionRegistry;
    private final OnlineStatusService onlineStatusService;
    private final long idleTimeoutMillis;

    public IdleSessionReaper(WebSocketSessionRegistry sessionRegistry,
                             OnlineStatusService onlineStatusService,
                             @Value("${chat.presence.idle-timeout-seconds:90}") long idleTimeoutSeconds) {
        this.sessionRegistry = sessionRegistry;
        this.onlineStatusService = onlineStatusService;
        this.idleTimeoutMillis = idleTimeoutSeconds * 1000L;
    }

    /** 每 30 秒扫描一次。 */
    @Scheduled(fixedDelay = 30_000L, initialDelay = 30_000L)
    public void sweep() {
        List<String> affected = sessionRegistry.closeIdleSessions(idleTimeoutMillis);
        if (affected.isEmpty()) {
            return;
        }
        for (String userId : affected.stream().distinct().toList()) {
            if (!sessionRegistry.isConnected(userId)) {
                onlineStatusService.markOffline(userId);
                onlineStatusService.notifyFriendsPresence(userId, false);
                log.info("用户因连接空闲被置为离线: {}", userId);
            }
        }
    }
}
