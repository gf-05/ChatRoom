package com.example.chat.dto;

import com.example.chat.common.TimeText;
import com.example.chat.entity.UserFile;

/** 网盘文件列表项。 */
public record DriveFileView(
        String fileId,
        String filename,
        long size,
        String sizeText,
        String contentType,
        String uploadTimeText,
        long downloadCount) {

    public static DriveFileView of(UserFile file) {
        return new DriveFileView(
                file.getFileId(),
                file.getFilename(),
                file.getSize(),
                readableSize(file.getSize()),
                file.getContentType(),
                TimeText.shortText(file.getUploadTime()),
                file.getDownloadCount());
    }

    /** 字节数转人类可读文本。 */
    public static String readableSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024));
        }
        return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }
}
