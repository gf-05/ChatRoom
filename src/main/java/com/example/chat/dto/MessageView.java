package com.example.chat.dto;

import java.time.Instant;

/**
 * 消息视图（前端渲染与 WebSocket 推送共用）。
 */
public class MessageView {

    private String id;
    private String conversationId;
    private String senderId;
    private String receiverId;
    private String content;
    private String messageType;
    /** 服务器时间，毫秒时间戳，便于前端排序与比较。 */
    private long sendTimeMillis;
    /** 服务器时间，展示用文本。 */
    private String sendTimeText;
    private boolean readStatus;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(String receiverId) {
        this.receiverId = receiverId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getMessageType() {
        return messageType;
    }

    public void setMessageType(String messageType) {
        this.messageType = messageType;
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

    public boolean isReadStatus() {
        return readStatus;
    }

    public void setReadStatus(boolean readStatus) {
        this.readStatus = readStatus;
    }

    /** 便捷方法：把实体时间转毫秒时间戳。 */
    public void applySendTime(Instant sendTime) {
        if (sendTime != null) {
            this.sendTimeMillis = sendTime.toEpochMilli();
        }
    }
}
