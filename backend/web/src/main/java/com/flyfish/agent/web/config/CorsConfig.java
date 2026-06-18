package com.flyfish.agent.web.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS跨域配置
 *
 * 
 * @since 2026-05-20
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final UserContextInterceptor userContextInterceptor;

    public CorsConfig(UserContextInterceptor userContextInterceptor) {
        this.userContextInterceptor = userContextInterceptor;
    }

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        
        // 允许所有来源（生产环境建议指定具体域名）
        config.addAllowedOriginPattern("*");
        
        // 允许所有请求头
        config.addAllowedHeader("*");
        
        // 允许所有HTTP方法
        config.addAllowedMethod("*");
        
        // 允许携带凭证
        config.setAllowCredentials(true);
        
        // 预检请求的有效期，单位为秒
        config.setMaxAge(3600L);
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        
        return new CorsFilter(source);
    }

    /**
     * 注册用户上下文拦截器：从 X-User-Id 请求头提取用户标识注入 ThreadLocal，
     * 缺失时返回 401 拦截请求。
     * <p>
     * 拦截路径限定为 /api/**，即所有后端 REST 接口均需携带 X-User-Id 请求头。
     * 前端静态资源（/index.html、/assets/** 等）不在 /api/ 下，不会被拦截。
     * <p>
     * 注意：因 context-path=/agent-flyfish，Spring MVC 拦截器路径为剥离 context-path 后的相对路径。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userContextInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/v1/config/app",
                        "/api/v1/auth/login",
                        "/api/v1/auth/register"
                );
    }
}
