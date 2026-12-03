package com.example.chat.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.common.TimeText;
import com.example.chat.dto.FriendRequestView;
import com.example.chat.dto.FriendView;
import com.example.chat.entity.Conversation;
import com.example.chat.entity.FriendRequest;
import com.example.chat.entity.Friendship;
import com.example.chat.entity.RequestStatus;
import com.example.chat.entity.User;
import com.example.chat.repository.FriendRequestRepository;
import com.example.chat.repository.FriendshipRepository;
import com.example.chat.repository.UserRepository;

/**
 * 好友管理模块 Service（设计文档 2.2 好友管理模块、4.1.2 / 4.1.3 集合设计）。
 *
 * <p>好友关系双向保存，接受申请时同时写入 A→B 与 B→A 两条文档；
 * 复合唯一索引 uk_friendships_pair 保证关系不会重复。</p>
 */
@Service
public class FriendService {

    private static final Logger log = LoggerFactory.getLogger(FriendService.class);

    private final FriendshipRepository friendshipRepository;
    private final FriendRequestRepository friendRequestRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ConversationService conversationService;
    private final MessageService messageService;
    private final ChatStateFacade chatStateFacade;
    private final IdGenerator idGenerator;

    public FriendService(FriendshipRepository friendshipRepository,
                         FriendRequestRepository friendRequestRepository,
                         UserRepository userRepository,
                         UserService userService,
                         ConversationService conversationService,
                         MessageService messageService,
                         ChatStateFacade chatStateFacade,
                         IdGenerator idGenerator) {
        this.friendshipRepository = friendshipRepository;
        this.friendRequestRepository = friendRequestRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.conversationService = conversationService;
        this.messageService = messageService;
        this.chatStateFacade = chatStateFacade;
        this.idGenerator = idGenerator;
    }

    /**
     * 发送好友申请。校验：不能加自己、目标用户存在且未被封禁、不能重复加好友、不能重复申请。
     */
    public FriendRequest sendRequest(String fromUserId, String toUserId) {
        if (toUserId == null || toUserId.isBlank()) {
            throw new BusinessException("请选择要添加的用户");
        }
        if (fromUserId.equals(toUserId)) {
            throw new BusinessException("不能添加自己为好友");
        }
        User target = userRepository.findById(toUserId)
                .orElseThrow(() -> new BusinessException("目标用户不存在"));
        if (target.isBanned()) {
            throw new BusinessException("目标用户已被封禁");
        }
        if (friendshipRepository.existsByUserIdAndFriendId(fromUserId, toUserId)) {
            throw new BusinessException("对方已经是你的好友");
        }
        boolean duplicated = friendRequestRepository.existsByFromUserIdAndToUserIdAndStatus(
                        fromUserId, toUserId, RequestStatus.PENDING)
                || friendRequestRepository.existsByFromUserIdAndToUserIdAndStatus(
                        toUserId, fromUserId, RequestStatus.PENDING);
        if (duplicated) {
            throw new BusinessException("已存在待处理的好友申请，请等待对方处理");
        }

        FriendRequest request = new FriendRequest(idGenerator.nextFriendRequestId(), fromUserId, toUserId);
        try {
            return friendRequestRepository.save(request);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException("好友申请提交过快，请稍后重试");
        }
    }

    /**
     * 接受好友申请：只有接收人可以处理，处理后写入双向好友关系。
     */
    public void accept(String currentUserId, String requestId) {
        FriendRequest request = loadPendingRequest(currentUserId, requestId);
        request.setStatus(RequestStatus.ACCEPTED);
        request.setUpdateTime(Instant.now());
        friendRequestRepository.save(request);

        userService.createBidirectionalFriendship(request.getFromUserId(), request.getToUserId());
        conversationService.getOrCreate(request.getFromUserId(), request.getToUserId());
        log.info("好友申请已接受: {} -> {}", request.getFromUserId(), request.getToUserId());
    }

    /** 拒绝好友申请。 */
    public void reject(String currentUserId, String requestId) {
        FriendRequest request = loadPendingRequest(currentUserId, requestId);
        request.setStatus(RequestStatus.REJECTED);
        request.setUpdateTime(Instant.now());
        friendRequestRepository.save(request);
    }

    private FriendRequest loadPendingRequest(String currentUserId, String requestId) {
        FriendRequest request = friendRequestRepository.findById(requestId)
                .orElseThrow(() -> new BusinessException("好友申请不存在"));
        if (!request.getToUserId().equals(currentUserId)) {
            // 越权校验：只有接收人能处理该申请（设计文档 6）
            throw new BusinessException(403, "无权处理该好友申请");
        }
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BusinessException("该申请已处理");
        }
        return request;
    }

    /**
     * 好友列表：附带在线状态、会话摘要与未读数量，供聊天页左侧列表渲染。
     */
    public List<FriendView> listFriends(String currentUserId) {
        List<Friendship> relations = friendshipRepository.findByUserIdOrderByCreateTimeDesc(currentUserId);
        List<FriendView> views = new ArrayList<>(relations.size());
        for (Friendship relation : relations) {
            User friend = userRepository.findById(relation.getFriendId()).orElse(null);
            if (friend == null) {
                continue;
            }
            FriendView view = new FriendView();
            view.setUserId(friend.getId());
            view.setUsername(friend.getUsername());
            view.setNickname(friend.getNickname());
            view.setAvatar(friend.getAvatar());
            view.setSignature(friend.getSignature());
            view.setOnline(chatStateFacade.isOnline(friend.getId()));

            Conversation conversation = conversationService.findByPair(currentUserId, friend.getId());
            if (conversation != null) {
                view.setConversationId(conversation.getId());
                view.setLastMessageContent(conversation.getLastMessageContent());
                view.setLastMessageTimeText(TimeText.shortText(conversation.getLastMessageTime()));
                view.setUnreadCount(messageService.countUnread(currentUserId, conversation.getId()));
            }
            views.add(view);
        }
        return views;
    }

    /** 删除好友：双向关系一起删除（设计文档 2.2 好友管理模块）。 */
    public void deleteFriend(String currentUserId, String friendId) {
        friendshipRepository.deleteByUserIdAndFriendId(currentUserId, friendId);
        friendshipRepository.deleteByUserIdAndFriendId(friendId, currentUserId);
        log.info("好友关系已解除: {} <-> {}", currentUserId, friendId);
    }

    /** 我收到的待处理申请。 */
    public List<FriendRequestView> listPendingRequests(String currentUserId) {
        return friendRequestRepository
                .findByToUserIdAndStatusOrderByCreateTimeDesc(currentUserId, RequestStatus.PENDING)
                .stream()
                .map(request -> {
                    FriendRequestView view = new FriendRequestView();
                    view.setId(request.getId());
                    view.setFromUserId(request.getFromUserId());
                    view.setStatus(request.getStatus().name());
                    view.setCreateTimeText(TimeText.shortText(request.getCreateTime()));
                    userRepository.findById(request.getFromUserId()).ifPresent(from -> {
                        view.setFromUsername(from.getUsername());
                        view.setFromNickname(from.getNickname());
                        view.setFromAvatar(from.getAvatar());
                    });
                    return view;
                })
                .toList();
    }

    /** 待处理申请数量（页面徽标）。 */
    public long countPendingRequests(String currentUserId) {
        return friendRequestRepository.countByToUserIdAndStatus(currentUserId, RequestStatus.PENDING);
    }

    /** 好友关系校验（发送消息前调用，设计文档 6）。 */
    public boolean areFriends(String userId, String otherUserId) {
        return friendshipRepository.existsByUserIdAndFriendId(userId, otherUserId);
    }
}
