package com.dineaura.it;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Khi deploy dat CORS_ORIGINS (nhieu origin, phan tach bang dau phay, co ten mien con dang *): chi cac origin do
 * duoc phep, localhost thi khong con.
 */
@SpringBootTest(properties = {"app.socket.enabled=false", "ADMIN_EMAIL=", "ADMIN_PASSWORD=",
        "app.cors.allowed-origins=https://app.dineaura.vn, https://*.dineaura.vn"})
@AutoConfigureMockMvc
class CorsConfiguredOriginsIntegrationTest extends ApiTestSupport {
    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_cors_prod"));
    }

    private Res preflight(String origin) throws Exception {
        extraHeaders.clear();
        extraHeaders.put("Origin", origin);
        extraHeaders.put("Access-Control-Request-Method", "POST");
        Res res = call(HttpMethod.OPTIONS, "/api/restaurants/", null, null);
        extraHeaders.clear();
        return res;
    }

    @Test
    void onlyTheConfiguredOriginsAreAllowed() throws Exception {
        assertThat(preflight("https://app.dineaura.vn").status()).isEqualTo(200);
        assertThat(preflight("https://admin.dineaura.vn").header("Access-Control-Allow-Origin"))
                .isEqualTo("https://admin.dineaura.vn");

        assertThat(preflight("http://localhost:3000").status()).isEqualTo(403);
        assertThat(preflight("https://dineaura.vn.evil.com").status()).isEqualTo(403);
        assertThat(preflight("http://app.dineaura.vn").status()).isEqualTo(403);   // sai giao thuc (http)
    }
}
