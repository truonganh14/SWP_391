package com.dineaura.it;

import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.service.EmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.MockReset;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Ham tien ich goi API qua MockMvc va lay lai OTP / mat khau tam ma EmailService (da bi mock) "da gui". */
abstract class ApiTestSupport {
    protected final ObjectMapper mapper = new ObjectMapper();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected MongoTemplate mongo;
    @MockBean(reset = MockReset.NONE)
    protected EmailService emailService;

    /** Dia chi IP gia lap cua nguoi goi (rate limit tinh theo IP). Doi gia tri nay de gia lap may khac. */
    protected String clientIp = "10.0.0.1";

    /** Header them vao moi request (vd X-Forwarded-For de thu lach rate limit). */
    protected final java.util.Map<String, String> extraHeaders = new java.util.LinkedHashMap<>();

    protected record Res(int status, JsonNode json, MockHttpServletResponse raw) {
        public JsonNode data() {
            return json.path("data");
        }

        public String errorCode() {
            return json.path("errorCode").asText("");
        }

        public String header(String name) {
            return raw.getHeader(name);
        }

        @Override
        public String toString() {
            return status + " " + json;
        }
    }

    protected Res call(HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .with(r -> {
                    r.setRemoteAddr(clientIp);
                    return r;
                });
        if (token != null) request.header("Authorization", "Bearer " + token);
        extraHeaders.forEach(request::header);
        if (body != null) request.content(body instanceof String s ? s : mapper.writeValueAsString(body));
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        String content = response.getContentAsString(StandardCharsets.UTF_8);
        return new Res(response.getStatus(), parseJson(content), response);
    }

    /** Body khong phai JSON (vd "Invalid CORS request" khi CORS tu choi) thi coi nhu khong co JSON. */
    private JsonNode parseJson(String content) {
        if (content.isBlank()) return MissingNode.getInstance();
        try {
            return mapper.readTree(content);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return MissingNode.getInstance();
        }
    }

    protected Res get(String path, String token) throws Exception {
        return call(HttpMethod.GET, path, token, null);
    }

    protected Res post(String path, String token, Object body) throws Exception {
        return call(HttpMethod.POST, path, token, body);
    }

    protected Res put(String path, String token, Object body) throws Exception {
        return call(HttpMethod.PUT, path, token, body);
    }

    protected Res patch(String path, String token, Object body) throws Exception {
        return call(HttpMethod.PATCH, path, token, body);
    }

    protected Res delete(String path, String token) throws Exception {
        return call(HttpMethod.DELETE, path, token, null);
    }

    protected static java.util.Map<String, Object> map(Object... keyValues) {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) m.put((String) keyValues[i], keyValues[i + 1]);
        return m;
    }

    protected Res login(String email, String password) throws Exception {
        return post("/auth/login", null, map("email", email, "password", password));
    }

    /** Dang nhap va tra ve access token (bao loi ro rang neu that bai). */
    protected String accessToken(String email, String password) throws Exception {
        Res res = login(email, password);
        if (res.status() != 200) throw new AssertionError("Dang nhap " + email + " that bai: " + res);
        return res.json().path("accessToken").asText();
    }

    // ---- email da "gui" ----

    private List<Object[]> sent(String method) {
        List<Object[]> result = new ArrayList<>();
        for (Invocation inv : Mockito.mockingDetails(emailService).getInvocations()) {
            if (inv.getMethod().getName().equals(method)) result.add(inv.getArguments());
        }
        return result;
    }

    /** OTP da gui: ca duong bat dong bo (quen mat khau) lan dong bo (dang ky / gui lai ma xac thuc). */
    private List<Object[]> sentOtps() {
        List<Object[]> result = sent("sendOtp");
        result.addAll(sent("sendOtpNow"));
        return result;
    }

    /** Ma OTP gan nhat da gui cho email (null neu chua gui). */
    protected String lastOtp(String email, OtpPurpose purpose) {
        String code = null;
        for (Object[] args : sentOtps()) {
            if (email.equals(args[0]) && purpose == args[1]) code = (String) args[2];
        }
        return code;
    }

    protected int otpMailCount(String email) {
        return (int) sentOtps().stream().filter(a -> email.equals(a[0])).count();
    }

    /** Mat khau tam gan nhat gui cho nhan vien (null neu chua gui). */
    protected String lastTempPassword(String email) {
        String password = null;
        for (Object[] args : sent("sendStaffAccount")) {
            if (email.equals(args[0])) password = (String) args[4];
        }
        return password;
    }

    /** Mot ma 6 so chac chan khac {@code code}. */
    protected static String otherCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    /** jti cua mot JWT (khong can khoa vi chi doc payload). */
    protected String jti(String jwt) throws Exception {
        String payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        return mapper.readTree(payload).path("jti").asText();
    }

    /** Doi mot chut de moc thoi gian (mili-giay) cua hanh dong sau chac chan lon hon moc truoc. */
    protected static void pause() throws InterruptedException {
        Thread.sleep(15);
    }
}
