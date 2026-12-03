package com.example.chat.entity;

/**
 * 好友申请状态（设计文档 4.1.3：PENDING、ACCEPTED、REJECTED）。
 */
public enum RequestStatus {

    /** 待处理。 */
    PENDING,

    /** 已同意。 */
    ACCEPTED,

    /** 已拒绝。 */
    REJECTED
}
