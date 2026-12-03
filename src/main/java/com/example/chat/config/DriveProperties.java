package com.example.chat.config;

import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 个人微云盘业务参数（application.yml 的 chat.drive.*）。 */
@Component
@ConfigurationProperties(prefix = "chat.drive")
public class DriveProperties {

    /** 每个用户的总配额，默认 1GB。 */
    private long quotaBytes = 1073741824L;

    /** 单文件大小上限，默认 100MB。 */
    private long maxFileSize = 104857600L;

    /** 禁止上传的扩展名，逗号分隔。 */
    private String blockedExtensions = "jsp,jspx,php,exe,sh,bat,cmd,msi,jar";

    public long getQuotaBytes() {
        return quotaBytes;
    }

    public void setQuotaBytes(long quotaBytes) {
        this.quotaBytes = quotaBytes;
    }

    public long getMaxFileSize() {
        return maxFileSize;
    }

    public void setMaxFileSize(long maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    public String getBlockedExtensions() {
        return blockedExtensions;
    }

    public void setBlockedExtensions(String blockedExtensions) {
        this.blockedExtensions = blockedExtensions;
    }

    /** 判断扩展名是否被禁止。 */
    public boolean isBlocked(String filename) {
        if (filename == null || blockedExtensions == null) {
            return true;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return false;
        }
        String extension = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (String item : blockedExtensions.split(",")) {
            if (extension.equals(item.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\.", ""))) {
                return true;
            }
        }
        return false;
    }
}
