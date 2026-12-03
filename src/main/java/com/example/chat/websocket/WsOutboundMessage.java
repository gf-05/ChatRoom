package com.example.chat.websocket;

/**
 * WebSocket 下行消息（服务器 → 浏览器）。
 *
 * <p>类型说明：</p>
 * <ul>
 *   <li>{@code MESSAGE}：新消息，data 为 MessageView</li>
 *   <li>{@code SENT}：发送成功的回执（含服务端生成的消息编号与时间）</li>
 *   <li>{@code ERROR}：发送失败（例如 MongoDB 持久化失败，设计文档 2.3 可靠性要求）</li>
 *   <li>{@code PRESENCE}：好友上线/下线通知</li>
 *   <li>{@code PONG}：心跳响应</li>
 *   <li>{@code READ}：对方已读回执，data 为会话编号</li>
 * </ul>
 */
public class WsOutboundMessage {

    private String type;
    private String message;
    private Object data;
    private long timestamp;

    public WsOutboundMessage() {
        this.timestamp = System.currentTimeMillis();
    }

    public WsOutboundMessage(String type, Object data) {
        this.type = type;
        this.data = data;
        this.timestamp = System.currentTimeMillis();
    }

    public static WsOutboundMessage of(String type, Object data) {
        return new WsOutboundMessage(type, data);
    }

    public static WsOutboundMessage error(String message) {
        WsOutboundMessage payload = new WsOutboundMessage("ERROR", null);
        payload.setMessage(message);
        return payload;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
