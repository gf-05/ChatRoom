package com.example.chat.service;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.example.chat.dto.DriveFileView;

/**
 * 个人微云盘上传队列：同一用户的文件按提交顺序串行上传，避免多文件并发引起的配额竞争。
 *
 * <p>每个用户一个单线程线程池（懒创建、守护线程），不同用户之间仍可并行。
 * HTTP 请求会等待队列任务完成再返回，因此前端拿到的仍是同步结果。</p>
 */
@Component
public class DriveUploadQueue {

    private static final Logger log = LoggerFactory.getLogger(DriveUploadQueue.class);

    private final ConcurrentHashMap<String, ExecutorService> executors = new ConcurrentHashMap<>();

    /** 提交一个上传任务，返回的 Future 在完成时携带文件视图或异常。 */
    public CompletableFuture<DriveFileView> submit(String userId, Callable<DriveFileView> task) {
        ExecutorService executor = executors.computeIfAbsent(userId, id ->
                Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "drive-upload-" + id);
                    thread.setDaemon(true);
                    return thread;
                }));

        CompletableFuture<DriveFileView> future = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                future.complete(task.call());
            } catch (Throwable ex) {
                future.completeExceptionally(ex);
                log.debug("用户 {} 的网盘上传任务失败: {}", userId, ex.getMessage());
            }
        });
        return future;
    }

    /** 当前仍在排队（不含正在执行）的任务数，便于前端提示。 */
    public int pendingCount(String userId) {
        ExecutorService executor = executors.get(userId);
        return executor instanceof ThreadPoolExecutor pool ? pool.getQueue().size() : 0;
    }
}
