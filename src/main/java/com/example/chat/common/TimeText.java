package com.example.chat.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 时间展示格式化工具。服务器统一使用 Instant（UTC）存储，展示时转换为服务器默认时区。
 */
public final class TimeText {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private TimeText() {
    }

    /** 列表摘要时间：今天显示 HH:mm，其余显示 MM-dd HH:mm。 */
    public static String shortText(Instant instant) {
        if (instant == null) {
            return "";
        }
        LocalDate date = instant.atZone(ZoneId.systemDefault()).toLocalDate();
        return date.equals(LocalDate.now()) ? TIME.format(instant) : DATE_TIME.format(instant);
    }

    /** 完整时间：yyyy-MM-dd HH:mm:ss。 */
    public static String fullText(Instant instant) {
        return instant == null ? "" : FULL.format(instant);
    }
}
