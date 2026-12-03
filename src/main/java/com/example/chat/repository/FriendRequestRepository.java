package com.example.chat.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.chat.entity.FriendRequest;
import com.example.chat.entity.RequestStatus;

/**
 * friend_requests 集合数据访问接口（设计文档 4.1.3）。
 */
public interface FriendRequestRepository extends MongoRepository<FriendRequest, String> {

    /** 我收到的待处理申请（命中 idx_requests_receiver_status_time）。 */
    List<FriendRequest> findByToUserIdAndStatusOrderByCreateTimeDesc(String toUserId, RequestStatus status);

    /** 我发出的申请（命中 idx_requests_sender_status_time）。 */
    List<FriendRequest> findByFromUserIdOrderByCreateTimeDesc(String fromUserId);

    /** 是否已存在待处理申请，避免重复发送。 */
    boolean existsByFromUserIdAndToUserIdAndStatus(String fromUserId, String toUserId, RequestStatus status);

    /** 两人之间是否已存在待处理申请（任一方向），用于双向去重。 */
    Optional<FriendRequest> findFirstByFromUserIdAndToUserIdAndStatus(
            String fromUserId, String toUserId, RequestStatus status);

    /** 待处理申请数量，用于页面徽标。 */
    long countByToUserIdAndStatus(String toUserId, RequestStatus status);
}
