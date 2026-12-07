package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.model.enums.Role;
import com.dineaura.util.VerificationLinks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Ham gui email dung chung. Chay bat dong bo (@Async) nen SMTP / Gmail API cham hoac loi khong lam hong request.
 * Thu tu uu tien: (1) Gmail API neu du 3 bien GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / GOOGLE_REFRESH_TOKEN,
 * (2) SMTP neu co spring.mail.host (MAIL_HOST), (3) khong co ca hai thi KHONG gui that, chi ghi noi dung ra log - tien
 * cho dev, nhung nghia la khi deploy phai cau hinh mot trong hai cach, neu khong nguoi dung se khong nhan duoc OTP.
 */
@Slf4j
@Service
public class EmailService {
    private static final String APP = "DineAura";

    /** Khong gui duoc email (Gmail API / SMTP tu choi, mang loi...). Body co them "reason" va "hint". */
    public static final String ERR_SEND_FAILED = "EMAIL_SEND_FAILED";
    /** Chua cau hinh Gmail API / SMTP nen khong the gui email that. */
    public static final String ERR_NOT_CONFIGURED = "EMAIL_NOT_CONFIGURED";

    /**
     * true: chua cau hinh email thi luong dang ky van thanh cong va chi ghi OTP ra log (dev). Mac dinh false: bao loi
     * {@value #ERR_NOT_CONFIGURED} de khong ai tuong da gui ma trong khi thuc ra khong co email nao di.
     */
    @Value("${app.mail.allow-log-only:false}")
    boolean allowLogOnly;

    private final ObjectProvider<JavaMailSender> mailSender;
    private final GmailApiSender gmailApi;
    /** Dia chi "From" do nguoi dung dat (co the rong: Gmail API tu dung tai khoan da cap quyen). */
    private final String configuredFrom;
    private final String from;
    private final boolean smtpConfigured;
    private final String frontendUrl;

