package com.dineaura.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Che do dev: app.mail.allow-log-only=true + chua cau hinh email -> dang ky van thanh cong, OTP chi in ra log. */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false",
        "spring.mail.host=",
        "app.mail.google.client-id=",
        "app.mail.google.client-secret=",
        "app.mail.google.refresh-token=",
        "app.mail.allow-log-only=true"
})
@AutoConfigureMockMvc
class EmailLogOnlyModeIntegrationTest {
    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_mail_log_only"));
    }

    @Autowired
    MockMvc mvc;

    @Test
    void allowLogOnlyKeepsTheOldDevBehaviour() throws Exception {
        int status = mvc.perform(MockMvcRequestBuilders.post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(
                                Map.of("email", "dev.logonly@x.com", "password", "Owner1Pass1"))))
                .andReturn().getResponse().getStatus();

        assertThat(status).isEqualTo(201);
    }
}
