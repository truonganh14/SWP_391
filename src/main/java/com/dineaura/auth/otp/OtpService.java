package com.dineaura.auth.otp;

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
    static final int MAX_ATTEMPTS = 5;
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_SENDS_PER_HOUR = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;
    private final EmailService email;
    private final RateLimiter rateLimiter;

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
     * Dung thi huy ma, sai thi nem 400. So lan thu duoc tang NGUYEN TU truoc khi so sanh, nen gui song song
     * cung khong vuot qua MAX_ATTEMPTS lan.
     */
    public void verifyAndConsume(String address, OtpPurpose purpose, String code) {
        var byKey = query(where("email").is(address).and("purpose").is(purpose));
        Otp otp = mongo.findAndModify(byKey, new Update().inc("attempts", 1),
                FindAndModifyOptions.options().returnNew(true), Otp.class);
        if (otp == null) throw invalid();
        if (otp.getExpiresAt() == null || otp.getExpiresAt().isBefore(Instant.now())) {
            mongo.remove(byKey, Otp.class);
            throw ApiException.badRequest("OTP_EXPIRED", "Ma OTP da het han. Hay yeu cau ma moi.");
        }
        boolean correct = code != null && passwordEncoder.matches(code.trim(), otp.getCodeHash());
        if (correct && otp.getAttempts() <= MAX_ATTEMPTS) {
            mongo.remove(byKey, Otp.class);
            return;
        }
        if (otp.getAttempts() >= MAX_ATTEMPTS) {
            mongo.remove(byKey, Otp.class);
            throw ApiException.badRequest("OTP_TOO_MANY_ATTEMPTS", "Nhap sai qua nhieu lan. Hay yeu cau ma moi.");
        }
        throw invalid();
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
