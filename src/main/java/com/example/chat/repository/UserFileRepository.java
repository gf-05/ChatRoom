package com.example.chat.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.example.chat.entity.UserFile;

/** 个人微云盘文件元数据访问。 */
@Repository
public interface UserFileRepository extends MongoRepository<UserFile, String> {

    /** 当前用户的有效文件列表，按上传时间倒序。 */
    List<UserFile> findByOwnerIdAndStatusOrderByUploadTimeDesc(String ownerId, String status);

    /** 校验文件归属（下载/删除前必须调用）。 */
    Optional<UserFile> findByFileIdAndOwnerId(String fileId, String ownerId);
}
