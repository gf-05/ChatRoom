package com.example.chat.controller;

import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.chat.common.ApiResponse;
import com.example.chat.common.BusinessException;
import com.example.chat.dto.FriendRequestView;
import com.example.chat.dto.FriendView;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.FriendService;

/**
 * 好友管理模块 REST 接口（设计文档 2.2 好友管理模块）。
 */
@RestController
@RequestMapping("/api/friends")
public class FriendApiController {

    private final FriendService friendService;

    public FriendApiController(FriendService friendService) {
        this.friendService = friendService;
    }

    /** 好友列表（含在线状态与未读数）。 */
    @GetMapping
    public ApiResponse<List<FriendView>> list(HttpSession session) {
        return ApiResponse.ok(friendService.listFriends(CurrentUser.id(session)));
    }

    /** 我收到的待处理好友申请。 */
    @GetMapping("/requests")
    public ApiResponse<List<FriendRequestView>> requests(HttpSession session) {
        return ApiResponse.ok(friendService.listPendingRequests(CurrentUser.id(session)));
    }

    /** 发送好友申请。 */
    @PostMapping("/requests")
    public ApiResponse<Void> sendRequest(@RequestBody Map<String, String> body, HttpSession session) {
        String toUserId = body.get("toUserId");
        if (toUserId == null || toUserId.isBlank()) {
            throw new BusinessException("请选择要添加的用户");
        }
        friendService.sendRequest(CurrentUser.id(session), toUserId);
        return ApiResponse.ok();
    }

    /** 接受好友申请。 */
    @PostMapping("/requests/{requestId}/accept")
    public ApiResponse<Void> accept(@PathVariable("requestId") String requestId, HttpSession session) {
        friendService.accept(CurrentUser.id(session), requestId);
        return ApiResponse.ok();
    }

    /** 拒绝好友申请。 */
    @PostMapping("/requests/{requestId}/reject")
    public ApiResponse<Void> reject(@PathVariable("requestId") String requestId, HttpSession session) {
        friendService.reject(CurrentUser.id(session), requestId);
        return ApiResponse.ok();
    }

    /** 删除好友。 */
    @DeleteMapping("/{friendId}")
    public ApiResponse<Void> delete(@PathVariable("friendId") String friendId, HttpSession session) {
        friendService.deleteFriend(CurrentUser.id(session), friendId);
        return ApiResponse.ok();
    }
}
