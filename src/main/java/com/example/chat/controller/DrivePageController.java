package com.example.chat.controller;

import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.chat.entity.User;
import com.example.chat.security.CurrentUser;
import com.example.chat.service.UserService;

/** 个人微云盘页面入口。 */
@Controller
public class DrivePageController {

    private final UserService userService;

    public DrivePageController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/drive")
    public String drivePage(HttpSession session, Model model) {
        User user = userService.requireUser(CurrentUser.id(session));
        model.addAttribute("currentUser", user);
        return "drive";
    }
}
