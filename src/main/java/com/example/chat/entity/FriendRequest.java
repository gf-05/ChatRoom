package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 好友申请文档，对应集合 {@code friend_requests}（设计文档 4.1.3）。
 *
 * <p>按 toUserId、status、createTime 与 fromUserId、status、createTime 建立查询索引（见附录 A）。</p>
 */
@Document(collection = "friend_requests")
public class FriendRequest {

    /** 申请编号（R 前缀）。 */
    @Id
    private String id;

    /** 申请人用户编号。 */
    private String fromUserId;

    /** 接收人用户编号。 */
    private String toUserId;

    /** 申请状态：PENDING / ACCEPTED / REJECTED。 */
    private RequestStatus status = RequestStatus.PENDING;

    /** 申请时间。 */
    private Instant createTime;

    /** 状态变更时间。 */
    private Instant updateTime;

    public FriendRequest() {
    }

    public FriendRequest(String id, String fromUserId, String toUserId) {
        this.id = id;
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
        Instant now = Instant.now();
        this.createTime = now;
        this.updateTime = now;
        this.status = RequestStatus.PENDING;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFromUserId() {
        return fromUserId;
    }

    public void setFromUserId(String fromUserId) {
        this.fromUserId = fromUserId;
    }

    public String getToUserId() {
        return toUserId;
    }

    public void setToUserId(String toUserId) {
        this.toUserId = toUserId;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public void setStatus(RequestStatus status) {
        this.status = status;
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
}
