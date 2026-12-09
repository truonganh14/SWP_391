package com.dineaura.service;

import com.dineaura.config.AuthProperties;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Otp;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.ratelimit.RateLimiter;
import com.dineaura.repository.OtpRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/** Tao, gui va kiem tra ma OTP 6 chu so. Ma chi dung duoc mot lan, het han sau app.auth.otp.ttl. */
@Service
@RequiredArgsConstructor
public class OtpService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpRepository otpRepository;
    private final MongoTemplate mongoTemplate;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AuthProperties props;
    private final RateLimiter rateLimiter;

    /**
     * Chong gui OTP don dap cho mot email: khoang cach toi thieu giua 2 lan + tran so lan moi gio. Goi TRUOC khi tra
     * cuu tai khoan de phan hoi nhu nhau du email co ton tai hay khong. {@code scope} tach bo dem (verify, reset).
     */
    public void throttle(String scope, String email) {
        rateLimiter.check("otp-cooldown:" + scope + ":" + email, 1, props.otp().resendCooldown(),
                "OTP_RESEND_TOO_SOON", "Ban vua yeu cau ma OTP.");
        rateLimiter.check("otp-hourly:" + scope + ":" + email, props.otp().maxSendsPerHour(), Duration.ofHours(1),
                "OTP_LIMIT_REACHED", "Ban da yeu cau ma OTP qua nhieu lan.");
    }

    /** Tao ma moi (thay ma cu cua cung email + muc dich) va gui email. Nguoi goi tu lo viec chong gui don dap. */
    public void issue(String email, OtpPurpose purpose) {
        String code = newCode();
        save(email, purpose, code);
        emailService.sendOtp(email, purpose, code, props.otp().ttl());
    }

    /**
     * Nhu {@link #issue} nhung gui email DONG BO va bao loi: gui khong duoc thi nem {@code ApiException}
     * (EMAIL_SEND_FAILED / EMAIL_NOT_CONFIGURED) va KHONG luu gi, nen ma cu (neu con hieu luc) van dung duoc.
     * Gui truoc, luu sau: neu email toi truoc khi luu xong (vai mili-giay) thi nguoi dung cung chua kip doc.
     */
    public void issueAndDeliver(String email, OtpPurpose purpose) {
        String code = newCode();
        emailService.sendOtpNow(email, purpose, code, props.otp().ttl());
        save(email, purpose, code);
    }

    private static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private void save(String email, OtpPurpose purpose, String code) {
        Instant now = Instant.now();
        Otp otp = otpRepository.findByEmailAndPurpose(email, purpose).orElseGet(Otp::new);
        otp.setEmail(email);
        otp.setPurpose(purpose);
        otp.setCodeHash(passwordEncoder.encode(code));
        otp.setAttempts(0);
        otp.setSentAt(now);
        otp.setExpiresAt(now.plus(props.otp().ttl()));
        otpRepository.save(otp);
    }

    /**
     * Kiem tra ma; dung thi huy ma (dung 1 lan), sai thi nem loi. Moi lan thu duoc dem NGUYEN TU truoc khi
     * so sanh, nen du gui nhieu request song song cung chi thu duoc toi da app.auth.otp.max-attempts lan.
     */
    public void verifyAndConsume(String email, OtpPurpose purpose, String code) {
        Otp otp = mongoTemplate.findAndModify(
                new Query(Criteria.where("email").is(email).and("purpose").is(purpose)),
                new Update().inc("attempts", 1),
                FindAndModifyOptions.options().returnNew(true), Otp.class);
        if (otp == null) {
            throw invalid();
        }
        if (otp.getExpiresAt().isBefore(Instant.now())) {
            otpRepository.delete(otp);
            throw ApiException.badRequest("OTP_EXPIRED", "Ma OTP da het han. Hay yeu cau ma moi.");
        }
        int max = props.otp().maxAttempts();
        if (otp.getAttempts() > max) {
            otpRepository.delete(otp);
            throw ApiException.badRequest("OTP_TOO_MANY_ATTEMPTS", "Nhap sai qua nhieu lan. Hay yeu cau ma moi.");
        }
        if (!passwordEncoder.matches(code, otp.getCodeHash())) {
            if (otp.getAttempts() >= max) {
                otpRepository.delete(otp);
                throw ApiException.badRequest("OTP_TOO_MANY_ATTEMPTS",
                        "Nhap sai qua nhieu lan. Hay yeu cau ma moi.");
            }
            throw invalid();
        }
        otpRepository.delete(otp);
    }

    /** Khong phan biet "khong co ma" va "ma sai" de khong lo email nao da dang ky. */
    private static ApiException invalid() {
        return ApiException.badRequest("INVALID_OTP", "Ma OTP khong dung.");
    }
}
