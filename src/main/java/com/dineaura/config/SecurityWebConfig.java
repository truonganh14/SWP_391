package com.dineaura.config;

import com.dineaura.ratelimit.RateLimitInterceptor;
import com.dineaura.security.PlanGuardInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Dang ky cac interceptor bao ve API. Thu tu: rate limit (chan som, ke ca request chua dang nhap)
 * truoc, kiem tra goi dich vu sau. Interceptor cua khach (GuestAuthInterceptor) dang ky rieng
 * trong CustomerWebConfig va chi ap dung cho /api/customer/**.
 */
@Configuration
@RequiredArgsConstructor
public class SecurityWebConfig implements WebMvcConfigurer {
    private final RateLimitInterceptor rateLimitInterceptor;
    private final PlanGuardInterceptor planGuardInterceptor;

    /**
     * Frontend (viet theo backend Express cu) goi duong dan co dau "/" o cuoi, vd POST /api/restaurants/.
     * Spring 6 mac dinh KHONG coi "/api/restaurants/" la "/api/restaurants" nen bat lai de khong bi 404.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.setUseTrailingSlashMatch(true);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor).addPathPatterns("/**").order(0);
        registry.addInterceptor(planGuardInterceptor).addPathPatterns("/api/**").order(1);
    }
}
