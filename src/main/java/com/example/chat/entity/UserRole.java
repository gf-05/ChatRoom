package com.example.chat.entity;

/**
 * 用户角色（设计文档 2.1：普通用户与系统管理员）。
 *
 * <p>设计文档 6 要求「管理员操作必须进行权限验证」，因此 users 文档在原有资料字段基础上
 * 增加 role 字段用于区分角色，默认 USER。</p>
 */
public enum UserRole {

    /** 普通用户。 */
    USER,

    /** 系统管理员。 */
    ADMIN
}
