package com.dineaura.dto.response;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dinh dang response giong backend Express cu:
 * { "code": 200, "success": true, "message": "...", "data": ... }
 */
public final class ApiResponse {
    private ApiResponse() {
    }

    public static ResponseEntity<Map<String, Object>> ok(Object data) {
        return of(HttpStatus.OK, "Success", data);
    }

    public static ResponseEntity<Map<String, Object>> ok(Object data, String message) {
        return of(HttpStatus.OK, message, data);
    }

    public static ResponseEntity<Map<String, Object>> created(Object data) {
        return of(HttpStatus.CREATED, "Created", data);
    }

    public static ResponseEntity<Map<String, Object>> message(String message) {
        return of(HttpStatus.OK, message, null);
    }

    public static ResponseEntity<Map<String, Object>> page(PageResult<?> page) {
        Map<String, Object> body = body(HttpStatus.OK, "Success", page.items());
        body.put("pagination", page.pagination());
        body.put("total", page.total());
        return ResponseEntity.ok(body);
    }

    public static ResponseEntity<Map<String, Object>> of(HttpStatus status, String message, Object data) {
        return ResponseEntity.status(status).body(body(status, message, data));
    }

    public static Map<String, Object> body(HttpStatus status, String message, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", status.value());
        body.put("success", status.is2xxSuccessful());
        body.put("message", message);
        body.put("data", data);
        return body;
    }

    public static Map<String, Object> error(HttpStatus status, String errorCode, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", status.value());
        body.put("success", false);
        body.put("message", message);
        body.put("errorCode", errorCode);
        return body;
    }
}
