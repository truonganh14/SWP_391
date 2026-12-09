package com.dineaura.config;

import com.dineaura.security.GuestAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class CustomerWebConfig implements WebMvcConfigurer {
    private final GuestAuthInterceptor guestAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(guestAuthInterceptor)
                .addPathPatterns("/api/customer/orders/**", "/api/customer/call-staff/**",
                        "/api/customer/call-staff", "/api/customer/payment/**",
                        "/api/customer/bill", "/api/customer/bill/**",
                        "/api/customer/cart", "/api/customer/cart/**");
    }
}
