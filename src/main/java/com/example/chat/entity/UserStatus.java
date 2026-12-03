package com.example.chat.entity;

/**
 * 用户状态（设计文档 4.1.1：status 为 NORMAL 或 BANNED）。
 */
public enum UserStatus {

    /** 正常可用。 */
    NORMAL,

    /** 已被管理员封禁，不能登录和发送消息。 */
    BANNED
}
