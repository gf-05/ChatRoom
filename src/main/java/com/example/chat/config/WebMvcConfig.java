package com.example.chat.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.example.chat.security.AdminInterceptor;
import com.example.chat.security.AuthInterceptor;

/**
 * MVC 拦截器配置（设计文档 6 系统安全设计）。
 *
 * <p>拦截顺序：先校验登录会话，再校验管理员权限。
 * 登录/注册页与静态资源不拦截，WebSocket 握手由专门的握手拦截器负责。</p>
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final AdminInterceptor adminInterceptor;

    public WebMvcConfig(AuthInterceptor authInterceptor, AdminInterceptor adminInterceptor) {
        this.authInterceptor = authInterceptor;
        this.adminInterceptor = adminInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/login", "/register",
                        "/css/**", "/js/**", "/images/**", "/favicon.ico",
                        "/ws/**", "/error", "/error/**")
                .order(0);

        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/admin/**", "/api/admin/**")
                .order(1);
    }
}
