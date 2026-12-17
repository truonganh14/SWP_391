package com.dineaura.auth.captcha;

import com.dineaura.common.ApiException;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** SPEC WF1 BR1-4: captcha tu sinh, dung 1 lan, het han nhanh, khong phan biet hoa thuong. */
class CaptchaServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final CaptchaService service = new CaptchaService(mongo, encoder);
    private final AtomicReference<Captcha> store = new AtomicReference<>();

    @BeforeEach
    void wire() {
        MappingMongoConverter converter = mock(MappingMongoConverter.class);
        MongoMappingContext context = new MongoMappingContext();
        context.setSimpleTypeHolder(new MongoCustomConversions(List.of()).getSimpleTypeHolder());
        doReturn(context).when(converter).getMappingContext();
        when(mongo.getConverter()).thenReturn(converter);
        when(mongo.indexOps(Captcha.class)).thenReturn(mock(IndexOperations.class));
        when(mongo.insert(any(Captcha.class))).thenAnswer(inv -> {
            Captcha c = inv.getArgument(0);
            c.setId(new ObjectId().toHexString());
            store.set(c);
            return c;
        });
        // findAndRemove: lay roi xoa -> dung 1 lan.
        when(mongo.findAndRemove(any(Query.class), eq(Captcha.class))).thenAnswer(inv -> store.getAndSet(null));
    }

    private String seed(String answer, Instant expiresAt) {
        Captcha c = new Captcha();
        c.setId(new ObjectId().toHexString());
        c.setAnswerHash(encoder.encode(answer));
        c.setExpiresAt(expiresAt);
        store.set(c);
        return c.getId();
    }

    private static void assertCode(Throwable t, String code) {
        assertThat(t).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(code));
    }

    @Test
    void generateReturnsPngImageAndNeverTheAnswer() {
        CaptchaService.Challenge c = service.generate();

        assertThat(c.captchaId()).isNotBlank();
        assertThat(c.image()).startsWith("data:image/png;base64,");
        byte[] png = Base64.getDecoder().decode(c.image().substring("data:image/png;base64,".length()));
        assertThat(png).startsWith(new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        assertThat(c.expiresInSeconds()).isEqualTo(120);
        assertThat(store.get().getAnswerHash()).isNotBlank().doesNotContain("data:");
        assertThat(store.get().getExpiresAt()).isAfter(Instant.now()).isBefore(Instant.now().plus(Duration.ofMinutes(3)));
    }

    @Test
    void correctAnswerIsAcceptedIgnoringCaseAndSpacesAndOnlyOnce() {
        String id = seed("AB3KD", Instant.now().plusSeconds(60));

        assertThatCode(() -> service.verifyAndConsume(id, " ab3kd ")).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.verifyAndConsume(id, "AB3KD")).satisfies(t -> assertCode(t, "CAPTCHA_INVALID"));
    }

    @Test
    void wrongAnswerIsRejectedAndTheCaptchaIsBurned() {
        String id = seed("AB3KD", Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> service.verifyAndConsume(id, "ZZZZZ")).satisfies(t -> assertCode(t, "CAPTCHA_INVALID"));
        assertThat(store.get()).isNull();
        assertThatThrownBy(() -> service.verifyAndConsume(id, "AB3KD")).satisfies(t -> assertCode(t, "CAPTCHA_INVALID"));
    }

    @Test
    void expiredCaptchaIsRejected() {
        String id = seed("AB3KD", Instant.now().minusSeconds(1));

        assertThatThrownBy(() -> service.verifyAndConsume(id, "AB3KD")).satisfies(t -> assertCode(t, "CAPTCHA_INVALID"));
    }

    @Test
    void missingIdOrAnswerIsCaptchaRequiredAndBadIdIsInvalid() {
        assertThatThrownBy(() -> service.verifyAndConsume(null, "AB3KD")).satisfies(t -> assertCode(t, "CAPTCHA_REQUIRED"));
        assertThatThrownBy(() -> service.verifyAndConsume("abc", " ")).satisfies(t -> assertCode(t, "CAPTCHA_REQUIRED"));
        assertThatThrownBy(() -> service.verifyAndConsume("not-an-object-id", "AB3KD"))
                .satisfies(t -> assertCode(t, "CAPTCHA_INVALID"));
    }

    @Test
    void renderedImageDiffersEachTime() {
        assertThat(CaptchaService.render("AB3KD")).isNotEqualTo(CaptchaService.render("AB3KD"));
    }
}
