package com.example.chat.common;

import java.util.List;

/**
 * 游标分页结果（设计文档 2.4 / 4.1.4：历史消息使用游标分页，按 sendTime、_id 稳定排序）。
 *
 * <p>不使用 skip/limit 偏移分页，避免新消息不断写入时出现重复或漏读。</p>
 *
 * @param <T> 元素类型
 */
public class CursorPage<T> {

    /** 当前页数据。 */
    private final List<T> items;

    /** 下一页游标；为 null 表示没有更多数据。 */
    private final String nextCursor;

    /** 是否还有下一页。 */
    private final boolean hasMore;

    public CursorPage(List<T> items, String nextCursor, boolean hasMore) {
        this.items = items;
        this.nextCursor = nextCursor;
        this.hasMore = hasMore;
    }

    public List<T> getItems() {
        return items;
    }

    public String getNextCursor() {
        return nextCursor;
    }

    public boolean isHasMore() {
        return hasMore;
    }
}
