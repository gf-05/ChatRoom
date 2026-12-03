package com.example.chat.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.dto.MessageView;
import com.example.chat.entity.Conversation;
import com.example.chat.entity.Message;
import com.example.chat.entity.MessageType;
import com.example.chat.entity.User;
import com.example.chat.repository.MessageRepository;
import com.example.chat.repository.UserRepository;
import com.example.chat.websocket.WebSocketSessionRegistry;
import com.example.chat.websocket.WsOutboundMessage;

/**
 * 实时聊天模块 Service（设计文档 2.2 实时聊天模块、2.4 实时聊天流程、附录 B.5 消息处理顺序）。
 *
 * <p>严格按设计文档规定的顺序处理：</p>
 * <ol>
 *   <li>校验发送方身份（由会话/WebSocket 握手提供）与好友关系；</li>
 *   <li>服务端生成消息编号与服务器时间，写入 MongoDB；</li>
 *   <li>只有持久化成功后才更新会话摘要、未读计数并 WebSocket 推送；</li>
 *   <li>持久化抛出异常时直接失败，不返回“发送成功”，也不推送。</li>
 * </ol>
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final FriendService friendService;
    private final ConversationService conversationService;
    private final MessageService messageService;
    private final ChatStateFacade chatStateFacade;
    private final WebSocketSessionRegistry sessionRegistry;
    private final IdGenerator idGenerator;
    private final int maxContentLength;

    public ChatService(MessageRepository messageRepository,
                       UserRepository userRepository,
                       FriendService friendService,
                       ConversationService conversationService,
                       MessageService messageService,
                       ChatStateFacade chatStateFacade,
                       WebSocketSessionRegistry sessionRegistry,
                       IdGenerator idGenerator,
                       @Value("${chat.message.max-length:500}") int maxContentLength) {
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.friendService = friendService;
        this.conversationService = conversationService;
        this.messageService = messageService;
        this.chatStateFacade = chatStateFacade;
        this.sessionRegistry = sessionRegistry;
        this.idGenerator = idGenerator;
        this.maxContentLength = maxContentLength;
    }

    /**
     * 发送一条文本消息。
     *
     * @param senderId   发送方（来自会话身份，不能由客户端指定）
     * @param receiverId 接收方
     * @param content    文本内容
     * @return 持久化成功后的消息视图（含服务端生成的编号与时间）
     */
    public MessageView sendTextMessage(String senderId, String receiverId, String content) {
        String text = content == null ? "" : content.trim();

        // 1. 参数与权限校验
        if (text.isEmpty()) {
            throw new BusinessException("消息内容不能为空");
        }
        if (text.length() > maxContentLength) {
            throw new BusinessException("消息长度不能超过 " + maxContentLength + " 字");
        }
        if (receiverId == null || receiverId.isBlank()) {
            throw new BusinessException("接收方不能为空");
        }
        if (senderId.equals(receiverId)) {
            throw new BusinessException("不能给自己发送消息");
        }
        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new BusinessException("接收方不存在"));
        if (receiver.isBanned()) {
            throw new BusinessException("接收方账号已被封禁");
        }
        if (!friendService.areFriends(senderId, receiverId)) {
            // 设计文档 6：发送消息前校验发送方、接收方和好友关系
            throw new BusinessException(403, "你们还不是好友，无法发送消息");
        }

        // 2. 取得会话并持久化消息（先落库）
        Conversation conversation = conversationService.getOrCreate(senderId, receiverId);

        Message message = new Message();
        message.setId(idGenerator.nextMessageId());
        message.setConversationId(conversation.getId());
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(text);
        message.setMessageType(MessageType.TEXT);
        message.setSendTime(Instant.now());
        message.setReadStatus(false);

        Message saved;
        try {
            saved = messageRepository.save(message);
        } catch (RuntimeException ex) {
            // 持久化失败：不更新摘要、不计未读、不推送，直接向上抛出
            log.error("消息持久化失败 sender={} receiver={}", senderId, receiverId, ex);
            throw new BusinessException(503, "消息保存失败，请稍后重试");
        }

        // 3. 持久化成功后才更新会话摘要、未读计数并推送
        conversationService.updateSummary(saved);
        chatStateFacade.increaseUnread(receiverId, saved.getConversationId());

        MessageView view = messageService.toView(saved);
        sessionRegistry.send(receiverId, WsOutboundMessage.of("MESSAGE", view));
        return view;
    }

    /** 对方已读回执：通知发送方该会话消息已读。 */
    public void notifyReadReceipt(String readerId, String conversationId) {
        Conversation conversation = conversationService.requireMember(conversationId, readerId);
        String peerId = conversation.otherUserId(readerId);
        if (peerId != null) {
            sessionRegistry.send(peerId, WsOutboundMessage.of("READ", conversationId));
        }
    }
}
