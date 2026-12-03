package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 聊天消息文档，对应集合 {@code messages}（设计文档 4.1.4）。
 *
 * <p>每条消息独立保存为一条文档，避免单个会话文档无限增长；
 * 按 conversationId、sendTime、_id 建立复合索引，用于稳定排序和游标分页。</p>
 */
@Document(collection = "messages")
public class Message {

    /** 消息编号（M 前缀），由服务端生成，全局唯一。 */
    @Id
    private String id;

    /** 所属会话编号。 */
    private String conversationId;

    /** 发送方用户编号。 */
    private String senderId;

    /** 接收方用户编号。 */
    private String receiverId;

    /** 消息正文（本期仅文本）。 */
    private String content;

    /** 消息类型，本期固定 TEXT。 */
    private MessageType messageType = MessageType.TEXT;

    /** 服务器时间，客户端时间一律忽略。 */
    private Instant sendTime;

    /** 接收方是否已读。 */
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

    public MessageType getMessageType() {
        return messageType;
    }

    public void setMessageType(MessageType messageType) {
        this.messageType = messageType;
    }

    public Instant getSendTime() {
        return sendTime;
    }

    public void setSendTime(Instant sendTime) {
        this.sendTime = sendTime;
    }

    public boolean isReadStatus() {
        return readStatus;
    }

    public void setReadStatus(boolean readStatus) {
        this.readStatus = readStatus;
    }
}
