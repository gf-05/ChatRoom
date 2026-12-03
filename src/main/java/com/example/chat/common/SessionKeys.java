package com.example.chat.common;

/**
 * 会话（HttpSession）属性键常量。
 *
 * <p>设计文档 6：HTTP 与 WebSocket 均需验证用户身份。
 * 登录成功后把用户身份写入会话，HTTP 请求由拦截器校验，WebSocket 由握手拦截器校验。</p>
 */
public final class SessionKeys {

    /** 当前登录用户编号。 */
    public static final String LOGIN_USER_ID = "LOGIN_USER_ID";

    /** 当前登录用户名。 */
    public static final String LOGIN_USERNAME = "LOGIN_USERNAME";

    /** 当前登录用户昵称。 */
    public static final String LOGIN_NICKNAME = "LOGIN_NICKNAME";

    /** 当前登录用户角色：USER / ADMIN。 */
    public static final String LOGIN_ROLE = "LOGIN_ROLE";

    private SessionKeys() {
    }
}
