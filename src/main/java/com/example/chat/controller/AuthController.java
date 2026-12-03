package com.example.chat.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.chat.common.BusinessException;
import com.example.chat.common.SessionKeys;
import com.example.chat.dto.LoginForm;
import com.example.chat.dto.RegisterForm;
import com.example.chat.entity.User;
import com.example.chat.security.CurrentUser;
import com.example.chat.security.LoginRateLimiter;
import com.example.chat.service.OnlineStatusService;
import com.example.chat.service.UserService;

/**
 * 认证控制器：注册、登录、退出（设计文档 2.2 用户管理模块、2.4 用户注册登录流程）。
 *
 * <p>登录成功后把用户身份写入 HttpSession，并把在线状态写入 Redis（设计文档 4.2）。</p>
 */
@Controller
public class AuthController {

    private final UserService userService;
    private final LoginRateLimiter loginRateLimiter;
    private final OnlineStatusService onlineStatusService;

    public AuthController(UserService userService,
                          LoginRateLimiter loginRateLimiter,
                          OnlineStatusService onlineStatusService) {
        this.userService = userService;
        this.loginRateLimiter = loginRateLimiter;
        this.onlineStatusService = onlineStatusService;
    }

    @GetMapping("/login")
    public String loginPage(HttpSession session, Model model) {
        if (CurrentUser.idOrNull(session) != null) {
            return "redirect:/";
        }
        if (!model.containsAttribute("loginForm")) {
            model.addAttribute("loginForm", new LoginForm());
        }
        return "login";
    }

    @PostMapping("/login")
    public String doLogin(@Valid @ModelAttribute("loginForm") LoginForm form,
                          BindingResult bindingResult,
                          HttpServletRequest request,
                          HttpSession session,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", bindingResult.getFieldError() == null
                    ? "请检查输入内容" : bindingResult.getFieldError().getDefaultMessage());
            return "login";
        }

        String username = form.getUsername().trim();
        String limitKey = username + "|" + clientIp(request);
        if (!loginRateLimiter.isAllowed(limitKey)) {
            // 设计文档 6：对登录接口进行频率限制
            model.addAttribute("error", "登录失败次数过多，请稍后再试");
            return "login";
        }

        try {
            User user = userService.authenticate(username, form.getPassword());
            loginRateLimiter.reset(limitKey);
            establishSession(request, user);
            return "redirect:/";
        } catch (BusinessException ex) {
            loginRateLimiter.recordFailure(limitKey);
            model.addAttribute("error", ex.getMessage());
            return "login";
        }
    }

    @GetMapping("/register")
    public String registerPage(HttpSession session, Model model) {
        if (CurrentUser.idOrNull(session) != null) {
            return "redirect:/";
        }
        if (!model.containsAttribute("registerForm")) {
            model.addAttribute("registerForm", new RegisterForm());
        }
        return "register";
    }

    @PostMapping("/register")
    public String doRegister(@Valid @ModelAttribute("registerForm") RegisterForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", bindingResult.getFieldError() == null
                    ? "请检查输入内容" : bindingResult.getFieldError().getDefaultMessage());
            return "register";
        }
        try {
            userService.register(form);
            redirectAttributes.addFlashAttribute("message", "注册成功，请使用新账号登录");
            return "redirect:/login";
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return "register";
        }
    }

    /** 退出：清除会话与在线状态（设计文档 2.2 在线状态管理模块）。 */
    @GetMapping("/logout")
    public String logout(HttpSession session) {
        String userId = CurrentUser.idOrNull(session);
        if (userId != null) {
            onlineStatusService.markOffline(userId);
        }
        session.invalidate();
        return "redirect:/login";
    }

    private void establishSession(HttpServletRequest request, User user) {
        // 防会话固定攻击：登录成功后换一个新会话
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession fresh = request.getSession(true);
        fresh.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
        fresh.setAttribute(SessionKeys.LOGIN_USERNAME, user.getUsername());
        fresh.setAttribute(SessionKeys.LOGIN_NICKNAME, user.getNickname());
        fresh.setAttribute(SessionKeys.LOGIN_ROLE, user.getRole() == null ? "USER" : user.getRole().name());
        onlineStatusService.markOnline(user.getId(), fresh.getId());
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