    public EmailService(ObjectProvider<JavaMailSender> mailSender,
                        GmailApiSender gmailApi,
                        @Value("${app.mail.from:${spring.mail.username:}}") String configuredFrom,
                        @Value("${spring.mail.host:}") String smtpHost,
                        @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl) {
        this.mailSender = mailSender;
        this.gmailApi = gmailApi;
        this.configuredFrom = configuredFrom == null ? "" : configuredFrom.trim();
        this.from = configuredFrom == null || configuredFrom.isBlank() ? "no-reply@dineaura.local" : configuredFrom;
        // spring.mail.host trong ("${MAIL_HOST:}") van khien Spring Boot tao JavaMailSender, nen phai tu kiem tra.
        this.smtpConfigured = smtpHost != null && !smtpHost.isBlank();
        String url = frontendUrl == null || frontendUrl.isBlank() ? "http://localhost:3000" : frontendUrl.trim();
        this.frontendUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Gui email van ban bat ky. */
    @Async
    public void send(String to, String subject, String body) {
        deliver(to, subject, body);
    }

    /**
     * Gui ma OTP, bat dong bo va "ban roi quen": loi chi ghi log. Dung cho luong khong duoc phep lo viec email co
     * ton tai hay khong (quen mat khau). Luong dang ky / gui lai ma xac thuc dung {@link #sendOtpNow}.
     */
    @Async
    public void sendOtp(String to, OtpPurpose purpose, String code, Duration ttl) {
        deliver(to, otpSubject(purpose), otpBody(to, purpose, code, ttl));
    }

    /**
     * Gui ma OTP DONG BO: gui xong moi tra ve, that bai thi nem {@link ApiException} (errorCode
     * {@value #ERR_SEND_FAILED} kem "reason" / "hint", hoac {@value #ERR_NOT_CONFIGURED} khi chua cau hinh email)
     * de nguoi dung thay ngay ly do thay vi cho mai mot ma khong bao gio toi.
     */
    public void sendOtpNow(String to, OtpPurpose purpose, String code, Duration ttl) {
        deliverOrThrow(to, otpSubject(purpose), otpBody(to, purpose, code, ttl), allowLogOnly);
    }

    private static String otpSubject(OtpPurpose purpose) {
        return "[" + APP + "] Ma OTP " + purpose.label();
    }

    /** Email xac thuc tai khoan co them link bam mot cai la xong (frontend trang /verify?token=...). */
    private String otpBody(String to, OtpPurpose purpose, String code, Duration ttl) {
        return "Xin chao,\n\n"
                + "Ma OTP de " + purpose.label() + " cua ban la: " + code + "\n"
                + "Ma co hieu luc trong " + Math.max(1, ttl.toMinutes()) + " phut. "
                + "Khong chia se ma nay cho bat ky ai.\n\n"
                + (purpose == OtpPurpose.VERIFY_EMAIL
                ? "Hoac bam vao lien ket sau de xac thuc ngay:\n"
                + frontendUrl + "/verify?token=" + VerificationLinks.encode(to, code) + "\n\n"
                : "")
                + "Neu ban khong thuc hien yeu cau nay, hay bo qua email nay.\n\n" + APP;
    }

    /** Gui thong tin dang nhap cho nhan vien vua duoc tao; mat khau tam phai doi ngay lan dang nhap dau. */
    @Async
    public void sendStaffAccount(String to, String name, String restaurantName, Role role, String tempPassword) {
        String body = "Xin chao " + name + ",\n\n"
                + "Ban vua duoc them vao nha hang \"" + restaurantName + "\" voi vai tro " + role.name() + ".\n\n"
                + "Email dang nhap: " + to + "\n"
                + "Mat khau tam thoi: " + tempPassword + "\n\n"
                + "Hay dang nhap va doi mat khau ngay trong lan dang nhap dau tien.\n\n" + APP;
        deliver(to, "[" + APP + "] Tai khoan cua ban tai " + restaurantName, body);
    }

    /** Duong gui bat dong bo: moi loi chi ghi log (da duoc {@link #deliverOrThrow} ghi), khong lam hong request. */
    private void deliver(String to, String subject, String body) {
        try {
            deliverOrThrow(to, subject, body, true);
        } catch (ApiException e) {
            // Da ghi log o tren; nguoi dung co the bam "gui lai ma".
        } catch (RuntimeException e) {
            log.error("Gui email toi {} that bai ngoai du kien: {}", to, e.toString());
        }
    }

    /**
     * Gui that bang kenh dang cau hinh, that bai thi nem {@link ApiException}. {@code logOnlyOk}: chua cau hinh kenh nao
     * thi chi ghi noi dung email ra log (tien cho dev) thay vi bao loi.
     */
    private void deliverOrThrow(String to, String subject, String body, boolean logOnlyOk) {
        if (gmailApi != null && gmailApi.isConfigured()) {
            try {
                gmailApi.send(configuredFrom, to, subject, body);
                log.info("Da gui email toi {}: {} (Gmail API)", to, subject);
                return;
            } catch (GmailApiSender.GmailApiException e) {
                log.error("Gui email toi {} that bai (Gmail API): {}. {}", to, e.getMessage(), e.hint());
                throw sendFailed("Gmail API", e.getMessage(), e.hint());
            } catch (RuntimeException e) {
                log.error("Gui email toi {} that bai (Gmail API): {}", to, e.toString());
                throw sendFailed("Gmail API", e.toString(), "Kiem tra ket noi mang cua may chu backend.");
            }
        }
        JavaMailSender sender = smtpConfigured ? mailSender.getIfAvailable() : null;
        if (sender == null) {
            if (logOnlyOk) {
                log.warn("Chua cau hinh gui email (MAIL_HOST hoac GOOGLE_CLIENT_ID/SECRET/REFRESH_TOKEN): khong gui that. "
                        + "Email toi {}\n--- {}\n{}\n---", to, subject, body);
                return;
            }
            log.error("Khong gui duoc email toi {}: chua cau hinh gui email ({})", to, notConfiguredReason());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ERR_NOT_CONFIGURED,
                    "He thong chua cau hinh gui email nen khong gui duoc ma xac thuc.")
                    .with("reason", notConfiguredReason())
                    .with("hint", "Dien du GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, GOOGLE_REFRESH_TOKEN (hoac MAIL_HOST, "
                            + "MAIL_USERNAME, MAIL_PASSWORD) trong file .env roi khoi dong lai backend.");
        }
        String missingCredentials = missingSmtpCredentials(sender);
        if (missingCredentials != null) {
            // JavaMail chi bao "failed to connect, no password specified?" - kho hieu; noi thang la dang trong.
            log.error("Khong gui duoc email toi {}: {} dang TRONG (backend khong doc thay gia tri nao trong .env).",
                    to, missingCredentials);
            throw sendFailed("SMTP", missingCredentials + " dang trong: backend khong doc duoc gia tri nao.",
                    "Dien " + missingCredentials + " trong file .env, bam Ctrl+S de LUU file xuong o dia roi khoi dong "
                            + "lai backend.");
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            log.info("Da gui email toi {}: {}", to, subject);
        } catch (MailException e) {
            log.error("Gui email toi {} that bai: {}", to, e.getMessage());
            throw sendFailed("SMTP", e.getMessage(),
                    "Kiem tra MAIL_HOST, MAIL_PORT, MAIL_USERNAME va MAIL_PASSWORD (Gmail can Mat khau ung dung, "
                            + "khong phai mat khau dang nhap).");
        }
    }

    /**
     * Ten cac bien SMTP dang trong (vd "MAIL_USERNAME va MAIL_PASSWORD"), hoac null neu da du. Cau hinh luon bat
     * mail.smtp.auth nen thieu tai khoan / mat khau thi khong the gui duoc - thuong do chua LUU file .env.
     */
    public static String missingSmtpCredentials(JavaMailSender sender) {
        if (!(sender instanceof JavaMailSenderImpl impl)) return null;
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (impl.getUsername() == null || impl.getUsername().isBlank()) missing.add("MAIL_USERNAME");
        if (impl.getPassword() == null || impl.getPassword().isBlank()) missing.add("MAIL_PASSWORD");
        return missing.isEmpty() ? null : String.join(" va ", missing);
    }

    private String notConfiguredReason() {
        if (gmailApi != null && gmailApi.isPartiallyConfigured()) {
            return "File .env dang thieu " + String.join(", ", gmailApi.missing()) + " (can du ca 3 bien GOOGLE_*).";
        }
        return "Khong co GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / GOOGLE_REFRESH_TOKEN va cung khong co MAIL_HOST.";
    }

    private static ApiException sendFailed(String channel, String reason, String hint) {
        String shortReason = reason == null ? "" : reason.length() > 300 ? reason.substring(0, 300) + "..." : reason;
        return new ApiException(HttpStatus.BAD_GATEWAY, ERR_SEND_FAILED,
                "Khong gui duoc email xac thuc qua " + channel + ".")
                .with("reason", shortReason)
                .with("hint", hint == null ? "" : hint);
    }
}
