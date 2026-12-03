package com.example.chat.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.example.chat.common.BusinessException;
import com.example.chat.common.SessionKeys;
import com.example.chat.dto.MessageView;
import com.example.chat.service.ChatService;
import com.example.chat.service.LobbyService;
import com.example.chat.service.MessageService;
import com.example.chat.service.OnlineStatusService;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 聊天 WebSocket 处理器（设计文档 2.2 实时聊天模块）。
 *
 * <p>连接建立后：注册会话 → 写入 Redis 在线状态 → 向好友广播上线。
 * 连接关闭后：注销会话 → 若无其他连接则下线并广播。</p>
 *
 * <p>上行协议为 JSON：{@code {"type":"PING"}}、{@code {"type":"TEXT","receiverId":"U1","content":"hi"}}、
 * {@code {"type":"READ","conversationId":"C1"}}。</p>
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);

    private final ObjectMapper objectMapper;
    private final WebSocketSessionRegistry sessionRegistry;
    private final ChatService chatService;
    private final LobbyService lobbyService;
    private final MessageService messageService;
    private final OnlineStatusService onlineStatusService;

    public ChatWebSocketHandler(ObjectMapper objectMapper,
                                WebSocketSessionRegistry sessionRegistry,
                                ChatService chatService,
                                LobbyService lobbyService,
                                MessageService messageService,
                                OnlineStatusService onlineStatusService) {
        this.objectMapper = objectMapper;
        this.sessionRegistry = sessionRegistry;
        this.chatService = chatService;
        this.lobbyService = lobbyService;
        this.messageService = messageService;
        this.onlineStatusService = onlineStatusService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String userId = userIdOf(session);
        if (userId == null) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("UNAUTHORIZED"));
            return;
        }
        sessionRegistry.register(userId, session);
        onlineStatusService.markOnline(userId, session.getId());
        onlineStatusService.notifyFriendsPresence(userId, true);
        // 新窗口加入公共大厅，向所有在线连接同步去重后的成员名单
        lobbyService.broadcastMembers();
        log.info("WebSocket 已连接: user={}, session={}", userId, session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String userId = userIdOf(session);
        if (userId == null) {
            return;
        }
        sessionRegistry.touch(session.getId());

        WsInboundMessage inbound;
        try {
            inbound = objectMapper.readValue(message.getPayload(), WsInboundMessage.class);
        } catch (Exception ex) {
            sessionRegistry.sendDirect(session, WsOutboundMessage.error("消息格式不正确"));
            return;
        }

        String type = inbound.getType() == null ? "" : inbound.getType().toUpperCase();
        try {
            switch (type) {
                case "PING" -> {
                    // 心跳续期（设计文档 4.2）
                    onlineStatusService.heartbeat(userId);
                    sessionRegistry.sendDirect(session, WsOutboundMessage.of("PONG", null));
                }
                case "TEXT" -> {
                    MessageView view = chatService.sendTextMessage(
                            userId, inbound.getReceiverId(), inbound.getContent());
                    sessionRegistry.sendDirect(session, WsOutboundMessage.of("SENT", view));
                }
                case "LOBBY_TEXT" -> {
                    // 发送者的所有窗口与其他在线用户都会收到 LOBBY_MESSAGE 广播，无需单独 SENT 回执
                    lobbyService.send(userId, inbound.getContent());
                }
                case "READ" -> {
                    messageService.markRead(userId, inbound.getConversationId());
                    chatService.notifyReadReceipt(userId, inbound.getConversationId());
                    sessionRegistry.sendDirect(session,
                            WsOutboundMessage.of("READ_DONE", inbound.getConversationId()));
                }
                default -> sessionRegistry.sendDirect(session,
                        WsOutboundMessage.error("不支持的消息类型: " + type));
            }
        } catch (BusinessException ex) {
            sessionRegistry.sendDirect(session, WsOutboundMessage.error(ex.getMessage()));
        } catch (Exception ex) {
            log.error("处理 WebSocket 消息失败 user={}", userId, ex);
            sessionRegistry.sendDirect(session, WsOutboundMessage.error("服务器处理失败，请稍后重试"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String userId = userIdOf(session);
        if (userId == null) {
            return;
        }
        sessionRegistry.unregister(userId, session.getId());
        if (!sessionRegistry.isConnected(userId)) {
            // 多窗口场景：只有最后一个窗口关闭才下线
            onlineStatusService.markOffline(userId);
            onlineStatusService.notifyFriendsPresence(userId, false);
            lobbyService.broadcastMembers();
        }
        log.info("WebSocket 已断开: user={}, status={}", userId, status);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("WebSocket 传输异常: session={}, {}", session.getId(), exception.getMessage());
    }

    private String userIdOf(WebSocketSession session) {
        Object value = session.getAttributes().get(SessionKeys.LOGIN_USER_ID);
        return value == null ? null : value.toString();
    }
}
