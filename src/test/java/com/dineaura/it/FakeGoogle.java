package com.dineaura.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * May chu Google gia (mo cong that tren 127.0.0.1) de test gui email bang Gmail API va dang nhap bang Google: nhan
 * yeu cau doi refresh token / doi code ({@code /token}, phan biet theo grant_type), gui thu ({@code /send}) va lay
 * thong tin nguoi dung ({@code /userinfo}), ghi lai de test doi chieu, va co the gia lap loi.
 * Khong goi Google that, khong dung tai khoan Google nao.
 */
public class FakeGoogle implements AutoCloseable {
    /** Mot yeu cau da nhan: header can quan tam + than yeu cau. */
    public record Received(String authorization, String contentType, String body) {
        /** Cac truong cua form {@code application/x-www-form-urlencoded} (yeu cau /token). */
        public Map<String, String> form() {
            Map<String, String> fields = new LinkedHashMap<>();
            for (String pair : body.split("&")) {
                int eq = pair.indexOf('=');
                fields.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
            return fields;
        }

        /** Thu da gui (yeu cau /send): giai ma truong {@code raw} (base64url) thanh email. */
        public MimeMessage mail() {
            try {
                String raw = new ObjectMapper().readTree(body).path("raw").asText();
                return new MimeMessage(Session.getInstance(new Properties()),
                        new ByteArrayInputStream(Base64.getUrlDecoder().decode(raw)));
            } catch (Exception e) {
                throw new IllegalStateException("Khong giai ma duoc thu da gui: " + body, e);
            }
        }
    }

    public final List<Received> tokenRequests = new CopyOnWriteArrayList<>();
    public final List<Received> sendRequests = new CopyOnWriteArrayList<>();
    /** Yeu cau doi authorization code (grant_type=authorization_code) cua dang nhap bang Google. */
    public final List<Received> codeRequests = new CopyOnWriteArrayList<>();
    public final List<Received> userinfoRequests = new CopyOnWriteArrayList<>();
    /** Tra loi doi code. Mac dinh: thanh cong, access token "google-access-N". */
    public volatile int codeStatus = 200;
    public volatile String codeResponse = null;
    /** Tra loi /userinfo (thong tin tai khoan Google). */
    public volatile int userinfoStatus = 200;
    public volatile String userinfoResponse = profileJson("google-sub-1", "person@gmail.com", true, "Nguyen Van A");
    /** Tra loi /token. Mac dinh: thanh cong, access token "fake-access-N" (N = so lan da cap), scope gmail.send. */
    public volatile int tokenStatus = 200;
    public volatile String tokenResponse = null;
    /** Tra loi /send. */
    public volatile int sendStatus = 200;
    public volatile String sendResponse = "{\"id\":\"msg-1\",\"labelIds\":[\"SENT\"]}";
    /** So lan /send dau tien tra 401 (access token bi thu hoi) truoc khi tra loi binh thuong. */
    public final AtomicInteger reject401 = new AtomicInteger();

    private final HttpServer server;
    private final AtomicInteger issued = new AtomicInteger();
    private final AtomicInteger codesIssued = new AtomicInteger();

    public FakeGoogle() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/token", this::token);
        server.createContext("/send", this::send);
        server.createContext("/userinfo", this::userinfo);
        server.start();
    }

    public String tokenUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/token";
    }

    public String sendUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/send";
    }

    public String userinfoUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/userinfo";
    }

    /** JSON thong tin nguoi dung giong cua Google. */
    public static String profileJson(String sub, String email, boolean emailVerified, String name) {
        return "{\"sub\":\"" + sub + "\",\"email\":\"" + email + "\",\"email_verified\":" + emailVerified
                + ",\"name\":\"" + name + "\",\"picture\":\"https://lh3.googleusercontent.example/a.png\"}";
    }

    /** Tai khoan Google dang "dang nhap" o cac lan doi code tiep theo. */
    public void signedInAs(String sub, String email, boolean emailVerified, String name) {
        userinfoResponse = profileJson(sub, email, emailVerified, name);
    }

    private void userinfo(HttpExchange exchange) throws IOException {
        userinfoRequests.add(record(exchange));
        reply(exchange, userinfoStatus, userinfoResponse);
    }

    private void token(HttpExchange exchange) throws IOException {
        Received request = record(exchange);
        if (request.body().contains("grant_type=authorization_code")) {
            codeRequests.add(request);
            reply(exchange, codeStatus, codeResponse != null ? codeResponse : "{\"access_token\":\"google-access-"
                    + codesIssued.incrementAndGet() + "\",\"expires_in\":3599,\"token_type\":\"Bearer\","
                    + "\"scope\":\"openid https://www.googleapis.com/auth/userinfo.email "
                    + "https://www.googleapis.com/auth/userinfo.profile\",\"id_token\":\"ignored\"}");
            return;
        }
        tokenRequests.add(request);
        String body = tokenResponse != null ? tokenResponse : "{\"access_token\":\"fake-access-" + issued.incrementAndGet()
                + "\",\"expires_in\":3600,\"scope\":\"https://www.googleapis.com/auth/gmail.send\","
                + "\"token_type\":\"Bearer\"}";
        reply(exchange, tokenStatus, body);
    }

    private void send(HttpExchange exchange) throws IOException {
        sendRequests.add(record(exchange));
        if (reject401.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
            reply(exchange, 401, "{\"error\":{\"code\":401,\"message\":\"Invalid Credentials\","
                    + "\"status\":\"UNAUTHENTICATED\"}}");
            return;
        }
        reply(exchange, sendStatus, sendResponse);
    }

    private static Received record(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return new Received(exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("Content-Type"), body);
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
