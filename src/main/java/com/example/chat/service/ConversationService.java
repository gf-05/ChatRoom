package com.example.chat.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.common.TimeText;
import com.example.chat.dto.ConversationView;
import com.example.chat.entity.Conversation;
import com.example.chat.entity.Message;
import com.example.chat.entity.User;
import com.example.chat.repository.ConversationRepository;
import com.example.chat.repository.UserRepository;

/**
 * 会话管理 Service（设计文档 4.1.5 conversations 集合、2.4 主要业务流程）。
 *
 * <p>本期仅支持两人私聊：创建会话时将双方用户编号按固定顺序（字典序）存储，
 * 查询前先检查会话是否存在，避免重复创建。</p>
 */
@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final IdGenerator idGenerator;
    private final ChatStateFacade chatStateFacade;

    /** 按「用户对」加锁，避免并发发送第一条消息时创建两个会话。 */
    private final Map<String, Object> pairLocks = new ConcurrentHashMap<>();

    public ConversationService(ConversationRepository conversationRepository,
                              UserRepository userRepository,
                              IdGenerator idGenerator,
                              ChatStateFacade chatStateFacade) {
        this.conversationRepository = conversationRepository;
        this.userRepository = userRepository;
        this.idGenerator = idGenerator;
        this.chatStateFacade = chatStateFacade;
    }

    /**
     * 获取或创建两人会话。
     *
     * @return 已存在的会话；不存在时按固定顺序创建新会话
     */
    public Conversation getOrCreate(String userA, String userB) {
        if (userA == null || userB == null || userA.equals(userB)) {
            throw new BusinessException("会话参与者不合法");
        }
        List<String> pair = orderPair(userA, userB);
        Conversation existing = findExisting(pair);
        if (existing != null) {
            return existing;
        }

        Object lock = pairLocks.computeIfAbsent(pair.get(0) + "|" + pair.get(1), k -> new Object());
        synchronized (lock) {
            Conversation second = findExisting(pair);
            if (second != null) {
                return second;
            }
            Conversation conversation = new Conversation();
            conversation.setId(idGenerator.nextConversationId());
            conversation.setUserIds(pair);
            conversation.setCreateTime(Instant.now());
            conversation.setLastMessageTime(Instant.now());
            conversation.setLastMessageContent("");
            return conversationRepository.save(conversation);
        }
    }

    /** 查询两人之间的会话；不存在返回 null。 */
    public Conversation findByPair(String userA, String userB) {
        return findExisting(orderPair(userA, userB));
    }

    private Conversation findExisting(List<String> pair) {
        return conversationRepository.findByUserIdsContainingAll(pair).stream()
                .filter(c -> c.getUserIds() != null && c.getUserIds().size() == 2)
                .findFirst()
                .orElse(null);
    }

    /** 按固定顺序（字典序）存储双方用户编号。 */
    private List<String> orderPair(String a, String b) {
        String[] pair = {a, b};
        Arrays.sort(pair);
        return List.of(pair[0], pair[1]);
    }

    public Conversation requireConversation(String conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new BusinessException("会话不存在"));
    }

    /**
     * 校验当前用户属于目标会话（设计文档 6：历史消息查询必须校验当前用户属于目标会话）。
     */
    public Conversation requireMember(String conversationId, String userId) {
        Conversation conversation = requireConversation(conversationId);
        if (!conversation.contains(userId)) {
            throw new BusinessException(403, "无权访问该会话");
        }
        return conversation;
    }

    /** 更新会话摘要：最后一条消息编号、内容与时间（消息持久化成功后调用）。 */
    public void updateSummary(Message message) {
        Conversation conversation = requireConversation(message.getConversationId());
        conversation.setLastMessageId(message.getId());
        conversation.setLastMessageContent(abbreviate(message.getContent()));
        conversation.setLastMessageTime(message.getSendTime());
        conversationRepository.save(conversation);
    }

    private String abbreviate(String content) {
        if (content == null) {
            return "";
        }
        return content.length() <= 60 ? content : content.substring(0, 60) + "…";
    }

    /** 某用户参与的全部会话，按最近消息时间倒序。 */
    public List<Conversation> listByUser(String userId) {
        return conversationRepository.findByUserIdsOrderByLastMessageTimeDesc(userId);
    }

    /** 组装会话视图。 */
    public ConversationView toView(Conversation conversation, String currentUserId) {
        ConversationView view = new ConversationView();
        view.setConversationId(conversation.getId());
        String peerId = conversation.otherUserId(currentUserId);
        view.setPeerId(peerId);
        User peer = peerId == null ? null : userRepository.findById(peerId).orElse(null);
        if (peer != null) {
            view.setPeerNickname(peer.getNickname());
            view.setPeerAvatar(peer.getAvatar());
            view.setPeerOnline(chatStateFacade.isOnline(peerId));
        }
        view.setLastMessageContent(conversation.getLastMessageContent());
        view.setLastMessageTimeText(TimeText.shortText(conversation.getLastMessageTime()));
        return view;
    }
}
