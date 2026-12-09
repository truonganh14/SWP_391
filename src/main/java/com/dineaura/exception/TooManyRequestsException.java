package com.dineaura.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** 429: gioi han so lan goi / khoa tam. Response co header Retry-After va field retryAfterSeconds. */
@Getter
public class TooManyRequestsException extends ApiException {
    private final long retryAfterSeconds;

    public TooManyRequestsException(String errorCode, String message, long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, errorCode, message);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }
}
