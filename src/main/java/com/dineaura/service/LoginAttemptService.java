package com.dineaura.service;

import com.dineaura.config.AuthProperties;
import com.dineaura.exception.TooManyRequestsException;
import com.dineaura.model.User;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Dem lan nhap sai mat khau va khoa tam tai khoan. Dung cap nhat nguyen tu cua MongoDB ($inc) de ke tan cong
 * gui nhieu request song song cung khong "lach" duoc qua nguong.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {
    private final MongoTemplate mongoTemplate;
    private final AuthProperties props;

    /** Ghi nhan mot lan sai; dat nguong thi khoa tam. Tra ve user sau cap nhat (hoac null neu khong con ton tai). */
    public User recordFailure(String userId) {
        Query byId = byId(userId);
        User user = mongoTemplate.findAndModify(byId, new Update().inc("failedLoginAttempts", 1),
                FindAndModifyOptions.options().returnNew(true), User.class);
        if (user != null && user.getFailedLoginAttempts() >= props.lockout().maxFailedAttempts()) {
            Instant until = Instant.now().plus(props.lockout().duration());
            // Het khoa van phai nhap captcha: dem lai tu moc captcha chu khong ve 0, neu khong ke tan cong co them
            // mot dot thu khong can captcha sau moi lan het khoa.
            int after = countAfterLock();
            mongoTemplate.updateFirst(byId, new Update().set("lockedUntil", until).set("failedLoginAttempts", after),
                    User.class);
            user.setLockedUntil(until);
            user.setFailedLoginAttempts(after);
        }
        return user;
    }

    private int countAfterLock() {
        return captchaActive() ? props.captcha().afterFailedAttempts() : 0;
    }

    /** Captcha co the xuat hien truoc khi bi khoa khong (bat, va moc captcha thap hon moc khoa). */
    public boolean captchaActive() {
        return props.captcha().enabled()
                && props.captcha().afterFailedAttempts() < props.lockout().maxFailedAttempts();
    }

    /** Lan dang nhap tiep theo cua tai khoan nay co bat buoc captcha khong. */
    public boolean captchaRequired(User user) {
        return user != null && captchaActive()
                && user.getFailedLoginAttempts() >= props.captcha().afterFailedAttempts();
    }

    @PostConstruct
    void warnIfCaptchaCannotTrigger() {
        if (props.captcha().enabled() && !captchaActive()) {
            log.warn("Captcha KHONG BAO GIO xuat hien: app.auth.captcha.after-failed-attempts ({}) phai nho hon "
                            + "app.auth.lockout.max-failed-attempts ({}).", props.captcha().afterFailedAttempts(),
                    props.lockout().maxFailedAttempts());
        }
    }

    /** Thong bao sau mot lan sai mat khau: con may lan truoc khi phai nhap captcha / bi khoa tam. */
    public String wrongPasswordMessage(User user) {
        int failed = user == null ? 0 : user.getFailedLoginAttempts();
        if (!captchaActive()) {
            return "Mat khau khong chinh xac. Con " + remainingAttempts(user)
                    + " lan thu truoc khi tai khoan bi khoa tam.";
        }
        int untilCaptcha = props.captcha().afterFailedAttempts() - failed;
        if (untilCaptcha > 0) {
            return "Mat khau khong chinh xac. Con " + untilCaptcha + " lan thu truoc khi phai nhap ma captcha.";
        }
        return "Mat khau khong chinh xac. Tu lan dang nhap sau ban phai nhap ma captcha; con "
                + remainingAttempts(user) + " lan thu truoc khi tai khoan bi khoa tam.";
    }

    /** Dang nhap thanh cong: xoa bo dem va khoa, ghi nhan lan dang nhap cuoi. */
    public void recordSuccess(String userId) {
        mongoTemplate.updateFirst(byId(userId),
                new Update().set("failedLoginAttempts", 0).unset("lockedUntil").set("lastLoginAt", Instant.now()),
                User.class);
    }

    /** Mo khoa tam (dat lai mat khau, admin mo khoa). */
    public void clear(String userId) {
        mongoTemplate.updateFirst(byId(userId),
                new Update().set("failedLoginAttempts", 0).unset("lockedUntil"), User.class);
    }

    public int remainingAttempts(User user) {
        return Math.max(0, props.lockout().maxFailedAttempts() - (user == null ? 0 : user.getFailedLoginAttempts()));
    }

    /** 429 "tai khoan tam thoi bi khoa" voi thoi gian con lai. */
    public TooManyRequestsException lockedException(User user) {
        long seconds = Math.max(1, Duration.between(Instant.now(), user.getLockedUntil()).toSeconds());
        long minutes = (seconds + 59) / 60;
        return new TooManyRequestsException("ACCOUNT_TEMPORARILY_LOCKED",
                "Tai khoan tam thoi bi khoa vi nhap sai mat khau nhieu lan. Vui long thu lai sau " + minutes
                        + " phut.", seconds);
    }

    private static Query byId(String userId) {
        return new Query(Criteria.where("_id").is(new ObjectId(userId)));
    }
}
