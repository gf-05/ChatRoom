package com.example.chat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 轻聊聊天室系统启动类。
 *
 * <p>设计文档 3.1：前后端不分离的单体式架构。
 * 表示层（Thymeleaf）、业务层（Controller / Service）、数据访问层（Spring Data MongoDB / Redis）
 * 全部由本应用承载。</p>
 *
 * <p>{@code @EnableScheduling} 用于在线状态的心跳超时清理（设计文档 2.2 在线状态管理模块）。</p>
 */
@EnableScheduling
@SpringBootApplication
public class ChatRoomApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatRoomApplication.class, args);
    }
}
