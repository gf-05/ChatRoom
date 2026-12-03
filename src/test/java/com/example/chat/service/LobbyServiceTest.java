package com.example.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.chat.common.BusinessException;
import com.example.chat.common.CursorPage;
import com.example.chat.common.IdGenerator;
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

/** 公共大厅：落库与广播顺序、异常隔离、在线成员去重、游标分页。 */
@ExtendWith(MockitoExtension.class)
class LobbyServiceTest {

    @Mock
    private LobbyMessageRepository lobbyMessageRepository;
    @Mock
    private LobbyMessageQueryRepository lobbyMessageQueryRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WebSocketSessionRegistry sessionRegistry;

    private LobbyService lobbyService;

    @BeforeEach
    void setUp() {
        lobbyService = new LobbyService(lobbyMessageRepository, lobbyMessageQueryRepository,
                userRepository, sessionRegistry, new IdGenerator(), 500, 20, 50);
    }

    private User normalUser() {
        User user = new User();
        user.setId("U1");
        user.setUsername("alice");
        user.setNickname("Alice");
        user.setStatus(UserStatus.NORMAL);
        return user;
    }

    @Test
    void 大厅消息必须先落库再全员广播() {
        when(userRepository.findById("U1")).thenReturn(Optional.of(normalUser()));
        when(lobbyMessageRepository.save(any(LobbyMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        LobbyMessageView view = lobbyService.send("U1", "大家好");

        assertEquals("大家好", view.getContent());
        assertEquals("Alice", view.getSenderNickname());
        InOrder order = inOrder(lobbyMessageRepository, sessionRegistry);
        order.verify(lobbyMessageRepository).save(any(LobbyMessage.class));
        order.verify(sessionRegistry).broadcast(any(WsOutboundMessage.class));
    }

    @Test
    void 大厅消息落库失败时不能广播() {
        when(userRepository.findById("U1")).thenReturn(Optional.of(normalUser()));
        when(lobbyMessageRepository.save(any(LobbyMessage.class)))
                .thenThrow(new RuntimeException("mongo down"));

        assertThrows(BusinessException.class, () -> lobbyService.send("U1", "不应被看到"));
        verify(sessionRegistry, never()).broadcast(any());
    }

    @Test
    void 在线成员按注册表用户编号去重() {
        when(sessionRegistry.onlineUserIds()).thenReturn(List.of("U1"));
        when(userRepository.findAllById(List.of("U1"))).thenReturn(List.of(normalUser()));

        List<UserView> members = lobbyService.members();

        assertEquals(1, members.size());
        assertEquals("U1", members.get(0).getId());
        assertTrue(members.get(0).isOnline());
    }

    @Test
    void 大厅历史按时间正序返回且携带下一页游标() {
        Instant base = Instant.parse("2026-12-03T00:00:00Z");
        List<LobbyMessage> rows = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            LobbyMessage message = new LobbyMessage();
            message.setId("L" + (20 - i));
            message.setSenderId("U1");
            message.setSenderNickname("Alice");
            message.setContent("消息" + (20 - i));
            message.setSendTime(base.plusSeconds(20 - i));
            rows.add(message);
        }
        when(lobbyMessageQueryRepository.findPage(null, null, 21)).thenReturn(rows);

        CursorPage<LobbyMessageView> page = lobbyService.history(null, 20);

        assertEquals(20, page.getItems().size());
        assertTrue(page.isHasMore());
        assertTrue(page.getItems().get(0).getSendTimeMillis()
                < page.getItems().get(19).getSendTimeMillis());
        assertTrue(page.getNextCursor().startsWith(base.plusSeconds(1).toEpochMilli() + ":"));
    }
}
