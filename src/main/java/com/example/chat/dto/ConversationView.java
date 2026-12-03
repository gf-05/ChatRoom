package com.example.chat.dto;

/**
 * 会话视图（设计文档 2.2 实时聊天模块、4.1.5 conversations 集合）。
 */
public class ConversationView {

    private String conversationId;
    /** 会话对方用户编号（本期仅两人私聊）。 */
    private String peerId;
    private String peerNickname;
    private String peerAvatar;
    private boolean peerOnline;
    private String lastMessageContent;
    private String lastMessageTimeText;

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getPeerId() {
        return peerId;
    }

    public void setPeerId(String peerId) {
        this.peerId = peerId;
    }

    public String getPeerNickname() {
        return peerNickname;
    }

    public void setPeerNickname(String peerNickname) {
        this.peerNickname = peerNickname;
    }

    public String getPeerAvatar() {
        return peerAvatar;
    }

    public void setPeerAvatar(String peerAvatar) {
        this.peerAvatar = peerAvatar;
    }

    public boolean isPeerOnline() {
        return peerOnline;
    }

    public void setPeerOnline(boolean peerOnline) {
        this.peerOnline = peerOnline;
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
}
