package com.example.chat.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import org.bson.Document;
import org.slf4j.Logger;
import com.mongodb.client.result.UpdateResult;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.config.DriveProperties;
import com.example.chat.dto.DriveFilePage;
import com.example.chat.dto.DriveFileView;
import com.example.chat.dto.DriveQuotaView;
import com.example.chat.entity.User;
import com.example.chat.entity.UserFile;
import com.example.chat.repository.UserFileRepository;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.model.GridFSFile;

/** 个人微云盘服务：GridFS 存储、按用户串行上传队列、原子配额与失败补偿。 */
@Service
public class DriveService {

    private static final Logger log = LoggerFactory.getLogger(DriveService.class);

    /** 下载所需的描述符，避免在 Controller 里直接接触 GridFS 对象。 */
    public record DriveDownload(GridFSFile gridFile, String fileId, String filename, long size) {
    }

    private final UserFileRepository userFileRepository;
    private final MongoTemplate mongoTemplate;
    private final GridFsTemplate gridFsTemplate;
    private final GridFSBucket gridFSBucket;
    private final DriveProperties properties;
    private final IdGenerator idGenerator;
    private final DriveUploadQueue uploadQueue;

    public DriveService(UserFileRepository userFileRepository,
                        MongoTemplate mongoTemplate,
                        GridFsTemplate gridFsTemplate,
                        GridFSBucket gridFSBucket,
                        DriveProperties properties,
                        IdGenerator idGenerator,
                        DriveUploadQueue uploadQueue) {
        this.userFileRepository = userFileRepository;
        this.mongoTemplate = mongoTemplate;
        this.gridFsTemplate = gridFsTemplate;
        this.gridFSBucket = gridFSBucket;
        this.properties = properties;
        this.idGenerator = idGenerator;
        this.uploadQueue = uploadQueue;
    }

    /** 当前用量。 */
    public DriveQuotaView quota(String userId) {
        User user = requireUser(userId);
        long quota = user.getQuotaBytes() > 0 ? user.getQuotaBytes() : properties.getQuotaBytes();
        return DriveQuotaView.of(quota, user.getUsedBytes());
    }

    /** 我的文件列表（支持按文件名过滤，内存分页，适合个人网盘规模）。 */
    public DriveFilePage list(String userId, int page, int size, String keyword) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        List<UserFile> files = userFileRepository
                .findByOwnerIdAndStatusOrderByUploadTimeDesc(userId, UserFile.STATUS_ACTIVE);
        if (keyword != null && !keyword.isBlank()) {
            String lower = keyword.toLowerCase(Locale.ROOT);
            files = files.stream()
                    .filter(file -> file.getFilename() != null
                            && file.getFilename().toLowerCase(Locale.ROOT).contains(lower))
                    .toList();
        }
        int total = files.size();
        int from = Math.min(safePage * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<DriveFileView> items = files.subList(from, to).stream()
                .map(DriveFileView::of).toList();
        int totalPages = (int) Math.ceil(total / (double) safeSize);
        return new DriveFilePage(items, safePage, safeSize, total, totalPages);
    }

