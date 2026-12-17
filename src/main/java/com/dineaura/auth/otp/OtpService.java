package com.dineaura.auth.otp;

import com.dineaura.auth.captcha.CaptchaService;
import com.dineaura.common.ApiException;
import com.dineaura.mail.EmailService;
import com.dineaura.ratelimit.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** Tao, gui va kiem tra ma OTP 6 chu so. Moi (email, muc dich) chi co 1 ma; ma dung 1 lan. */
@Service
@RequiredArgsConstructor
public class OtpService {
    static final Duration TTL = Duration.ofMinutes(10);
    /** So lan nhap sai duoc phep truoc khi bat buoc giai captcha (tu lan thu 7 tro di). */
    static final int FREE_ATTEMPTS = 6;
    /** Tong so lan thu toi da cua 1 ma (ke ca khi co captcha); vuot thi huy ma, phai xin ma moi. */
    static final int MAX_ATTEMPTS = 10;
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_SENDS_PER_HOUR = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;
    private final EmailService email;
    private final RateLimiter rateLimiter;
    private final CaptchaService captchas;

    /** Chong gui don dap cho 1 email: cach nhau toi thieu 60 giay va toi da 5 lan / gio. */
    public void throttle(OtpPurpose purpose, String address) {
        rateLimiter.check("otp-cooldown:" + purpose + ":" + address, 1, RESEND_COOLDOWN,
                "OTP_RESEND_TOO_SOON", "Ban vua yeu cau ma OTP.");
        rateLimiter.check("otp-hourly:" + purpose + ":" + address, MAX_SENDS_PER_HOUR, Duration.ofHours(1),
                "OTP_LIMIT_REACHED", "Ban da yeu cau ma OTP qua nhieu lan.");
    }

    /** Tao ma moi (thay ma cu) va gui email. Gui loi thi khong luu, ma cu van dung duoc. */
    public void issue(String address, OtpPurpose purpose) {
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        email.sendOtp(address, purpose.label(), code, TTL.toMinutes());
        ensureIndexes();
        Instant now = Instant.now();
        mongo.upsert(query(where("email").is(address).and("purpose").is(purpose)), new Update()
                .set("codeHash", passwordEncoder.encode(code))
                .set("attempts", 0)
                .set("sentAt", now)
                .set("expiresAt", now.plus(TTL))
                .set("updatedAt", now)
                .setOnInsert("createdAt", now), Otp.class);
    }

    /**
     * Dung thi huy ma, sai thi nem 400. {@value #FREE_ATTEMPTS} lan dau nhap sai khong can captcha; lan sai thu
     * {@value #FREE_ATTEMPTS} tra CAPTCHA_REQUIRED, tu do moi lan thu deu phai kem captcha (dung 1 lan). Tong cong toi
     * da {@value #MAX_ATTEMPTS} lan roi huy ma (OTP_TOO_MANY_ATTEMPTS). So lan thu duoc tang NGUYEN TU co dieu kien
     * (attempts < gioi han) nen gui song song cung khong vuot gioi han; thieu / sai captcha khong ton lan thu cua OTP.
     */
    public void verifyAndConsume(String address, OtpPurpose purpose, String code, String captchaId, String captchaAnswer) {
        var byKey = where("email").is(address).and("purpose").is(purpose);
        var options = FindAndModifyOptions.options().returnNew(true);
        Otp otp = mongo.findAndModify(query(where("email").is(address).and("purpose").is(purpose)
                .and("attempts").lt(FREE_ATTEMPTS)), new Update().inc("attempts", 1), options, Otp.class);
        if (otp == null) {
            if (!mongo.exists(query(byKey), Otp.class)) throw invalid();
            captchas.verifyAndConsume(captchaId, captchaAnswer);
            otp = mongo.findAndModify(query(where("email").is(address).and("purpose").is(purpose)
                    .and("attempts").lt(MAX_ATTEMPTS)), new Update().inc("attempts", 1), options, Otp.class);
            if (otp == null) {
                mongo.remove(query(byKey), Otp.class);
                throw tooMany();
            }
        }
        if (otp.getExpiresAt() == null || otp.getExpiresAt().isBefore(Instant.now())) {
            mongo.remove(query(byKey), Otp.class);
            throw ApiException.badRequest("OTP_EXPIRED", "Ma OTP da het han. Hay yeu cau ma moi.");
        }
        if (code != null && passwordEncoder.matches(code.trim(), otp.getCodeHash())) {
            mongo.remove(query(byKey), Otp.class);
            return;
        }
        if (otp.getAttempts() >= MAX_ATTEMPTS) {
            mongo.remove(query(byKey), Otp.class);
            throw tooMany();
        }
        if (otp.getAttempts() >= FREE_ATTEMPTS) {
            throw ApiException.badRequest("CAPTCHA_REQUIRED", "Nhap sai qua nhieu lan. Hay giai captcha roi nhap lai.");
        }
        throw invalid();
    }

    private static ApiException tooMany() {
        return ApiException.badRequest("OTP_TOO_MANY_ATTEMPTS", "Nhap sai qua nhieu lan. Hay yeu cau ma moi.");
    }

    private void ensureIndexes() {
        var resolver = new MongoPersistentEntityIndexResolver(mongo.getConverter().getMappingContext());
        var ops = mongo.indexOps(Otp.class);
        resolver.resolveIndexFor(Otp.class).forEach(ops::ensureIndex);
    }

    /** Khong phan biet "khong co ma" va "ma sai" de khong lo email nao da dang ky. */
    private static ApiException invalid() {
        return ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung.");
    }
}
