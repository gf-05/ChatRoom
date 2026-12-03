package com.example.chat.security;

import jakarta.servlet.http.HttpSession;

import com.example.chat.common.BusinessException;
import com.example.chat.common.SessionKeys;
import com.example.chat.entity.UserRole;

/**
 * 当前登录用户工具类（设计文档 6：会话权限校验）。
 *
 * <p>禁止从请求参数或请求体读取用户编号，所有涉及「当前用户」的操作
 * 一律以会话中的身份为准，防止伪造发送身份等越权操作。</p>
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** 取当前登录用户编号；未登录返回 null。 */
    public static String idOrNull(HttpSession session) {
        Object value = session.getAttribute(SessionKeys.LOGIN_USER_ID);
        return value == null ? null : value.toString();
    }

    /** 取当前登录用户编号；未登录抛出业务异常。 */
    public static String id(HttpSession session) {
        String userId = idOrNull(session);
        if (userId == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }
        return userId;
    }

    /** 取当前登录用户名。 */
    public static String username(HttpSession session) {
        Object value = session.getAttribute(SessionKeys.LOGIN_USERNAME);
        return value == null ? "" : value.toString();
    }

    /** 当前用户是否为管理员。 */
    public static boolean isAdmin(HttpSession session) {
        Object value = session.getAttribute(SessionKeys.LOGIN_ROLE);
        return value != null && UserRole.ADMIN.name().equals(value.toString());
    }
}
