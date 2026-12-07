package com.dineaura.config;

import com.dineaura.service.GmailApiSender;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Luc khoi dong, bao ngay trong console xem email co gui that duoc khong, de khong phai doi den khi co nguoi dang ky
 * moi biet OTP khong toi hop thu:
 * <ul>
 *   <li>Du 3 bien GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / GOOGLE_REFRESH_TOKEN: thu doi refresh token lay access
 *       token cua Gmail API va bao OK hoac ly do that bai (sai secret, token het han, thieu quyen gui thu...).</li>
 *   <li>Chua dat MAIL_HOST (va khong co Gmail API): canh bao ro rang - OTP, link xac thuc, mat khau tam CHI in ra
 *       log.</li>
 *   <li>Da dat: thu ket noi + dang nhap SMTP va bao OK hoac ly do that bai (sai mat khau ung dung, sai cong...).</li>
 * </ul>
 * Chay bat dong bo, khong bao gio lam hong hay lam cham viec khoi dong.
 */
@Slf4j
@Component
public class MailStartupCheck {
    private final ObjectProvider<JavaMailSender> mailSender;
    private final GmailApiSender gmailApi;
    private final String host;
    private final String port;
    private final String from;

    public MailStartupCheck(ObjectProvider<JavaMailSender> mailSender,
                            GmailApiSender gmailApi,
                            @Value("${spring.mail.host:}") String host,
                            @Value("${spring.mail.port:587}") String port,
                            @Value("${app.mail.from:${spring.mail.username:}}") String from) {
        this.mailSender = mailSender;
        this.gmailApi = gmailApi;
        this.host = host == null ? "" : host.trim();
        this.port = port;
        this.from = from;
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void check() {
        if (gmailApi != null && gmailApi.isConfigured()) {
            checkGmailApi();
            return;
        }
        // Chi canh bao khi KHONG co SMTP de du phong: neu da dat MAIL_HOST thi chi co GOOGLE_CLIENT_ID/SECRET (dung cho
        // nut "Tiep tuc voi Google") la cau hinh binh thuong, khong phai thieu sot.
        if (host.isBlank() && gmailApi != null && gmailApi.isPartiallyConfigured()) {
            log.warn("Email: .env dang THIEU {} nen chua dung duoc Gmail API (can du ca 3 bien GOOGLE_CLIENT_ID, "
                    + "GOOGLE_CLIENT_SECRET, GOOGLE_REFRESH_TOKEN).", String.join(", ", gmailApi.missing()));
        }
        if (host.isBlank()) {
            log.warn("""

                    ============================================================================
                    EMAIL CHUA DUOC CAU HINH (khong co GOOGLE_* va MAIL_HOST trong)
                    Ma OTP, link xac thuc email, mat khau tam cua nhan vien KHONG duoc gui toi hop thu
                    nguoi dung. Dang ky / gui lai ma xac thuc se bao loi EMAIL_NOT_CONFIGURED (de bo qua
                    khi dev: MAIL_ALLOW_LOG_ONLY=true, OTP khi do chi in ra log). De gui that, dat MOT
                    trong hai cach trong file .env roi khoi dong lai backend:
                      Cach 1 - Gmail API (OAuth2): dien du 3 bien
                        GOOGLE_CLIENT_ID=<Client ID cua OAuth client>
                        GOOGLE_CLIENT_SECRET=<Client secret>
                        GOOGLE_REFRESH_TOKEN=<lay o developers.google.com/oauthplayground, scope gmail.send>
                      Cach 2 - SMTP (Gmail App Password):
                        MAIL_HOST=smtp.gmail.com
                        MAIL_PORT=587
                        MAIL_USERNAME=<dia chi Gmail dung de gui>
                        MAIL_PASSWORD=<Mat khau ung dung 16 ky tu (App Password), khong phai mat khau Gmail>
                    ============================================================================""");
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (!(sender instanceof JavaMailSenderImpl impl)) {
            log.info("Email: dung SMTP {}:{} (khong kiem tra truoc duoc ket noi).", host, port);
            return;
        }
        String missingCredentials = com.dineaura.service.EmailService.missingSmtpCredentials(impl);
        if (missingCredentials != null) {
            log.error("Email: SMTP {}:{} chua dung duoc vi {} dang TRONG - backend khong doc thay gia tri nao trong "
                    + "file .env. Hay dien, bam Ctrl+S de LUU file .env xuong o dia roi khoi dong lai backend.",
                    host, port, missingCredentials);
            return;
        }
        try {
            impl.testConnection();
            log.info("Email: ket noi SMTP {}:{} thanh cong. OTP, link xac thuc, mat khau tam se duoc gui that toi "
                    + "hop thu cua nguoi dung (From: {}).", host, port, from.isBlank() ? "(mac dinh)" : from);
        } catch (MessagingException e) {
            log.error("Email: KHONG dung duoc SMTP {}:{} - {}. {}", host, port, e.getMessage(), hint(e));
        } catch (RuntimeException e) {
            log.error("Email: loi khi kiem tra SMTP {}:{} - {}", host, port, e.toString());
        }
    }

    private void checkGmailApi() {
        try {
            gmailApi.verify();
            log.info("Email: Gmail API san sang (da lay duoc access token tu GOOGLE_REFRESH_TOKEN). OTP, link xac "
                    + "thuc, mat khau tam se duoc gui that toi hop thu cua nguoi dung (From: {}).",
                    from.isBlank() ? "tai khoan Gmail da cap quyen" : from);
        } catch (GmailApiSender.GmailApiException e) {
            log.error("Email: KHONG dung duoc Gmail API - {}. {}", e.getMessage(), e.hint());
        } catch (RuntimeException e) {
            log.error("Email: loi khi kiem tra Gmail API - {}", e.toString());
        }
    }

    static String hint(MessagingException e) {
        if (e instanceof AuthenticationFailedException) {
            return "Sai MAIL_USERNAME / MAIL_PASSWORD. Gmail: bat xac thuc 2 buoc roi tao \"Mat khau ung dung\" "
                    + "(App Password), KHONG dung mat khau dang nhap Gmail.";
        }
        return "Kiem tra MAIL_HOST / MAIL_PORT (Gmail: smtp.gmail.com cong 587), ket noi mang va tuong lua.";
    }
}
