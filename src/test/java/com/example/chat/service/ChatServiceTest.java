package com.example.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.dto.MessageView;
import com.example.chat.entity.Conversation;
import com.example.chat.entity.Message;
import com.example.chat.entity.User;
import com.example.chat.entity.UserStatus;
import com.example.chat.repository.MessageRepository;
import com.example.chat.repository.UserRepository;
import com.example.chat.websocket.WebSocketSessionRegistry;

/**
 * 实时聊天服务测试（设计文档 2.3 可靠性要求、附录 B.5 消息处理顺序）。
 *
 * <p>重点验证两点：</p>
 * <ol>
 *   <li>正常路径必须「先写 MongoDB，再更新摘要、未读计数、推送」；</li>
 *   <li>持久化失败时必须抛错，且不更新摘要、不计未读、不推送。</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private MessageRepository messageRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FriendService friendService;
    @Mock
    private ConversationService conversationService;
    @Mock
    private MessageService messageService;
    @Mock
    private ChatStateFacade chatStateFacade;
    @Mock
    private WebSocketSessionRegistry sessionRegistry;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(messageRepository, userRepository, friendService,
                conversationService, messageService, chatStateFacade, sessionRegistry,
                new IdGenerator(), 500);
    }

    private User normalUser(String id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user-" + id);
        user.setNickname("用户" + id);
        user.setStatus(UserStatus.NORMAL);
        return user;
    }

    @Test
    void 发送成功时应先持久化再更新摘要与推送() {
        when(userRepository.findById("U2")).thenReturn(Optional.of(normalUser("U2")));
        when(friendService.areFriends("U1", "U2")).thenReturn(true);

        Conversation conversation = new Conversation();
        conversation.setId("C1");
        when(conversationService.getOrCreate("U1", "U2")).thenReturn(conversation);

        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MessageView view = new MessageView();
        view.setId("M1");
        when(messageService.toView(any(Message.class))).thenReturn(view);

        MessageView result = chatService.sendTextMessage("U1", "U2", "你好");

        assertEquals("M1", result.getId());

        InOrder order = inOrder(messageRepository, conversationService, chatStateFacade, sessionRegistry);
        order.verify(messageRepository).save(any(Message.class));
        order.verify(conversationService).updateSummary(any(Message.class));
        order.verify(chatStateFacade).increaseUnread(eq("U2"), eq("C1"));
        order.verify(sessionRegistry).send(eq("U2"), any());
    }

    @Test
    void 持久化失败时应返回失败且不推送() {
        when(userRepository.findById("U2")).thenReturn(Optional.of(normalUser("U2")));
        when(friendService.areFriends("U1", "U2")).thenReturn(true);

        Conversation conversation = new Conversation();
        conversation.setId("C1");
        when(conversationService.getOrCreate("U1", "U2")).thenReturn(conversation);

        when(messageRepository.save(any(Message.class)))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("MongoDB 已停止"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> chatService.sendTextMessage("U1", "U2", "你好"));
        assertEquals(503, ex.getCode());

        verify(conversationService, never()).updateSummary(any(Message.class));
        verify(chatStateFacade, never()).increaseUnread(anyString(), anyString());
        verify(sessionRegistry, never()).send(anyString(), any());
    }

    @Test
    void 非好友发送消息应被拒绝() {
        when(userRepository.findById("U2")).thenReturn(Optional.of(normalUser("U2")));
        when(friendService.areFriends("U1", "U2")).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> chatService.sendTextMessage("U1", "U2", "你好"));
        assertEquals(403, ex.getCode());
        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void 超长消息应被拒绝() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> chatService.sendTextMessage("U1", "U2", "长".repeat(501)));
        assertEquals(1, ex.getCode());
    }
}
