package com.example.chat.websocket;

/**
 * WebSocket 上行消息（浏览器 → 服务器）。
 *
 * <p>本期定义三种类型（设计文档 2.2 实时聊天模块、4.2 心跳续期）：</p>
 * <ul>
 *   <li>{@code PING}：心跳，服务端刷新在线状态 TTL 并回应 PONG</li>
 *   <li>{@code TEXT}：发送文本消息，字段 receiverId + content</li>
 *   <li>{@code READ}：把某会话标记为已读，字段 conversationId</li>
 * </ul>
 */
public class WsInboundMessage {

    private String type;
    private String receiverId;
    private String conversationId;
    private String content;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(String receiverId) {
        this.receiverId = receiverId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
