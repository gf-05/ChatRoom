package com.example.chat.controller;

import java.util.List;

import jakarta.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.chat.common.ApiResponse;
import com.example.chat.dto.UserView;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.OnlineStatusService;
import com.example.chat.service.UserService;

/**
 * 用户管理模块 REST 接口（设计文档 2.2 用户管理模块）。
 */
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    private final UserService userService;
    private final OnlineStatusService onlineStatusService;

    public UserApiController(UserService userService, OnlineStatusService onlineStatusService) {
        this.userService = userService;
        this.onlineStatusService = onlineStatusService;
    }

    /** 用户搜索（按用户名或昵称）。 */
    @GetMapping("/search")
    public ApiResponse<List<UserView>> search(@RequestParam("keyword") String keyword, HttpSession session) {
        return ApiResponse.ok(userService.search(CurrentUser.id(session), keyword));
    }

    /** 按唯一用户 ID 精确查找，用于公共大厅中发起好友申请。 */
    @GetMapping("/by-id/{userId}")
    public ApiResponse<UserView> findByExactId(@PathVariable("userId") String userId, HttpSession session) {
        return ApiResponse.ok(userService.findByExactId(CurrentUser.id(session), userId));
    }

    /** 当前登录用户信息。 */
    @GetMapping("/me")
    public ApiResponse<UserView> me(HttpSession session) {
        String userId = CurrentUser.id(session);
        return ApiResponse.ok(userService.toView(userService.requireUser(userId), userId));
    }

    /** 查看其他用户的公开资料。 */
    @GetMapping("/{userId}")
    public ApiResponse<UserView> detail(@PathVariable("userId") String userId, HttpSession session) {
        return ApiResponse.ok(userService.toView(userService.requireUser(userId), CurrentUser.id(session)));
    }

    /**
     * HTTP 心跳续期（WebSocket 未连接时的兜底通道，设计文档 4.2：定期续期）。
     */
    @PostMapping("/heartbeat")
    public ApiResponse<Void> heartbeat(HttpSession session) {
        onlineStatusService.heartbeat(CurrentUser.id(session));
        return ApiResponse.ok();
    }
}
