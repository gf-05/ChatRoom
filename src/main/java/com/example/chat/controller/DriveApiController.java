package com.example.chat.controller;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import jakarta.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.chat.common.ApiResponse;
import com.example.chat.dto.DriveFilePage;
import com.example.chat.dto.DriveFileView;
import com.example.chat.dto.DriveQuotaView;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.DriveService;
import com.example.chat.service.DriveService.DriveDownload;

import jakarta.servlet.http.HttpServletResponse;

/** 个人微云盘 REST 接口。鉴权由 AuthInterceptor 统一处理，归属校验在 Service 层完成。 */
@RestController
@RequestMapping("/api/drive")
public class DriveApiController {

    private final DriveService driveService;

    public DriveApiController(DriveService driveService) {
        this.driveService = driveService;
    }

    @GetMapping("/quota")
    public ApiResponse<DriveQuotaView> quota(HttpSession session) {
        return ApiResponse.ok(driveService.quota(CurrentUser.id(session)));
    }

    @GetMapping("/files")
    public ApiResponse<DriveFilePage> files(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "keyword", required = false) String keyword,
            HttpSession session) {
        return ApiResponse.ok(driveService.list(CurrentUser.id(session), page, size, keyword));
    }

    /** 上传；同一用户的多个文件由服务端队列串行处理。 */
    @PostMapping("/files")
    public ApiResponse<DriveFileView> upload(@RequestParam("file") MultipartFile file,
                                              HttpSession session) {
        String userId = CurrentUser.id(session);
        return ApiResponse.ok(driveService.upload(
                userId, CurrentUser.username(session), file));
    }

    /** 下载：强制 octet-stream + attachment，避免浏览器渲染 HTML/SVG 造成 XSS。 */
    @GetMapping("/files/{fileId}/download")
    public void download(@PathVariable String fileId,
                         HttpSession session,
                         HttpServletResponse response) throws IOException {
        DriveDownload download = driveService.prepareDownload(fileId, CurrentUser.id(session));
        response.setContentType("application/octet-stream");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                + URLEncoder.encode(download.filename(), StandardCharsets.UTF_8).replace("+", "%20"));
        response.setContentLengthLong(download.size());
        driveService.writeDownload(download, response.getOutputStream());
    }

    @DeleteMapping("/files/{fileId}")
    public ApiResponse<Void> delete(@PathVariable String fileId, HttpSession session) {
        driveService.delete(fileId, CurrentUser.id(session));
        return ApiResponse.ok();
    }

    /** 排队中的上传数量，前端可据此提示“正在排队”。 */
    @GetMapping("/pending")
    public ApiResponse<Map<String, Integer>> pending(HttpSession session) {
        return ApiResponse.ok(Map.of("count",
                driveService.pendingUploads(CurrentUser.id(session))));
    }
}
