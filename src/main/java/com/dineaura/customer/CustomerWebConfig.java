package com.dineaura.customer;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Bat buoc token khach (GuestAuthInterceptor) cho cac API cua ban: gio, don, goi nhan vien, hoa don, thanh toan. */
@Configuration
@RequiredArgsConstructor
public class CustomerWebConfig implements WebMvcConfigurer {
    private final GuestAuthInterceptor guestAuthInterceptor;

    // Gan kiem tra guest token cho cac API cua ban
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(guestAuthInterceptor)
                .addPathPatterns("/api/customer/orders/**", "/api/customer/call-staff/**",
                        "/api/customer/call-staff", "/api/customer/payment/**",
                        "/api/customer/bill", "/api/customer/bill/**",
                        "/api/customer/cart", "/api/customer/cart/**");
    }
}
