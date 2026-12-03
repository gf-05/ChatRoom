package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 公共大厅消息，对应集合 {@code lobby_messages}（聊天室改造新增）。
 *
 * <p>所有登录用户共用同一个公共大厅，因此不再保存 conversationId / receiverId。
 * 发送者昵称与用户名作为快照写入，避免每次广播或翻历史时逐条回查 users。</p>
 */
@Document(collection = "lobby_messages")
public class LobbyMessage {

    /** 大厅消息编号（L 前缀），由服务端生成。 */
    @Id
    private String id;

    /** 发送方用户编号。 */
    private String senderId;

    /** 发送方昵称快照。 */
    private String senderNickname;

    /** 发送方用户名快照。 */
    private String senderUsername;

    /** 消息正文。 */
    private String content;

    /** 服务器接收时间，客户端时间一律忽略。 */
    private Instant sendTime;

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

    public Instant getSendTime() {
        return sendTime;
    }

    public void setSendTime(Instant sendTime) {
        this.sendTime = sendTime;
    }
}
