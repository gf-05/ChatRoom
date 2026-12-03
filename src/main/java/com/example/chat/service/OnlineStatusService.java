package com.example.chat.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.chat.repository.FriendshipRepository;
import com.example.chat.websocket.WebSocketSessionRegistry;
import com.example.chat.websocket.WsOutboundMessage;

/**
 * 在线状态管理模块 Service（设计文档 2.2 在线状态管理模块、4.2 Redis 键设计）。
 *
 * <p>在线状态是「带 TTL 的标记 + 心跳续期」的组合：登录或心跳都调用 markOnline 刷新过期时间，
 * TTL 到期自动视为离线，因此异常断线无需额外补偿即可被清理（设计文档 2.2）。</p>
 */
@Service
public class OnlineStatusService {

    private final ChatStateFacade chatStateFacade;
    private final WebSocketSessionRegistry sessionRegistry;
    private final FriendshipRepository friendshipRepository;

    public OnlineStatusService(ChatStateFacade chatStateFacade,
                               WebSocketSessionRegistry sessionRegistry,
                               FriendshipRepository friendshipRepository) {
        this.chatStateFacade = chatStateFacade;
        this.sessionRegistry = sessionRegistry;
        this.friendshipRepository = friendshipRepository;
    }

    /**
     * 用户登录成功或 WebSocket 建立连接时上线，并记录连接标识。
     */
    public void markOnline(String userId, String connectionId) {
        chatStateFacade.markOnline(userId);
        if (connectionId != null) {
            chatStateFacade.saveConnectionId(userId, connectionId);
        }
    }

    /**
     * 心跳续期（设计文档 4.2：设置过期时间并定期续期）。
     */
    public void heartbeat(String userId) {
        chatStateFacade.markOnline(userId);
    }

    /** 用户主动退出或连接全部断开时下线。 */
    public void markOffline(String userId) {
        chatStateFacade.markOffline(userId);
    }

    /** 是否在线；Redis 不可用时按离线处理。 */
    public boolean isOnline(String userId) {
        return chatStateFacade.isOnline(userId);
    }

    /**
     * 向好友广播在线状态变化（好友列表的在线小圆点实时刷新）。
     */
    public void notifyFriendsPresence(String userId, boolean online) {
        List<String> friendIds = friendshipRepository.findByUserIdOrderByCreateTimeDesc(userId)
                .stream()
                .map(relation -> relation.getFriendId())
                .toList();
        if (friendIds.isEmpty()) {
            return;
        }
        sessionRegistry.sendToAll(friendIds,
                WsOutboundMessage.of("PRESENCE", Map.of("userId", userId, "online", online)));
    }
}
