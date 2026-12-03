package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 好友关系文档，对应集合 {@code friendships}（设计文档 4.1.2）。
 *
 * <p>采用双向关系设计：A 与 B 成为好友后保存 A→B 和 B→A 两条文档。
 * 对 userId、friendId 建立复合唯一索引 uk_friendships_pair，防止重复关系。</p>
 */
@Document(collection = "friendships")
public class Friendship {

    /** 好友关系编号（F 前缀）。 */
    @Id
    private String id;

    /** 关系拥有者（当前用户）。 */
    private String userId;

    /** 好友编号。 */
    private String friendId;

    /** 建立关系时间。 */
    private Instant createTime;

    public Friendship() {
    }

    public Friendship(String id, String userId, String friendId, Instant createTime) {
        this.id = id;
        this.userId = userId;
        this.friendId = friendId;
        this.createTime = createTime;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getFriendId() {
        return friendId;
    }

    public void setFriendId(String friendId) {
        this.friendId = friendId;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }
}
