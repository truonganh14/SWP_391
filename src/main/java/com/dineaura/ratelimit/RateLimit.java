package com.dineaura.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Gioi han so lan goi mot API theo dia chi IP: toi da {@link #limit()} lan trong moi {@link #windowSeconds()} giay,
 * qua gioi han tra 429 kem Retry-After. Dat tren method cua controller (dang nhap, dang ky, OTP, doi mat khau...).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    int limit();

    int windowSeconds();

    /** Ten nhom dem. De trong = ten controller + method (moi API dem rieng). */
    String name() default "";
}
