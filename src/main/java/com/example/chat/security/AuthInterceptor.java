package com.example.chat.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.example.chat.common.SessionKeys;

/**
 * 登录会话校验拦截器（设计文档 6：HTTP 与 WebSocket 均需验证用户身份）。
 *
 * <p>页面请求未登录时重定向到登录页；接口请求未登录时返回 401 JSON，
 * 避免前端 fetch 拿到登录页 HTML 而无法判断失败原因。</p>
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        HttpSession session = request.getSession(false);
        Object userId = session == null ? null : session.getAttribute(SessionKeys.LOGIN_USER_ID);
        if (userId != null) {
            request.setAttribute(SessionKeys.LOGIN_USER_ID, userId.toString());
            return true;
        }

        if (isAjaxOrApi(request)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"code\":401,\"message\":\"登录状态已失效，请重新登录\",\"data\":null}");
        } else {
            response.sendRedirect(request.getContextPath() + "/login");
        }
        return false;
    }

    private boolean isAjaxOrApi(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        String requestedWith = request.getHeader("X-Requested-With");
        return uri.startsWith(request.getContextPath() + "/api/")
                || "XMLHttpRequest".equalsIgnoreCase(requestedWith)
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE));
    }
}