    /**
     * 上传文件：请求线程先把内容转存到临时文件，再提交到该用户的串行队列并等待结果。
     * 同一用户多文件并发上传会按顺序执行，不会出现配额竞争。
     */
    public DriveFileView upload(String userId, String username, MultipartFile multipart) {
        if (multipart == null || multipart.isEmpty()) {
            throw new BusinessException(400, "请选择要上传的文件");
        }
        String filename = safeFilename(multipart.getOriginalFilename());
        if (properties.isBlocked(filename)) {
            throw new BusinessException(400, "不允许上传该类型的文件");
        }
        String contentType = multipart.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        Path temp = null;
        try {
            temp = Files.createTempFile("chat-drive-", ".part");
            multipart.transferTo(temp.toFile());
            long size = Files.size(temp);
            if (size <= 0) {
                throw new BusinessException(400, "文件内容为空");
            }
            if (size > properties.getMaxFileSize()) {
                throw new BusinessException(413, "单文件不能超过 "
                        + DriveFileView.readableSize(properties.getMaxFileSize()));
            }

            final Path uploadTemp = temp;
            final String finalContentType = contentType;
            CompletableFuture<DriveFileView> future = uploadQueue.submit(
                    userId, () -> store(userId, username, filename, finalContentType, size, uploadTemp));
            return await(future);
        } catch (IOException ex) {
            log.warn("网盘临时文件处理失败: {}", ex.getMessage());
            throw new BusinessException(500, "接收文件失败，请稍后重试");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ex) {
                    log.debug("清理网盘临时文件失败: {}", ex.getMessage());
                }
            }
        }
    }

    /** 队列内实际执行：原子预留配额 → GridFS → 元数据；任一步失败都回滚。 */
    private DriveFileView store(String userId, String username, String filename,
                                String contentType, long size, Path temp) {
        reserveQuota(userId, size);
        String fileId = idGenerator.next("D");
        boolean committed = false;
        try {
            Document metadata = new Document("ownerId", userId).append("filename", filename);
            try (InputStream input = Files.newInputStream(temp)) {
                gridFsTemplate.store(input, fileId, contentType, metadata);
            } catch (IOException ex) {
                throw new BusinessException(500, "读取上传文件失败，请重试");
            }

            UserFile file = new UserFile();
            file.setFileId(fileId);
            file.setOwnerId(userId);
            file.setOwnerUsername(username);
            file.setFilename(filename);
            file.setStoredName(fileId);
            file.setContentType(contentType);
            file.setSize(size);
            file.setUploadTime(Instant.now());
            file.setDownloadCount(0L);
            file.setStatus(UserFile.STATUS_ACTIVE);
            UserFile saved = userFileRepository.insert(file);
            committed = true;
            return DriveFileView.of(saved);
        } catch (RuntimeException ex) {
            throw ex;
        } finally {
            if (!committed) {
                rollbackQuota(userId, size);
                try {
                    gridFsTemplate.delete(Query.query(Criteria.where("filename").is(fileId)));
                } catch (RuntimeException cleanEx) {
                    log.warn("清理 GridFS 失败 fileId={}: {}", fileId, cleanEx.getMessage());
                }
            }
        }
    }

    /** 原子预留配额；返回 null 表示空间不足。 */
    private User reserveQuota(String userId, long size) {
        User current = requireUser(userId);
        long quota = current.getQuotaBytes() > 0 ? current.getQuotaBytes() : properties.getQuotaBytes();
        if (size > quota) {
            throw new BusinessException(413, "单文件大小超过网盘总配额");
        }
        Query query = new Query(Criteria.where("id").is(userId)
                .andOperator(Criteria.where("usedBytes").lte(quota - size)));
        Update update = new Update().inc("usedBytes", size);
        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true);
        User reserved = mongoTemplate.findAndModify(query, update, options, User.class);
        if (reserved == null) {
            throw new BusinessException(413, "网盘空间不足，请先删除部分文件");
        }
        return reserved;
    }

    /** 归还配额或撤销预留。 */
    private void rollbackQuota(String userId, long size) {
        try {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("id").is(userId)),
                    new Update().inc("usedBytes", -size), User.class);
        } catch (RuntimeException ex) {
            log.error("网盘配额回滚失败 userId={} size={}: {}", userId, size, ex.getMessage());
        }
    }

    /** 下载前校验归属并取得 GridFS 文件。 */
    public DriveDownload prepareDownload(String fileId, String userId) {
        UserFile meta = userFileRepository.findByFileIdAndOwnerId(fileId, userId)
                .orElseThrow(() -> new BusinessException(404, "文件不存在或无权访问"));
        if (!UserFile.STATUS_ACTIVE.equals(meta.getStatus())) {
            throw new BusinessException(404, "文件已删除");
        }
        GridFSFile gridFile = gridFsTemplate.findOne(Query.query(Criteria.where("filename").is(fileId)));
        if (gridFile == null) {
            throw new BusinessException(404, "文件本体已丢失");
        }
        return new DriveDownload(gridFile, fileId, meta.getFilename(), meta.getSize());
    }

    /** 流式写出文件内容，并累加下载次数。 */
    public void writeDownload(DriveDownload download, OutputStream output) {
        try (InputStream input = gridFSBucket.openDownloadStream(download.gridFile().getObjectId())) {
            input.transferTo(output);
        } catch (IOException ex) {
            throw new BusinessException(500, "下载失败，请稍后重试");
        }
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("fileId").is(download.fileId())),
                new Update().inc("downloadCount", 1L), "user_files");
    }

    /** 删除文件：标记元数据、清理 GridFS、归还配额（幂等）。 */
    public void delete(String fileId, String userId) {
        UserFile meta = userFileRepository.findByFileIdAndOwnerId(fileId, userId)
                .orElseThrow(() -> new BusinessException(404, "文件不存在或无权访问"));
        UpdateResult result = mongoTemplate.updateFirst(
                Query.query(Criteria.where("fileId").is(fileId)
                        .and("ownerId").is(userId)
                        .and("status").is(UserFile.STATUS_ACTIVE)),
                new Update().set("status", UserFile.STATUS_DELETED), "user_files");
        if (result.getModifiedCount() == 0) {
            return;
        }
        try {
            gridFsTemplate.delete(Query.query(Criteria.where("filename").is(fileId)));
        } catch (RuntimeException ex) {
            log.warn("删除 GridFS 文件失败 fileId={}: {}", fileId, ex.getMessage());
        }
        rollbackQuota(userId, meta.getSize());
    }

    /** 当前用户排队中的上传任务数。 */
    public int pendingUploads(String userId) {
        return uploadQueue.pendingCount(userId);
    }

    private User requireUser(String userId) {
        User user = mongoTemplate.findById(userId, User.class);
        if (user == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }
        return user;
    }

    private DriveFileView await(CompletableFuture<DriveFileView> future) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(503, "上传被中断，请重试");
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof BusinessException business) {
                throw business;
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new BusinessException(500, "上传失败：" + cause.getMessage());
        }
    }

    /** 只保留文件名本身，去掉路径、控制字符，限制长度。 */
    private String safeFilename(String original) {
        String name = original == null || original.isBlank() ? "unnamed" : original.trim();
        name = name.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\r\\n\\t]", "_");
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }
}
