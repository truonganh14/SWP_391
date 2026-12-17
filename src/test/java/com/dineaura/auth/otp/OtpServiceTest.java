package com.dineaura.auth.otp;

import com.dineaura.auth.captcha.CaptchaService;
import com.dineaura.common.ApiException;
import com.dineaura.mail.EmailService;
import com.dineaura.ratelimit.RateLimiter;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SPEC WF1: BR1-3 (OTP het han sau 10 phut), BR1-4 (sai 6 lan thi bat buoc captcha, toi da 10 lan thi huy), BR1-5 (gui lai: 60 giay, 5 lan / gio). */
class OtpServiceTest {
    private static final String ADDRESS = "owner@dineaura.vn";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final EmailService email = mock(EmailService.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final CaptchaService captchas = mock(CaptchaService.class);
    private final OtpService service = new OtpService(mongo, encoder, email, rateLimiter, captchas);

    /** "Bang otps" gia lap: findAndModify tang attempts nguyen tu, remove xoa ma, giong MongoDB that. */
    private final AtomicReference<Otp> store = new AtomicReference<>();

    @BeforeEach
    void wireFakeCollection() {
        MappingMongoConverter converter = mock(MappingMongoConverter.class);
        MongoMappingContext context = new MongoMappingContext();
        context.setSimpleTypeHolder(new MongoCustomConversions(List.of()).getSimpleTypeHolder());
        doReturn(context).when(converter).getMappingContext();
        when(mongo.getConverter()).thenReturn(converter);
        when(mongo.indexOps(Otp.class)).thenReturn(mock(IndexOperations.class));

        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Otp.class)))
                .thenAnswer(inv -> {
                    Otp otp = store.get();
                    if (otp == null) return null;
                    // Giong MongoDB that: dieu kien "attempts < N" trong query khong khop thi khong tang.
                    Object cond = ((Query) inv.getArgument(0)).getQueryObject().get("attempts");
                    if (cond instanceof Document d && otp.getAttempts() >= ((Number) d.get("$lt")).intValue()) return null;
                    otp.setAttempts(otp.getAttempts() + 1);
                    return otp;
                });
        when(mongo.exists(any(Query.class), eq(Otp.class))).thenAnswer(inv -> store.get() != null);
        when(mongo.remove(any(Query.class), eq(Otp.class))).thenAnswer(inv -> {
            store.set(null);
            return null;
        });
    }

    private void seed(String code, int attempts, Instant expiresAt) {
        Otp otp = new Otp();
        otp.setEmail(ADDRESS);
        otp.setPurpose(OtpPurpose.VERIFY_EMAIL);
        otp.setCodeHash(encoder.encode(code));
        otp.setAttempts(attempts);
        otp.setExpiresAt(expiresAt);
        store.set(otp);
    }

    private void seedValid(String code, int attempts) {
        seed(code, attempts, Instant.now().plus(Duration.ofMinutes(5)));
    }

    private void submit(String code) {
        service.verifyAndConsume(ADDRESS, OtpPurpose.VERIFY_EMAIL, code, null, null);
    }

    private void submitWithCaptcha(String code) {
        service.verifyAndConsume(ADDRESS, OtpPurpose.VERIFY_EMAIL, code, "cap1", "AB3KD");
    }

    private static void assertApi(Throwable t, HttpStatus status, String errorCode) {
        assertThat(t).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getErrorCode()).isEqualTo(errorCode);
        });
    }

    // ---------- BR1-3 ----------

    @Test
    void issueSendsSixDigitCodeStoresOnlyItsHashAndExpiresAfterTenMinutes() {
        service.issue(ADDRESS, OtpPurpose.VERIFY_EMAIL);

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(email).sendOtp(eq(ADDRESS), anyString(), code.capture(), eq(10L));
        assertThat(code.getValue()).matches("\\d{6}");

        ArgumentCaptor<UpdateDefinition> update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).upsert(any(Query.class), update.capture(), eq(Otp.class));
        Document set = (Document) ((Update) update.getValue()).getUpdateObject().get("$set");
        assertThat(set.get("attempts")).isEqualTo(0);
        assertThat(encoder.matches(code.getValue(), set.getString("codeHash"))).isTrue();
        assertThat(set.values()).doesNotContain(code.getValue());
        Instant sentAt = (Instant) set.get("sentAt");
        Instant expiresAt = (Instant) set.get("expiresAt");
        assertThat(Duration.between(sentAt, expiresAt)).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void expiredCodeIsRejectedWithOtpExpiredAndDeleted() {
        seed("123456", 0, Instant.now().minusSeconds(1));

        assertThatThrownBy(() -> submit("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "OTP_EXPIRED"));
        assertThat(store.get()).isNull();
    }

    @Test
    void emailFailureKeepsThePreviousCodeUntouched() {
        doThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED", "x"))
                .when(email).sendOtp(anyString(), anyString(), anyString(), eq(10L));

        assertThatThrownBy(() -> service.issue(ADDRESS, OtpPurpose.VERIFY_EMAIL))
                .satisfies(t -> assertApi(t, HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED"));
        verify(mongo, never()).upsert(any(Query.class), any(UpdateDefinition.class), any(Class.class));
    }

    // ---------- BR1-4 ----------

    @Test
    void wrongCodeBelowTheLimitIsInvalidOtpAndKeepsTheCode() {
        seedValid("123456", 0);

        assertThatThrownBy(() -> submit("000000"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INVALID_OTP"));
        assertThat(store.get()).isNotNull();
        assertThat(store.get().getAttempts()).isEqualTo(1);
    }

    @Test
    void sixthWrongAttemptAsksForCaptchaAndKeepsTheCode() {
        // AC1-3: 5 lan sai dau van INVALID_OTP, lan sai thu 6 moi yeu cau captcha; ma chua bi huy.
        seedValid("123456", 0);

        for (int i = 1; i <= 5; i++) {
            assertThatThrownBy(() -> submit("000000"))
                    .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INVALID_OTP"));
        }
        assertThatThrownBy(() -> submit("000000"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "CAPTCHA_REQUIRED"));
        assertThat(store.get()).isNotNull();
        assertThat(store.get().getAttempts()).isEqualTo(6);
        verifyNoInteractions(captchas);
    }

    @Test
    void afterSixWrongAttemptsMissingCaptchaIsRejectedWithoutBurningAnAttempt() {
        seedValid("123456", 6);
        doThrow(ApiException.badRequest("CAPTCHA_REQUIRED", "x")).when(captchas).verifyAndConsume(null, null);

        assertThatThrownBy(() -> submit("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "CAPTCHA_REQUIRED"));
        assertThat(store.get()).isNotNull();
        assertThat(store.get().getAttempts()).isEqualTo(6);
    }

    @Test
    void afterSixWrongAttemptsWrongCaptchaIsRejectedWithoutCheckingTheOtp() {
        seedValid("123456", 6);
        doThrow(ApiException.badRequest("CAPTCHA_INVALID", "x")).when(captchas).verifyAndConsume("cap1", "AB3KD");

        assertThatThrownBy(() -> submitWithCaptcha("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "CAPTCHA_INVALID"));
        assertThat(store.get()).isNotNull();
        assertThat(store.get().getAttempts()).isEqualTo(6);
    }

    @Test
    void afterSixWrongAttemptsCorrectCodeWithValidCaptchaIsAccepted() {
        seedValid("123456", 6);

        assertThatCode(() -> submitWithCaptcha("123456")).doesNotThrowAnyException();
        verify(captchas).verifyAndConsume("cap1", "AB3KD");
        assertThat(store.get()).isNull();
    }

    @Test
    void afterSixWrongAttemptsWrongCodeWithValidCaptchaCountsAndAsksForCaptchaAgain() {
        seedValid("123456", 6);

        assertThatThrownBy(() -> submitWithCaptcha("000000"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "CAPTCHA_REQUIRED"));
        assertThat(store.get().getAttempts()).isEqualTo(7);
    }

    @Test
    void tenthWrongAttemptCancelsTheCodeEvenWithCaptcha() {
        seedValid("123456", 9);

        assertThatThrownBy(() -> submitWithCaptcha("000000"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "OTP_TOO_MANY_ATTEMPTS"));
        assertThat(store.get()).isNull();
        assertThatThrownBy(() -> submitWithCaptcha("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INVALID_OTP"));
    }

    @Test
    void correctCodeOnTheSixthAttemptNeedsNoCaptcha() {
        seedValid("123456", 5);

        assertThatCode(() -> submit("123456")).doesNotThrowAnyException();
        assertThat(store.get()).isNull();
        verifyNoInteractions(captchas);
    }

    @Test
    void correctCodeBeyondTheTotalAttemptLimitIsRejected() {
        // Hai request song song: request thu 11 khong duoc nhan du dung ma va du captcha.
        seedValid("123456", 10);

        assertThatThrownBy(() -> submitWithCaptcha("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "OTP_TOO_MANY_ATTEMPTS"));
        assertThat(store.get()).isNull();
    }

    @Test
    void aCodeWorksOnlyOnce() {
        seedValid("123456", 0);

        submit("123456");

        assertThatThrownBy(() -> submit("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INVALID_OTP"));
    }

    @Test
    void missingCodeLooksTheSameAsAWrongCode() {
        assertThatThrownBy(() -> submit("123456"))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "INVALID_OTP"));
    }

    // ---------- BR1-5 ----------

    @Test
    void throttleAllowsOneSendPerSixtySecondsAndFivePerHour() {
        service.throttle(OtpPurpose.VERIFY_EMAIL, ADDRESS);

        verify(rateLimiter).check(eq("otp-cooldown:" + OtpPurpose.VERIFY_EMAIL + ":" + ADDRESS), eq(1),
                eq(Duration.ofSeconds(60)), eq("OTP_RESEND_TOO_SOON"), anyString());
        verify(rateLimiter).check(eq("otp-hourly:" + OtpPurpose.VERIFY_EMAIL + ":" + ADDRESS), eq(5),
                eq(Duration.ofHours(1)), eq("OTP_LIMIT_REACHED"), anyString());
    }

    @Test
    void secondRequestWithinSixtySecondsGets429() {
        OtpService real = new OtpService(mongo, encoder, email, new RateLimiter(true), captchas);

        real.throttle(OtpPurpose.RESET_PASSWORD, ADDRESS);

        assertThatThrownBy(() -> real.throttle(OtpPurpose.RESET_PASSWORD, ADDRESS))
                .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "OTP_RESEND_TOO_SOON"));
        // Email khac, hoac muc dich khac thi khong bi chan.
        assertThatCode(() -> real.throttle(OtpPurpose.RESET_PASSWORD, "other@dineaura.vn")).doesNotThrowAnyException();
        assertThatCode(() -> real.throttle(OtpPurpose.VERIFY_EMAIL, ADDRESS)).doesNotThrowAnyException();
    }
}
