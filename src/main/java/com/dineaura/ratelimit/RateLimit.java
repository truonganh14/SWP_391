package com.dineaura.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Gioi han so lan goi API theo dia chi IP: toi da {@link #limit()} lan moi {@link #windowSeconds()} giay.
 * Dat tren method controller. Vi du: {@code @RateLimit(limit = 10, windowSeconds = 60)}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    int limit();

    int windowSeconds();
}
