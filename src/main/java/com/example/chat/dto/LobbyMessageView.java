package com.example.chat.dto;

import java.time.Instant;

/** 公共大厅消息视图（历史查询、WebSocket 广播共用）。 */
public class LobbyMessageView {

    private String id;
    private String senderId;
    private String senderNickname;
    private String senderUsername;
    private String content;
    private long sendTimeMillis;
    private String sendTimeText;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getSenderNickname() {
        return senderNickname;
    }

    public void setSenderNickname(String senderNickname) {
        this.senderNickname = senderNickname;
    }

    public String getSenderUsername() {
        return senderUsername;
    }

    public void setSenderUsername(String senderUsername) {
        this.senderUsername = senderUsername;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public long getSendTimeMillis() {
        return sendTimeMillis;
    }

    public void setSendTimeMillis(long sendTimeMillis) {
        this.sendTimeMillis = sendTimeMillis;
    }

    public String getSendTimeText() {
        return sendTimeText;
    }

    public void setSendTimeText(String sendTimeText) {
        this.sendTimeText = sendTimeText;
    }

    public void applySendTime(Instant sendTime) {
        if (sendTime != null) {
            this.sendTimeMillis = sendTime.toEpochMilli();
        }
    }
}
