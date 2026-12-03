package com.example.chat.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 会话文档，对应集合 {@code conversations}（设计文档 4.1.5）。
 *
 * <p>本期仅支持两人私聊。创建会话时将双方用户编号按固定顺序（字典序）存储，
 * 查询前先检查会话是否存在，避免重复创建。</p>
 */
@Document(collection = "conversations")
public class Conversation {

    /** 会话编号（C 前缀）。 */
    @Id
    private String id;

    /** 参与者用户编号，固定顺序存储。 */
    private List<String> userIds = new ArrayList<>();

    /** 最后一条消息编号。 */
    private String lastMessageId;

    /** 最后一条消息内容，用于会话列表摘要展示。 */
    private String lastMessageContent;

    /** 最后一条消息时间，用于会话列表排序。 */
    private Instant lastMessageTime;

    /** 会话创建时间。 */
    private Instant createTime;

    public boolean contains(String userId) {
        return userIds != null && userIds.contains(userId);
    }

    /** 取会话中除指定用户之外的另一个用户编号。 */
    public String otherUserId(String userId) {
        if (userIds == null) {
            return null;
        }
        return userIds.stream().filter(id -> !id.equals(userId)).findFirst().orElse(null);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public List<String> getUserIds() {
        return userIds;
    }

    public void setUserIds(List<String> userIds) {
        this.userIds = userIds;
    }

    public String getLastMessageId() {
        return lastMessageId;
    }

    public void setLastMessageId(String lastMessageId) {
        this.lastMessageId = lastMessageId;
    }

    public String getLastMessageContent() {
        return lastMessageContent;
    }

    public void setLastMessageContent(String lastMessageContent) {
        this.lastMessageContent = lastMessageContent;
    }

    public Instant getLastMessageTime() {
        return lastMessageTime;
    }

    public void setLastMessageTime(Instant lastMessageTime) {
        this.lastMessageTime = lastMessageTime;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }
}
