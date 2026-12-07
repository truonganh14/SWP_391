package com.dineaura.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;

/** Ap dung @RateLimit theo IP truoc khi controller doc body (chan som, ke ca request sai dinh dang). */
@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {
    private final RateLimiter rateLimiter;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            RateLimit limit = method.getMethodAnnotation(RateLimit.class);
            if (limit != null) {
                String name = limit.name().isBlank()
                        ? method.getBeanType().getSimpleName() + "." + method.getMethod().getName()
                        : limit.name();
                rateLimiter.check(name + ":" + request.getRemoteAddr(), limit.limit(),
                        Duration.ofSeconds(limit.windowSeconds()));
            }
        }
        return true;
    }
}
