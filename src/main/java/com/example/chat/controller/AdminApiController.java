package com.example.chat.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpSession;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.chat.common.ApiResponse;
import com.example.chat.dto.AdminStats;
import com.example.chat.dto.AdminUserView;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.AdminService;

/**
 * 系统管理模块 REST 接口（设计文档 2.2 系统管理模块）。
 *
 * <p>访问路径 /api/admin/** 由 {@code AdminInterceptor} 做管理员权限校验。</p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminApiController {

    private final AdminService adminService;

    public AdminApiController(AdminService adminService) {
        this.adminService = adminService;
    }

    /** 用户分页查询。 */
    @GetMapping("/users")
    public ApiResponse<Map<String, Object>> users(@RequestParam(value = "keyword", required = false) String keyword,
                                                  @RequestParam(value = "page", defaultValue = "0") int page,
                                                  @RequestParam(value = "size", defaultValue = "10") int size) {
        Page<AdminUserView> result = adminService.listUsers(keyword, page, size);
        Map<String, Object> body = new LinkedHashMap<>();
        List<AdminUserView> items = result.getContent();
        body.put("items", items);
        body.put("page", result.getNumber());
        body.put("size", result.getSize());
        body.put("totalElements", result.getTotalElements());
        body.put("totalPages", result.getTotalPages());
        return ApiResponse.ok(body);
    }

    /** 封禁用户。 */
    @PostMapping("/users/{userId}/ban")
    public ApiResponse<Void> ban(@PathVariable("userId") String userId, HttpSession session) {
        adminService.ban(CurrentUser.id(session), userId);
        return ApiResponse.ok();
    }

    /** 解封用户。 */
    @PostMapping("/users/{userId}/unban")
    public ApiResponse<Void> unban(@PathVariable("userId") String userId, HttpSession session) {
        adminService.unban(CurrentUser.id(session), userId);
        return ApiResponse.ok();
    }

    /** 基础统计与运行状态。 */
    @GetMapping("/stats")
    public ApiResponse<AdminStats> stats() {
        return ApiResponse.ok(adminService.stats());
    }
}
