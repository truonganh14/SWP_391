package com.dineaura.controller;

import com.dineaura.dto.response.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class RootController {
    @GetMapping("/")
    public ResponseEntity<Map<String, Object>> root() {
        return ApiResponse.ok(Map.of("name", "DineAura API", "runtime", "Spring Boot"), "DineAura API is running");
    }
}
