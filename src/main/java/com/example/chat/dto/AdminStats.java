package com.example.chat.dto;

/**
 * 管理后台基础统计与运行状态（设计文档 2.2 系统管理模块、7.4 异常验证）。
 */
public class AdminStats {

    private long totalUsers;
    private long bannedUsers;
    private long totalMessages;
    private long totalConversations;
    private long onlineUsers;
    private String mongoStatus;
    private String redisStatus;

    public long getTotalUsers() {
        return totalUsers;
    }

    public void setTotalUsers(long totalUsers) {
        this.totalUsers = totalUsers;
    }

    public long getBannedUsers() {
        return bannedUsers;
    }

    public void setBannedUsers(long bannedUsers) {
        this.bannedUsers = bannedUsers;
    }

    public long getTotalMessages() {
        return totalMessages;
    }

    public void setTotalMessages(long totalMessages) {
        this.totalMessages = totalMessages;
    }

    public long getTotalConversations() {
        return totalConversations;
    }

    public void setTotalConversations(long totalConversations) {
        this.totalConversations = totalConversations;
    }

    public long getOnlineUsers() {
        return onlineUsers;
    }

    public void setOnlineUsers(long onlineUsers) {
        this.onlineUsers = onlineUsers;
    }

    public String getMongoStatus() {
        return mongoStatus;
    }

    public void setMongoStatus(String mongoStatus) {
        this.mongoStatus = mongoStatus;
    }

    public String getRedisStatus() {
        return redisStatus;
    }

    public void setRedisStatus(String redisStatus) {
        this.redisStatus = redisStatus;
    }
}
