package com.example.chat.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.chat.entity.Friendship;

/**
 * friendships 集合数据访问接口（设计文档 4.1.2）。
 *
 * <p>关系双向保存，因此「某用户的好友列表」= 按 userId 查询即可。</p>
 */
public interface FriendshipRepository extends MongoRepository<Friendship, String> {

    /** 查询某用户的全部好友关系，按建立时间倒序。 */
    List<Friendship> findByUserIdOrderByCreateTimeDesc(String userId);

    /** 判断两人是否已是好友（发送消息前的好友关系校验，设计文档 6）。 */
    boolean existsByUserIdAndFriendId(String userId, String friendId);

    /** 删除单向关系；双向关系需调用两次（A→B、B→A）。 */
    long deleteByUserIdAndFriendId(String userId, String friendId);

    /** 统计某用户的好友数量。 */
    long countByUserId(String userId);
}
