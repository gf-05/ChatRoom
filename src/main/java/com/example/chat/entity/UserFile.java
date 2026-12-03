package com.example.chat.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 个人微云盘文件元数据，对应集合 {@code user_files}。
 *
 * <p>文件本体存放在 GridFS（bucket = chat_files），本文档只保存展示信息与归属，
 * 原始文件名不参与存储路径，避免路径穿越风险。</p>
 */
@Document(collection = "user_files")
public class UserFile {

    /** 有效状态。 */
    public static final String STATUS_ACTIVE = "ACTIVE";
    /** 已删除状态（软删除，配额已归还）。 */
    public static final String STATUS_DELETED = "DELETED";

    /** MongoDB 文档主键。 */
    @Id
    private String id;

    /** 业务文件编号，同时作为 GridFS 的 filename。 */
    private String fileId;

    /** 所属用户编号。 */
    private String ownerId;

    /** 所属用户名（冗余，便于管理端展示）。 */
    private String ownerUsername;

    /** 原始文件名，仅用于展示与下载时的 Content-Disposition。 */
    private String filename;

    /** GridFS 中实际保存的文件名，恒等于 fileId。 */
    private String storedName;

    /** 文件 MIME 类型。 */
    private String contentType;

    /** 文件大小（字节）。 */
    private long size;

    /** 上传时间。 */
    private Instant uploadTime;

    /** 下载次数。 */
    private long downloadCount;

    /** 状态：ACTIVE / DELETED。 */
    private String status = STATUS_ACTIVE;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFileId() {
        return fileId;
    }

    public void setFileId(String fileId) {
        this.fileId = fileId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public void setOwnerUsername(String ownerUsername) {
        this.ownerUsername = ownerUsername;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }

    public String getStoredName() {
        return storedName;
    }

    public void setStoredName(String storedName) {
        this.storedName = storedName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    public Instant getUploadTime() {
        return uploadTime;
    }

    public void setUploadTime(Instant uploadTime) {
        this.uploadTime = uploadTime;
    }

    public long getDownloadCount() {
        return downloadCount;
    }

    public void setDownloadCount(long downloadCount) {
        this.downloadCount = downloadCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
