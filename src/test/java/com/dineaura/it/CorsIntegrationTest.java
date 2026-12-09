package com.dineaura.it;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CORS voi cau hinh mac dinh (dev): moi cong tren localhost / 127.0.0.1 duoc phep (Next.js 3000, Vite 5173,
 * cong tu nhay khi bi chiem...), origin la bi chan. Chay toan bo filter chain that cua Spring Security.
 */
@SpringBootTest(properties = {"app.socket.enabled=false", "ADMIN_EMAIL=", "ADMIN_PASSWORD=",
        "app.auth.rate-limit.enabled=false"})
@AutoConfigureMockMvc
class CorsIntegrationTest extends ApiTestSupport {
    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_cors"));
    }

    private Res preflight(String origin, String path, String method) throws Exception {
        extraHeaders.clear();
        extraHeaders.put("Origin", origin);
        extraHeaders.put("Access-Control-Request-Method", method);
        extraHeaders.put("Access-Control-Request-Headers", "authorization,content-type");
        Res res = call(HttpMethod.OPTIONS, path, null, null);
        extraHeaders.clear();
        return res;
    }

    @Test
    void devOriginsOnAnyLocalhostPortAreAllowed() throws Exception {
        for (String origin : new String[]{
                "http://localhost:3000",        // Next.js (frontend chinh)
                "http://127.0.0.1:3000",
                "http://localhost:5173",        // Vite (customer-fe)
                "http://localhost:5174",        // Vite tu nhay cong khi 5173 bi chiem
                "http://localhost:3001",        // Next.js tu nhay cong
                "http://127.0.0.1:4200"}) {
            Res res = preflight(origin, "/api/restaurants/", "POST");

            assertThat(res.status()).as(origin).isEqualTo(200);
            assertThat(res.header("Access-Control-Allow-Origin")).as(origin).isEqualTo(origin);
            assertThat(res.header("Access-Control-Allow-Credentials")).as(origin).isEqualTo("true");
            assertThat(res.header("Access-Control-Allow-Methods")).as(origin).contains("POST").contains("PATCH");
            assertThat(res.header("Access-Control-Max-Age")).as(origin).isEqualTo("3600");
        }
    }

    @Test
    void foreignOriginsAreRejected() throws Exception {
        for (String origin : new String[]{
                "https://evil.example",
                "http://localhost.evil.com:3000",     // ten mien gia mao bat dau bang "localhost"
                "http://evil.com:3000",
                "https://localhost:3000"}) {           // mac dinh chi cho http (dev), khong cho giao thuc khac
            Res res = preflight(origin, "/api/restaurants/", "POST");

            assertThat(res.status()).as(origin).isEqualTo(403);
            assertThat(res.header("Access-Control-Allow-Origin")).as(origin).isNull();
        }
    }

    @Test
    void errorResponsesStillCarryCorsHeadersSoTheBrowserCanReadThem() throws Exception {
        // 401 chua dang nhap: neu thieu header CORS, trinh duyet chi bao "Failed to fetch" va frontend khong doc duoc loi
        extraHeaders.put("Origin", "http://localhost:3000");
        Res unauthorized = get("/api/users/me", null);
        assertThat(unauthorized.status()).isEqualTo(401);
        assertThat(unauthorized.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:3000");

        Res notFound = get("/api/khong-ton-tai", "x.y.z");
        assertThat(notFound.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:3000");

        // Retry-After duoc cong khai cho JavaScript (de dem nguoc khi bi khoa tam / gioi han so lan goi)
        assertThat(unauthorized.header("Access-Control-Expose-Headers")).contains("Retry-After");
        extraHeaders.clear();
    }

    @Test
    void authAndCustomerRoutesAcceptPreflightToo() throws Exception {
        for (String path : new String[]{"/auth/login", "/auth/signup", "/auth/verify", "/api/users/me",
                "/api/customer/menu/abc/def", "/api/admin/users", "/socket.io/"}) {
            Res res = preflight("http://localhost:5173", path, "POST");

            assertThat(res.status()).as(path).isEqualTo(200);
            assertThat(res.header("Access-Control-Allow-Origin")).as(path).isEqualTo("http://localhost:5173");
        }
    }
}
