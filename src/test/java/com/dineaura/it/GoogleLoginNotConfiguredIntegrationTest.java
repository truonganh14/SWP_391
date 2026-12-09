package com.dineaura.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Chua dien GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET: nut Google phai bao ro la chua cau hinh, khong sap. */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.google.client-id=",
        "app.auth.google.client-secret=",
        "spring.mail.host=",
        "app.mail.google.client-id="
})
@AutoConfigureMockMvc
class GoogleLoginNotConfiguredIntegrationTest {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_google_off"));
    }

    @Autowired
    MockMvc mvc;
    final ObjectMapper mapper = new ObjectMapper();

    @Test
    void configSaysDisabledWithoutAClientId() throws Exception {
        MvcResult result = mvc.perform(get("/auth/google/config")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertThat(data.path("enabled").asBoolean()).isFalse();
        assertThat(data.path("clientId").isNull()).isTrue();
    }

    @Test
    void signingInAnswers503WithAClearErrorCode() throws Exception {
        MvcResult result = mvc.perform(post("/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"abc\",\"redirectUri\":\"http://localhost:3000/api/auth/google/callback\"}"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(503);
        assertThat(mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("errorCode").asText()).isEqualTo("GOOGLE_NOT_CONFIGURED");
    }
}
