package com.example.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 发送消息请求体（HTTP 兜底通道，WebSocket 通道使用同名字段）。
 *
 * <p>注意：客户端只能提供接收方与正文，消息编号和发送时间一律由服务端生成（设计文档 5.2）。</p>
 */
public class MessageSendRequest {

    @NotBlank(message = "接收方不能为空")
    private String receiverId;

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 500, message = "消息长度不能超过 500 字")
    private String content;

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
}
