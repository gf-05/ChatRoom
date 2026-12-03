package com.example.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 公共大厅 HTTP 兜底发送请求（WebSocket 断开时使用）。 */
public class LobbyMessageSendRequest {

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 500, message = "消息长度不能超过 500 字")
    private String content;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
