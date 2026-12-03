package com.example.chat.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.CursorPage;
import com.example.chat.common.TimeText;
import com.example.chat.dto.MessageView;
import com.example.chat.entity.Message;
import com.example.chat.repository.MessageQueryRepository;

/**
 * 历史消息管理模块 Service（设计文档 2.2 历史消息管理模块、2.4 历史消息查询、5.2 分页）。
 *
 * <p>查询前必须校验当前用户属于目标会话；分页使用游标而非 skip 偏移，
 * 排序字段与索引 idx_messages_conversation_time_id 完全一致。</p>
 */
@Service
public class MessageService {

    private final MessageQueryRepository messageQueryRepository;
    private final ConversationService conversationService;
    private final ChatStateFacade chatStateFacade;

    /** 默认分页大小（设计文档 5.2：建议每页 20 条）。 */
    private final int defaultPageSize;
    private final int maxPageSize;

    public MessageService(MessageQueryRepository messageQueryRepository,
                          ConversationService conversationService,
                          ChatStateFacade chatStateFacade,
                          @Value("${chat.message.page-size:20}") int defaultPageSize,
                          @Value("${chat.message.max-page-size:50}") int maxPageSize) {
        this.messageQueryRepository = messageQueryRepository;
        this.conversationService = conversationService;
        this.chatStateFacade = chatStateFacade;
        this.defaultPageSize = defaultPageSize;
        this.maxPageSize = maxPageSize;
    }

    /**
     * 按会话查询一页历史消息。
     *
     * @param userId         当前登录用户
     * @param conversationId 会话编号
     * @param cursor         上一页返回的游标，首次查询传 null
     * @param size           期望条数，null 时使用默认值 20
     * @return 按时间正序（旧→新）排列的消息页
     */
    public CursorPage<MessageView> listHistory(String userId, String conversationId, String cursor, Integer size) {
        conversationService.requireMember(conversationId, userId);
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

        List<Message> rows = messageQueryRepository.findPage(conversationId, beforeTime, beforeId, pageSize + 1);
        boolean hasMore = rows.size() > pageSize;
        List<Message> pageRows = hasMore ? new ArrayList<>(rows.subList(0, pageSize)) : new ArrayList<>(rows);
        if (pageRows.isEmpty()) {
            return new CursorPage<>(List.of(), null, false);
        }

        // 游标取本页最旧的一条，下一页从更早的位置继续查
        Message oldest = pageRows.get(pageRows.size() - 1);
        String nextCursor = hasMore ? cursorOf(oldest) : null;

        // 数据库按时间倒序返回，前端按正序渲染
        Collections.reverse(pageRows);
        List<MessageView> items = pageRows.stream().map(this::toView).toList();
        return new CursorPage<>(items, nextCursor, hasMore);
    }

    /**
     * 会话内文本关键词检索（设计文档 2.2：支持基础文本关键词查询）。
     * 同样先做会话归属校验，防止越权搜索他人聊天内容。
     */
    public List<MessageView> search(String userId, String conversationId, String keyword) {
        conversationService.requireMember(conversationId, userId);
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException("请输入搜索关键词");
        }
        List<Message> rows = messageQueryRepository.searchByKeyword(conversationId, keyword.trim(), maxPageSize);
        List<Message> ordered = new ArrayList<>(rows);
        Collections.reverse(ordered);
        return ordered.stream().map(this::toView).toList();
    }

    /**
     * 把会话中发给当前用户的消息标记为已读，并清零 Redis 未读计数。
     *
     * @return 本次更新的消息条数
     */
    public long markRead(String userId, String conversationId) {
        conversationService.requireMember(conversationId, userId);
        long updated = messageQueryRepository.markRead(userId, conversationId);
        chatStateFacade.clearUnread(userId, conversationId);
        return updated;
    }

    /**
     * 读取未读数。Redis 未读计数只是缓存，为 0 时以 MongoDB 为准重算并回填
     * （设计文档 4.2：未读计数可从 MongoDB 重算）。
     */
    public long countUnread(String userId, String conversationId) {
        long cached = chatStateFacade.getUnread(userId, conversationId);
        if (cached > 0) {
            return cached;
        }
        long actual = messageQueryRepository.countUnread(userId, conversationId);
        if (actual > 0) {
            chatStateFacade.resetUnread(userId, conversationId, actual);
        }
        return actual;
    }

    /** 消息实体转为视图对象。 */
    public MessageView toView(Message message) {
        MessageView view = new MessageView();
        view.setId(message.getId());
        view.setConversationId(message.getConversationId());
        view.setSenderId(message.getSenderId());
        view.setReceiverId(message.getReceiverId());
        view.setContent(message.getContent());
        view.setMessageType(message.getMessageType() == null ? "TEXT" : message.getMessageType().name());
        view.setReadStatus(message.isReadStatus());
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

    private String cursorOf(Message message) {
        return message.getSendTime().toEpochMilli() + ":" + message.getId();
    }
}
