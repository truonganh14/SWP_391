package com.dineaura.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void returnsServiceUnavailableWithoutLeakingDriverDetails() {
        var response = handler.handleMongoUnavailable(new DataAccessResourceFailureException("private details"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody())
                .containsEntry("success", false)
                .containsEntry("code", 503)
                .containsEntry("errorCode", "DATABASE_UNAVAILABLE")
                .containsEntry("message", "Database is unavailable")
                .containsEntry("data", null)
                .doesNotContainValue("private details");
    }
}
