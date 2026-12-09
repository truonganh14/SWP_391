package com.dineaura.config;

import com.dineaura.plan.PlanGuardInterceptor;
import com.dineaura.ratelimit.RateLimitInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** WF1 - Dang ky middleware: gioi han so lan goi (truoc) va kiem tra goi dich vu (sau). */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {
    private final RateLimitInterceptor rateLimit;
    private final PlanGuardInterceptor planGuard;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimit);
        registry.addInterceptor(planGuard).addPathPatterns("/api/**").excludePathPatterns("/api/admin/**");
    }
}
