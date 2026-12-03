package com.example.chat.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.CursorPage;
import com.example.chat.common.IdGenerator;
import com.example.chat.common.TimeText;
import com.example.chat.dto.LobbyMessageView;
import com.example.chat.dto.UserView;
import com.example.chat.entity.LobbyMessage;
import com.example.chat.entity.User;
import com.example.chat.entity.UserStatus;
import com.example.chat.repository.LobbyMessageQueryRepository;
import com.example.chat.repository.LobbyMessageRepository;
import com.example.chat.repository.UserRepository;
import com.example.chat.websocket.WebSocketSessionRegistry;
import com.example.chat.websocket.WsOutboundMessage;

/**
 * 公共大厅 Service（聊天室改造核心）。
 *
 * <p>所有登录用户默认进入同一个大厅。消息顺序严格保持「校验 → 落库 → 全员广播」：
 * 只有 MongoDB 持久化成功才广播，避免数据库故障时其他用户看到实际上没有保存的消息。</p>
 *
 * <p>在线成员以 WebSocket 会话注册表为准，同一账号开多个窗口只显示一次；
 * 成员变化时向所有在线连接广播完整名单（小规模聊天室下简单且不会累积状态误差）。</p>
 */
@Service
public class LobbyService {

    private final LobbyMessageRepository lobbyMessageRepository;
    private final LobbyMessageQueryRepository lobbyMessageQueryRepository;
    private final UserRepository userRepository;
    private final WebSocketSessionRegistry sessionRegistry;
    private final IdGenerator idGenerator;

    private final int maxContentLength;
    private final int defaultPageSize;
    private final int maxPageSize;

    public LobbyService(LobbyMessageRepository lobbyMessageRepository,
                        LobbyMessageQueryRepository lobbyMessageQueryRepository,
                        UserRepository userRepository,
                        WebSocketSessionRegistry sessionRegistry,
                        IdGenerator idGenerator,
                        @Value("${chat.message.max-length:500}") int maxContentLength,
                        @Value("${chat.message.page-size:20}") int defaultPageSize,
                        @Value("${chat.message.max-page-size:50}") int maxPageSize) {
        this.lobbyMessageRepository = lobbyMessageRepository;
        this.lobbyMessageQueryRepository = lobbyMessageQueryRepository;
        this.userRepository = userRepository;
        this.sessionRegistry = sessionRegistry;
        this.idGenerator = idGenerator;
        this.maxContentLength = maxContentLength;
        this.defaultPageSize = defaultPageSize;
        this.maxPageSize = maxPageSize;
    }

    /** 发送大厅消息并广播给所有在线用户（包含发送者的全部窗口）。 */
    public LobbyMessageView send(String senderId, String rawContent) {
        String content = rawContent == null ? "" : rawContent.trim();
        if (content.isEmpty()) {
            throw new BusinessException("消息内容不能为空");
        }
        if (content.length() > maxContentLength) {
            throw new BusinessException("消息长度不能超过 " + maxContentLength + " 字");
        }

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new BusinessException(401, "登录状态已失效"));
        if (sender.getStatus() == UserStatus.BANNED) {
            throw new BusinessException(403, "账号已被封禁，无法发言");
        }

        LobbyMessage message = new LobbyMessage();
        message.setId(idGenerator.next("L"));
        message.setSenderId(sender.getId());
        message.setSenderNickname(sender.getNickname());
        message.setSenderUsername(sender.getUsername());
        message.setContent(content);
        message.setSendTime(Instant.now());

        LobbyMessage saved;
        try {
            saved = lobbyMessageRepository.save(message);
        } catch (RuntimeException ex) {
            throw new BusinessException(503, "消息保存失败，请稍后重试");
        }

        LobbyMessageView view = toView(saved);
        sessionRegistry.broadcast(WsOutboundMessage.of("LOBBY_MESSAGE", view));
        return view;
    }

    /** 查询大厅历史，返回按时间正序排列的一页。 */
    public CursorPage<LobbyMessageView> history(String cursor, Integer size) {
        int pageSize = normalize(size);
        Instant beforeTime = null;
        String beforeId = null;
        if (cursor != null && !cursor.isBlank()) {
            String[] parts = cursor.split(":", 2);
            try {
                beforeTime = Instant.ofEpochMilli(Long.parseLong(parts[0]));
                beforeId = parts[1];
            } catch (RuntimeException ex) {
                throw new BusinessException("分页游标不合法");
            }
        }

        List<LobbyMessage> rows = lobbyMessageQueryRepository.findPage(beforeTime, beforeId, pageSize + 1);
        boolean hasMore = rows.size() > pageSize;
        List<LobbyMessage> pageRows = hasMore
                ? new ArrayList<>(rows.subList(0, pageSize)) : new ArrayList<>(rows);
        if (pageRows.isEmpty()) {
            return new CursorPage<>(List.of(), null, false);
        }

        LobbyMessage oldest = pageRows.get(pageRows.size() - 1);
        String nextCursor = hasMore
                ? oldest.getSendTime().toEpochMilli() + ":" + oldest.getId() : null;
        Collections.reverse(pageRows);
        return new CursorPage<>(pageRows.stream().map(this::toView).toList(), nextCursor, hasMore);
    }

    /** 当前大厅在线成员（按用户去重，同一账号多窗口只算一人）。 */
    public List<UserView> members() {
        List<String> userIds = sessionRegistry.onlineUserIds();
        if (userIds.isEmpty()) {
            return List.of();
        }
        List<UserView> members = new ArrayList<>();
        for (User user : userRepository.findAllById(userIds)) {
            UserView view = new UserView();
            view.setId(user.getId());
            view.setUsername(user.getUsername());
            view.setNickname(user.getNickname());
            view.setAvatar(user.getAvatar());
            view.setSignature(user.getSignature());
            view.setOnline(true);
            members.add(view);
        }
        members.sort(Comparator.comparing(UserView::getNickname,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return members;
    }

    /** 成员上线或最后一个窗口离线后，广播最新名单。 */
    public void broadcastMembers() {
        sessionRegistry.broadcast(WsOutboundMessage.of("LOBBY_MEMBERS", members()));
    }

    /** 管理后台统计使用。 */
    public long countMessages() {
        return lobbyMessageQueryRepository.countAll();
    }

    private LobbyMessageView toView(LobbyMessage message) {
        LobbyMessageView view = new LobbyMessageView();
        view.setId(message.getId());
        view.setSenderId(message.getSenderId());
        view.setSenderNickname(message.getSenderNickname());
        view.setSenderUsername(message.getSenderUsername());
        view.setContent(message.getContent());
        view.applySendTime(message.getSendTime());
        view.setSendTimeText(TimeText.shortText(message.getSendTime()));
        return view;
    }

    private int normalize(Integer size) {
        if (size == null || size <= 0) {
            return defaultPageSize;
        }
        return Math.min(size, maxPageSize);
    }
}
