package com.dineaura.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EmailService THAT (khong mock) khi chua cau hinh Gmail API lan SMTP: dang ky phai bao EMAIL_NOT_CONFIGURED thay vi
 * tra 201 ("da gui ma") trong khi thuc ra khong co email nao di. Chi khi dat app.mail.allow-log-only=true (dev) moi
 * chay nhu cu va chi in OTP ra log - xem EmailLogOnlyModeIntegrationTest.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "app.auth.rate-limit.enabled=false",
        "spring.mail.host=",
        "app.mail.google.client-id=",
        "app.mail.google.client-secret=",
        "app.mail.google.refresh-token="
})
@AutoConfigureMockMvc
class EmailNotConfiguredIntegrationTest {
    static final String PW = "Owner1Pass1";

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_mail_not_configured"));
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    MongoTemplate mongo;
    final ObjectMapper mapper = new ObjectMapper();

    private record Reply(int status, JsonNode json) {
    }

    private Reply post(String path, Map<String, Object> body) throws Exception {
        MockHttpServletResponse res = mvc.perform(MockMvcRequestBuilders.request(HttpMethod.POST, path)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                .andReturn().getResponse();
        return new Reply(res.getStatus(), mapper.readTree(res.getContentAsString()));
    }

    @Test
    void signupSaysEmailIsNotConfiguredAndCreatesNothing() throws Exception {
        Reply res = post("/auth/signup", Map.of("email", "unconfigured@x.com", "password", PW));

        assertThat(res.status()).as(res.json().toString()).isEqualTo(503);
        assertThat(res.json().path("errorCode").asText()).isEqualTo("EMAIL_NOT_CONFIGURED");
        assertThat(res.json().path("message").asText()).isNotBlank();
        assertThat(res.json().path("reason").asText()).contains("GOOGLE_CLIENT_ID");
        assertThat(res.json().path("hint").asText()).contains(".env");
        assertThat(mongo.exists(Query.query(Criteria.where("email").is("unconfigured@x.com")), "users")).isFalse();
    }

    @Test
    void forgotPasswordStaysGenericAndDoesNotFail() throws Exception {
        assertThat(post("/auth/forgot-password", Map.of("email", "anyone@x.com")).status()).isEqualTo(200);
    }
}
