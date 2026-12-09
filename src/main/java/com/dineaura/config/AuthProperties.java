package com.dineaura.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Tham so bao mat tai khoan (prefix "app.auth"). Moi gia tri co mac dinh hop ly, doi bang bien moi truong
 * khi can, vd APP_AUTH_LOCKOUT_MAX_FAILED_ATTEMPTS=3, APP_AUTH_OTP_TTL=5m.
 */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(@DefaultValue Otp otp, @DefaultValue Lockout lockout, @DefaultValue RateLimit rateLimit,
                             @DefaultValue Captcha captcha) {

    /** Ma OTP xac thuc email / dat lai mat khau. */
    public record Otp(
            @DefaultValue("10m") Duration ttl,
            /** Khoang cach toi thieu giua 2 lan gui OTP cho cung mot email. */
            @DefaultValue("60s") Duration resendCooldown,
            /** Nhap sai qua so lan nay thi OTP bi huy, phai xin ma moi. */
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("5") int maxSendsPerHour) {
    }

    /**
     * Khoa tam tai khoan khi nhap sai mat khau nhieu lan. Mac dinh 10 lan: sau {@link Captcha#afterFailedAttempts()}
     * lan sai dau tien nguoi dung phai nhap captcha, khoa tam la lop chan cuoi cung neu van tiep tuc sai.
     */
    public record Lockout(@DefaultValue("10") int maxFailedAttempts, @DefaultValue("15m") Duration duration) {
    }

    /** Captcha bat buoc khi dang nhap sai mat khau lien tiep qua so lan cho phep. */
    public record Captcha(
            @DefaultValue("true") boolean enabled,
            /** Sai tu so lan nay tro len thi lan dang nhap ke tiep bat buoc kem captcha. */
            @DefaultValue("5") int afterFailedAttempts,
            /** Thoi gian song cua mot captcha (dung duoc dung mot lan). */
            @DefaultValue("5m") Duration ttl) {
    }

    /** Gioi han so lan goi API nhay cam (theo IP). Tat (false) chi nen dung khi test. */
    public record RateLimit(@DefaultValue("true") boolean enabled) {
    }
}
