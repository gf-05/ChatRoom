package com.example.chat.controller;

import java.util.List;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.chat.common.ApiResponse;
import com.example.chat.common.CursorPage;
import com.example.chat.dto.ConversationView;
import com.example.chat.dto.MessageSendRequest;
import com.example.chat.dto.MessageView;
import com.example.chat.entity.Conversation;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.ChatService;
import com.example.chat.service.ConversationService;
import com.example.chat.service.MessageService;

/**
 * 实时聊天与历史消息 REST 接口（设计文档 2.2 实时聊天模块 / 历史消息管理模块）。
 *
 * <p>正常聊天通过 WebSocket 进行；本控制器的发送接口是 WebSocket 不可用时的兜底通道，
 * 以及历史消息查询、已读标记等 HTTP 能力。</p>
 */
@RestController
@RequestMapping("/api")
public class MessageApiController {

    private final ConversationService conversationService;
    private final MessageService messageService;
    private final ChatService chatService;

    public MessageApiController(ConversationService conversationService,
                                MessageService messageService,
                                ChatService chatService) {
        this.conversationService = conversationService;
        this.messageService = messageService;
        this.chatService = chatService;
    }

    /** 当前用户参与的会话列表。 */
    @GetMapping("/conversations")
    public ApiResponse<List<ConversationView>> conversations(HttpSession session) {
        String userId = CurrentUser.id(session);
        List<ConversationView> views = conversationService.listByUser(userId).stream()
                .map(conversation -> conversationService.toView(conversation, userId))
                .toList();
        return ApiResponse.ok(views);
    }

    /**
     * 获取与某好友的会话；不存在时按固定顺序创建（设计文档 4.1.5：查询前先检查会话是否存在）。
     */
    @GetMapping("/conversations/with/{friendId}")
    public ApiResponse<ConversationView> conversationWith(@PathVariable("friendId") String friendId,
                                                          HttpSession session) {
        String userId = CurrentUser.id(session);
        Conversation conversation = conversationService.getOrCreate(userId, friendId);
        return ApiResponse.ok(conversationService.toView(conversation, userId));
    }

    /**
     * 历史消息游标分页。
     *
     * @param cursor 上一页返回的 nextCursor，首次查询不传
     * @param size   每页条数，默认 20（设计文档 5.2）
     */
    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<CursorPage<MessageView>> messages(@PathVariable("conversationId") String conversationId,
                                                         @RequestParam(value = "cursor", required = false) String cursor,
                                                         @RequestParam(value = "size", required = false) Integer size,
                                                         HttpSession session) {
        return ApiResponse.ok(messageService.listHistory(CurrentUser.id(session), conversationId, cursor, size));
    }

    /** 会话内关键词检索。 */
    @GetMapping("/conversations/{conversationId}/messages/search")
    public ApiResponse<List<MessageView>> searchMessages(@PathVariable("conversationId") String conversationId,
                                                         @RequestParam("keyword") String keyword,
                                                         HttpSession session) {
        return ApiResponse.ok(messageService.search(CurrentUser.id(session), conversationId, keyword));
    }

    /** 标记会话已读并清零未读计数。 */
    @PostMapping("/conversations/{conversationId}/read")
    public ApiResponse<Void> markRead(@PathVariable("conversationId") String conversationId, HttpSession session) {
        String userId = CurrentUser.id(session);
        messageService.markRead(userId, conversationId);
        chatService.notifyReadReceipt(userId, conversationId);
        return ApiResponse.ok();
    }

    /** 读取未读数（页面刷新、断线重连后校准徽标）。 */
    @GetMapping("/conversations/{conversationId}/unread")
    public ApiResponse<Long> unread(@PathVariable("conversationId") String conversationId, HttpSession session) {
        return ApiResponse.ok(messageService.countUnread(CurrentUser.id(session), conversationId));
    }

    /**
     * HTTP 兜底发送消息。发送方身份取自会话，请求体只能提供接收方与正文。
     */
    @PostMapping("/messages")
    public ApiResponse<MessageView> send(@Valid @RequestBody MessageSendRequest request, HttpSession session) {
        MessageView view = chatService.sendTextMessage(
                CurrentUser.id(session), request.getReceiverId(), request.getContent());
        return ApiResponse.ok(view);
    }
}
