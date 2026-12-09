package com.dineaura.mail;

import com.dineaura.common.ApiException;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

/**
 * WF1 - Ham gui email dung chung cho ca nhom (WF5 dung de gui hoa don).
 *
 * <pre>
 * emailService.send(to, "Hoa don #123", "&lt;p&gt;...&lt;/p&gt;");
 * </pre>
 *
 * Chua cau hinh SMTP (MAIL_HOST rong) thi KHONG gui ma ghi noi dung ra log, de demo / test duoc khong can tai khoan mail.
 */
@Slf4j
@Service
public class EmailService {
    private final ObjectProvider<JavaMailSender> sender;
    private final String host;
    private final String from;

    public EmailService(ObjectProvider<JavaMailSender> sender,
                        @Value("${spring.mail.host:}") String host,
                        @Value("${app.mail.from:DineAura <no-reply@dineaura.local>}") String from) {
        this.sender = sender;
        this.host = host;
        this.from = from;
    }

    public boolean configured() {
        return host != null && !host.isBlank() && sender.getIfAvailable() != null;
    }

    /** Gui email HTML. Loi SMTP thi nem 503 EMAIL_SEND_FAILED. */
    public void send(String to, String subject, String html) {
        if (!configured()) {
            log.warn("[MAIL chua cau hinh - chi ghi log] to={} subject={}\n{}", to, subject, html);
            return;
        }
        try {
            var message = sender.getObject().createMimeMessage();
            var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.getObject().send(message);
        } catch (MailException | MessagingException e) {
            log.error("Gui email that bai toi {}: {}", to, e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED",
                    "Khong gui duoc email. Vui long thu lai sau.");
        }
    }

    /** Email chua ma OTP (xac thuc email, dat lai mat khau). */
    public void sendOtp(String to, String purpose, String code, long ttlMinutes) {
        String html = """
                <div style="font-family:Arial,sans-serif;font-size:15px">
                  <p>Ma %s cua ban tai DineAura:</p>
                  <p style="font-size:28px;font-weight:bold;letter-spacing:6px">%s</p>
                  <p>Ma co hieu luc trong %d phut. Khong chia se ma nay cho bat ky ai.</p>
                </div>
                """.formatted(HtmlUtils.htmlEscape(purpose), code, ttlMinutes);
        send(to, "DineAura - Ma " + purpose + ": " + code, html);
    }
}
