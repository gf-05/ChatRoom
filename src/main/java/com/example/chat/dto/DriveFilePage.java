package com.example.chat.dto;

import java.util.List;

/** 网盘文件分页结果。 */
public record DriveFilePage(
        List<DriveFileView> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
