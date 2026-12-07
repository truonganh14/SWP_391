package com.dineaura.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Cho phep @Async (gui email khong chan request). */
@Configuration
@EnableAsync
public class AsyncConfig {
}
