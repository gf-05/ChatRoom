package com.example.chat.websocket;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.example.chat.common.SessionKeys;

/**
 * WebSocket 握手鉴权（设计文档 6：HTTP 与 WebSocket 均需验证用户身份）。
 *
 * <p>握手阶段从 HttpSession 中取登录用户编号写入 WebSocketSession 属性；
 * 未登录的握手请求直接拒绝，避免匿名连接接入聊天通道。</p>
 */
@Component
public class WebSocketHandshakeInterceptor implements HandshakeInterceptor {

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        HttpServletRequest httpRequest = servletRequest.getServletRequest();
        HttpSession session = httpRequest.getSession(false);
        if (session == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        Object userId = session.getAttribute(SessionKeys.LOGIN_USER_ID);
        if (userId == null) {
            // 未登录不允许建立聊天长连接（设计文档 6）
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(SessionKeys.LOGIN_USER_ID, userId.toString());
        Object nickname = session.getAttribute(SessionKeys.LOGIN_NICKNAME);
        if (nickname != null) {
            attributes.put(SessionKeys.LOGIN_NICKNAME, nickname.toString());
        }
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }
}
