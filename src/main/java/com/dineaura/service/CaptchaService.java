package com.dineaura.service;

import com.dineaura.config.AuthProperties;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Captcha;
import com.dineaura.util.CaptchaImageRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Captcha dang anh tu sinh: khong can khoa/tai khoan cua ben thu ba (reCAPTCHA, Turnstile...).
 * Dang nhap sai mat khau qua so lan cho phep thi /auth/login yeu cau captchaId + captchaAnswer.
 * Moi captcha chi duoc thu MOT lan (xoa ngay khi kiem tra, dung hay sai) nen khong the do dap an tren cung mot anh.
 */
@Service
@RequiredArgsConstructor
public class CaptchaService {
    private static final int LENGTH = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MongoTemplate mongoTemplate;
    private final AuthProperties props;

    /** Mot thu thach gui cho frontend: id + anh (data URI) + so giay con hieu luc. */
    public record Challenge(String captchaId, String image, long expiresInSeconds) {
    }

    public Challenge issue() {
        StringBuilder answer = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            answer.append(CaptchaImageRenderer.ALPHABET.charAt(RANDOM.nextInt(CaptchaImageRenderer.ALPHABET.length())));
        }
        Captcha captcha = new Captcha();
        captcha.setId(UUID.randomUUID().toString());
        captcha.setAnswer(answer.toString());
        captcha.setExpiresAt(Instant.now().plus(props.captcha().ttl()));
        mongoTemplate.save(captcha);

        byte[] png = CaptchaImageRenderer.png(captcha.getAnswer(), RANDOM);
        return new Challenge(captcha.getId(), "data:image/png;base64," + Base64.getEncoder().encodeToString(png),
                props.captcha().ttl().toSeconds());
    }

    /**
     * Kiem tra va huy captcha. Thieu id/dap an -> CAPTCHA_REQUIRED; sai, het han hoac da dung -> CAPTCHA_INVALID.
     * Hai loi deu kem {@code captchaRequired=true} de frontend hien o nhap captcha.
     */
    public void verifyAndConsume(String captchaId, String answer) {
        if (captchaId == null || captchaId.isBlank() || answer == null || answer.isBlank()) {
            throw ApiException.badRequest("CAPTCHA_REQUIRED", "Vui long nhap ma captcha de tiep tuc.")
                    .with("captchaRequired", true);
        }
        // findAndRemove la nguyen tu: hai request song song cung id chi co mot request lay duoc ban ghi.
        Captcha captcha = mongoTemplate.findAndRemove(
                new Query(Criteria.where("_id").is(captchaId.trim())), Captcha.class);
        if (captcha == null || captcha.getExpiresAt() == null || captcha.getExpiresAt().isBefore(Instant.now())
                || !sameAnswer(captcha.getAnswer(), answer)) {
            throw ApiException.badRequest("CAPTCHA_INVALID",
                    "Ma captcha khong dung hoac da het han. Vui long thu voi ma moi.")
                    .with("captchaRequired", true);
        }
    }

    private static boolean sameAnswer(String expected, String given) {
        String normalized = given.replaceAll("\\s+", "").toUpperCase();
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                normalized.getBytes(StandardCharsets.UTF_8));
    }
}
