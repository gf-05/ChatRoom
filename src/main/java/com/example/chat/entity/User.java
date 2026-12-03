package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 用户文档，对应集合 {@code users}（设计文档 4.1.1）。
 *
 * <pre>
 * {
 *   _id: "U10001",
 *   username: "zhangsan",
 *   passwordHash: "$2a$10$...",
 *   nickname: "张三",
 *   avatar: "/images/default.png",
 *   signature: "你好，欢迎聊天",
 *   status: "NORMAL",
 *   createTime: ISODate("2026-12-01T10:00:00Z"),
 *   updateTime: ISODate("2026-12-01T10:00:00Z")
 * }
 * </pre>
 *
 * <p>username 建立唯一索引（见附录 A uk_users_username）；passwordHash 只保存 BCrypt 哈希（设计文档 6）。</p>
 */
@Document(collection = "users")
public class User {

    /** 用户编号，业务主键（U 前缀）。 */
    @Id
    private String id;

    /** 登录用户名，全局唯一。 */
    private String username;

    /** 密码哈希（BCrypt），禁止保存明文。 */
    private String passwordHash;

    /** 昵称，可重复。 */
    private String nickname;

    /** 头像地址。 */
    private String avatar;

    /** 个性签名。 */
    private String signature;

    /** 账号状态：NORMAL / BANNED。 */
    private UserStatus status = UserStatus.NORMAL;

    /** 角色：USER / ADMIN，用于系统管理模块权限验证。 */
    private UserRole role = UserRole.USER;

    /** 创建时间。 */
    private Instant createTime;

    /** 最后修改时间。 */
    private Instant updateTime;

    /** 个人微云盘已用空间（字节）。 */
    private long usedBytes = 0L;

    /** 个人微云盘配额（字节），默认 1GB。 */
    private long quotaBytes = 1073741824L;

    public boolean isBanned() {
        return UserStatus.BANNED == this.status;
    }

    public boolean isAdmin() {
        return UserRole.ADMIN == this.role;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }

    public long getUsedBytes() {
        return usedBytes;
    }

    public void setUsedBytes(long usedBytes) {
        this.usedBytes = usedBytes;
    }

    public long getQuotaBytes() {
        return quotaBytes;
    }

    public void setQuotaBytes(long quotaBytes) {
        this.quotaBytes = quotaBytes;
    }
}
