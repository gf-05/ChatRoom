package com.example.chat.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码编码器配置（设计文档 6：密码使用 BCrypt 等安全哈希算法存储，不保存明文）。
 *
 * <p>仅引入 spring-security-crypto 提供的 BCrypt 实现，不启用 Spring Security 过滤器链，
 * 会话权限校验由 {@code AuthInterceptor} 完成，保持单体项目结构简单。</p>
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
