package com.example.chat.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 管理员权限校验拦截器（设计文档 2.1 系统角色分析、6 管理员操作必须进行权限验证）。
 *
 * <p>只拦截 /admin/** 与 /api/admin/**，普通用户访问时：
 * 接口返回 403 JSON，页面返回 403 错误页。</p>
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null && CurrentUser.isAdmin(session)) {
            return true;
        }

        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"code\":403,\"message\":\"需要管理员权限\",\"data\":null}");
        } else {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "需要管理员权限");
        }
        return false;
    }
}
