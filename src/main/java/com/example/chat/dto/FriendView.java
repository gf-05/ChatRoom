package com.example.chat.dto;

/**
 * 好友列表项视图（设计文档 2.2 好友管理模块 + 在线状态、未读数）。
 *
 * <p>同时携带会话摘要与未读数，用于左侧好友/会话列表一次渲染。</p>
 */
public class FriendView {

    private String userId;
    private String username;
    private String nickname;
    private String avatar;
    private String signature;
    private boolean online;
    /** 会话编号，首次打开会话时为 null，由后端按需创建。 */
    private String conversationId;
    private String lastMessageContent;
    private String lastMessageTimeText;
    private long unreadCount;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getLastMessageContent() {
        return lastMessageContent;
    }

    public void setLastMessageContent(String lastMessageContent) {
        this.lastMessageContent = lastMessageContent;
    }

    public String getLastMessageTimeText() {
        return lastMessageTimeText;
    }

    public void setLastMessageTimeText(String lastMessageTimeText) {
        this.lastMessageTimeText = lastMessageTimeText;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }
}
