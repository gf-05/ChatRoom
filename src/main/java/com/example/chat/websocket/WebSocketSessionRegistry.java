package com.example.chat.websocket;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * WebSocket 会话注册表（设计文档 4.2：ws:user:{userId} 保存连接辅助标识，
 * 实际 WebSocket Session 仍由应用内存管理）。
 *
 * <p>并发与一致性处理：</p>
 * <ul>
 *   <li>每个 Session 使用 {@link ConcurrentWebSocketSessionDecorator} 包装，允许并发发送；</li>
 *   <li>同一用户允许多个窗口/标签页同时连接，群发时逐连接推送，在线人数仍按用户去重；</li>
 *   <li>记录最后活跃时间，供空闲连接超时清理使用（设计文档 2.2 异常断线超时清理）。</li>
 * </ul>
 */
@Component
public class WebSocketSessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

    /** 发送超时（毫秒）与单次缓冲上限（字节）。 */
    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int BUFFER_SIZE_LIMIT = 512 * 1024;

    /** userId -> (sessionId -> session)。 */
    private final Map<String, Map<String, WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();

    /** sessionId -> 最后活跃时间戳。 */
    private final Map<String, Long> lastActive = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper;

    public WebSocketSessionRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 注册连接。同一账号可以打开多个窗口，每个窗口保留独立连接；
     * 只有最后一个连接关闭时，调用方才把该用户判定为离线。
     */
    public void register(String userId, WebSocketSession session) {
        WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        Map<String, WebSocketSession> userSessions =
                sessionsByUser.computeIfAbsent(userId, k -> new ConcurrentHashMap<>());
        userSessions.put(session.getId(), decorated);
        lastActive.put(session.getId(), System.currentTimeMillis());
    }

    /** 注销连接。 */
    public void unregister(String userId, String sessionId) {
        Map<String, WebSocketSession> userSessions = sessionsByUser.get(userId);
        if (userSessions != null) {
            userSessions.remove(sessionId);
            if (userSessions.isEmpty()) {
                sessionsByUser.remove(userId);
            }
        }
        lastActive.remove(sessionId);
    }

    /** 刷新活跃时间（收到任意上行消息时调用）。 */
    public void touch(String sessionId) {
        lastActive.put(sessionId, System.currentTimeMillis());
    }

    /** 用户是否有活跃连接。 */
    public boolean isConnected(String userId) {
        Map<String, WebSocketSession> userSessions = sessionsByUser.get(userId);
        return userSessions != null && !userSessions.isEmpty();
    }

    /** 当前在线连接数（按用户去重）。 */
    public int onlineCount() {
        return sessionsByUser.size();
    }

    /** 当前在线用户编号，同一用户多个窗口只出现一次。 */
    public List<String> onlineUserIds() {
        return List.copyOf(sessionsByUser.keySet());
    }

    /** 向所有在线用户的所有窗口广播（公共大厅消息与成员名单）。 */
    public void broadcast(WsOutboundMessage payload) {
        for (String userId : onlineUserIds()) {
            send(userId, payload);
        }
    }

    /**
     * 向指定用户推送消息。
     *
     * @return true 表示至少有一个连接推送成功
     */
    public boolean send(String userId, WsOutboundMessage payload) {
        Map<String, WebSocketSession> userSessions = sessionsByUser.get(userId);
        if (userSessions == null || userSessions.isEmpty()) {
            return false;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            log.warn("WebSocket 消息序列化失败", ex);
            return false;
        }

        boolean delivered = false;
        for (WebSocketSession session : new ArrayList<>(userSessions.values())) {
            if (!session.isOpen()) {
                continue;
            }
            try {
                session.sendMessage(new TextMessage(json));
                delivered = true;
            } catch (Exception ex) {
                log.debug("WebSocket 推送失败 session={}: {}", session.getId(), ex.getMessage());
            }
        }
        return delivered;
    }

    /** 向多个用户推送同一消息。 */
    public void sendToAll(Collection<String> userIds, WsOutboundMessage payload) {
        for (String userId : userIds) {
            send(userId, payload);
        }
    }

    /** 直接向单个 session 回包（握手刚建立、尚未注册时的错误提示使用）。 */
    public void sendDirect(WebSocketSession session, WsOutboundMessage payload) {
        try {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
        } catch (Exception ex) {
            log.debug("WebSocket 直接回包失败: {}", ex.getMessage());
        }
    }

    /**
     * 清理超时空闲连接（异常断线检测）。
     *
     * @param timeoutMillis 空闲阈值
     * @return 被关闭连接对应的用户编号列表
     */
    public List<String> closeIdleSessions(long timeoutMillis) {
        long deadline = System.currentTimeMillis() - timeoutMillis;
        List<String> affectedUsers = new ArrayList<>();
        for (Map.Entry<String, Map<String, WebSocketSession>> entry : sessionsByUser.entrySet()) {
            String userId = entry.getKey();
            for (Map.Entry<String, WebSocketSession> sessionEntry : entry.getValue().entrySet()) {
                String sessionId = sessionEntry.getKey();
                Long active = lastActive.get(sessionId);
                if (active != null && active < deadline) {
                    closeQuietly(sessionEntry.getValue(), CloseStatus.SESSION_NOT_RELIABLE.withReason("IDLE_TIMEOUT"));
                    entry.getValue().remove(sessionId);
                    lastActive.remove(sessionId);
                    affectedUsers.add(userId);
                    log.info("清理空闲 WebSocket 连接: user={}, session={}", userId, sessionId);
                }
            }
            if (entry.getValue().isEmpty()) {
                sessionsByUser.remove(userId);
            }
        }
        return affectedUsers;
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        if (session == null) {
            return;
        }
        try {
            if (session.isOpen()) {
                session.close(status);
            }
        } catch (IOException ex) {
            log.debug("关闭 WebSocket 连接失败: {}", ex.getMessage());
        }
    }
}
