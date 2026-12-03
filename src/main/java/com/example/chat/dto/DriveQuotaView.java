package com.example.chat.dto;

/** 网盘用量概览。 */
public record DriveQuotaView(
        long quotaBytes,
        long usedBytes,
        long availableBytes,
        String quotaText,
        String usedText,
        int percent) {

    public static DriveQuotaView of(long quotaBytes, long usedBytes) {
        long safeUsed = Math.max(0, usedBytes);
        long available = Math.max(0, quotaBytes - safeUsed);
        int percent = quotaBytes <= 0 ? 0
                : (int) Math.min(100, Math.round(safeUsed * 100.0 / quotaBytes));
        return new DriveQuotaView(quotaBytes, safeUsed, available,
                DriveFileView.readableSize(quotaBytes),
                DriveFileView.readableSize(safeUsed),
                percent);
    }
}
