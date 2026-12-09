package com.dineaura.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.Map;

/** Loi nghiep vu tra ve cho client dang { message, errorCode }. */
@Getter
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;
    /** Truong bo sung dua vao body loi (vd captchaRequired) de frontend biet phai lam gi tiep. */
    private final Map<String, Object> extras = new LinkedHashMap<>();

    public ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public ApiException with(String key, Object value) {
        extras.put(key, value);
        return this;
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static ApiException unauthorized(String code, String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, code, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
