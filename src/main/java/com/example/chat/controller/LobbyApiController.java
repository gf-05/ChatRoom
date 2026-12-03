package com.example.chat.controller;

import java.util.List;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.chat.common.ApiResponse;
import com.example.chat.common.CursorPage;
import com.example.chat.dto.LobbyMessageSendRequest;
import com.example.chat.dto.LobbyMessageView;
import com.example.chat.dto.UserView;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.LobbyService;

/** 公共大厅 REST 接口：历史、在线成员与 WebSocket 断开时的 HTTP 兜底发送。 */
@RestController
@RequestMapping("/api/lobby")
public class LobbyApiController {

    private final LobbyService lobbyService;

    public LobbyApiController(LobbyService lobbyService) {
        this.lobbyService = lobbyService;
    }

    /** 大厅历史消息（游标分页，默认 20 条）。 */
    @GetMapping("/messages")
    public ApiResponse<CursorPage<LobbyMessageView>> messages(
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.ok(lobbyService.history(cursor, size));
    }

    /** 当前大厅在线成员。 */
    @GetMapping("/members")
    public ApiResponse<List<UserView>> members() {
        return ApiResponse.ok(lobbyService.members());
    }

    /** HTTP 兜底发送；正常实时链路使用 WebSocket 的 LOBBY_TEXT。 */
    @PostMapping("/messages")
    public ApiResponse<LobbyMessageView> send(@Valid @RequestBody LobbyMessageSendRequest request,
                                              HttpSession session) {
        return ApiResponse.ok(lobbyService.send(CurrentUser.id(session), request.getContent()));
    }
}
