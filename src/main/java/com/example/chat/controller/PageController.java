package com.example.chat.controller;

import java.util.List;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.chat.common.SessionKeys;
import com.example.chat.common.TimeText;
import com.example.chat.dto.FriendRequestView;
import com.example.chat.dto.FriendView;
import com.example.chat.dto.ProfileForm;
import com.example.chat.entity.User;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.AdminService;
import com.example.chat.service.FriendService;
import com.example.chat.service.UserService;

/**
 * 页面控制器：Thymeleaf 服务端渲染入口（设计文档 3.1 表示层）。
 *
 * <p>页面首屏数据由服务端渲染，后续增量数据（新消息、未读、在线状态）通过 REST + WebSocket 更新。</p>
 */
@Controller
public class PageController {

    private final UserService userService;
    private final FriendService friendService;
    private final AdminService adminService;

    private final int maxMessageLength;
    private final int pageSize;
    private final long heartbeatSeconds;

    public PageController(UserService userService,
                          FriendService friendService,
                          AdminService adminService,
                          @Value("${chat.message.max-length:500}") int maxMessageLength,
                          @Value("${chat.message.page-size:20}") int pageSize,
                          @Value("${chat.presence.heartbeat-seconds:25}") long heartbeatSeconds) {
        this.userService = userService;
        this.friendService = friendService;
        this.adminService = adminService;
        this.maxMessageLength = maxMessageLength;
        this.pageSize = pageSize;
        this.heartbeatSeconds = heartbeatSeconds;
    }

    /** 聊天主页面：好友列表 + 待处理申请 + 会话区域。 */
    @GetMapping("/")
    public String chatPage(HttpSession session, Model model) {
        String userId = CurrentUser.id(session);
        User user = userService.requireUser(userId);

        List<FriendView> friends = friendService.listFriends(userId);
        List<FriendRequestView> requests = friendService.listPendingRequests(userId);

        model.addAttribute("currentUser", user);
        model.addAttribute("friends", friends);
        model.addAttribute("requests", requests);
        model.addAttribute("friendCount", friends.size());
        model.addAttribute("requestCount", requests.size());
        model.addAttribute("isAdmin", CurrentUser.isAdmin(session));
        model.addAttribute("maxMessageLength", maxMessageLength);
        model.addAttribute("pageSize", pageSize);
        model.addAttribute("heartbeatSeconds", heartbeatSeconds);
        return "chat";
    }

    /** 个人资料页。 */
    @GetMapping("/profile")
    public String profilePage(HttpSession session, Model model) {
        String userId = CurrentUser.id(session);
        User user = userService.requireUser(userId);

        ProfileForm form = new ProfileForm();
        form.setNickname(user.getNickname());
        form.setSignature(user.getSignature());
        form.setAvatar(user.getAvatar());

        model.addAttribute("profileForm", form);
        model.addAttribute("currentUser", user);
        model.addAttribute("friendCount", userService.countFriends(userId));
        model.addAttribute("isAdmin", CurrentUser.isAdmin(session));
        return "profile";
    }

    /** 保存个人资料。 */
    @PostMapping("/profile")
    public String updateProfile(@Valid @ModelAttribute("profileForm") ProfileForm form,
                                BindingResult bindingResult,
                                HttpSession session,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        String userId = CurrentUser.id(session);
        if (bindingResult.hasErrors()) {
            model.addAttribute("currentUser", userService.requireUser(userId));
            model.addAttribute("friendCount", userService.countFriends(userId));
            model.addAttribute("isAdmin", CurrentUser.isAdmin(session));
            model.addAttribute("error", bindingResult.getFieldError() == null
                    ? "请检查输入内容" : bindingResult.getFieldError().getDefaultMessage());
            return "profile";
        }
        User saved = userService.updateProfile(userId, form);
        // 昵称可能变化，同步刷新会话中的展示名
        session.setAttribute(SessionKeys.LOGIN_NICKNAME, saved.getNickname());
        redirectAttributes.addFlashAttribute("message", "资料已保存");
        return "redirect:/profile";
    }

    /** 管理后台页面（设计文档 2.2 系统管理模块）。 */
    @GetMapping("/admin")
    public String adminPage(HttpSession session, Model model) {
        model.addAttribute("currentUser", userService.requireUser(CurrentUser.id(session)));
        model.addAttribute("stats", adminService.stats());
        model.addAttribute("isAdmin", true);
        return "admin";
    }
}
