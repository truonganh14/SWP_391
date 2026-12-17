package com.dineaura.auth.captcha;

import com.dineaura.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * WF1 - Captcha tu sinh (khong dung dich vu ngoai). Anh PNG 5 ky tu de doc (bo 0/O, 1/I/L), dap an khong phan biet
 * hoa thuong, dung dung 1 lan (kiem tra la xoa luon), het han sau {@link #TTL}.
 */
@Service
@RequiredArgsConstructor
public class CaptchaService {
    static final Duration TTL = Duration.ofMinutes(2);
    static final int LENGTH = 5;
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;

    public record Challenge(String captchaId, String image, long expiresInSeconds) {
    }

    /** Tao captcha moi. Tra id + anh (data URL); dap an khong bao gio roi khoi server. */
    public Challenge generate() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < LENGTH; i++) text.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        ensureIndexes();
        Captcha captcha = new Captcha();
        captcha.setAnswerHash(passwordEncoder.encode(text.toString()));
        captcha.setExpiresAt(Instant.now().plus(TTL));
        mongo.insert(captcha);
        return new Challenge(captcha.getId(), "data:image/png;base64," + Base64.getEncoder().encodeToString(render(text.toString())),
                TTL.toSeconds());
    }

    /**
     * Kiem tra va huy captcha (dung 1 lan, ke ca khi sai). Thieu -> CAPTCHA_REQUIRED; sai / het han / da dung -> CAPTCHA_INVALID.
     */
    public void verifyAndConsume(String captchaId, String answer) {
        if (captchaId == null || captchaId.isBlank() || answer == null || answer.isBlank()) {
            throw ApiException.badRequest("CAPTCHA_REQUIRED", "Can giai captcha de tiep tuc.");
        }
        Captcha captcha = ObjectId.isValid(captchaId)
                ? mongo.findAndRemove(query(where("id").is(captchaId)), Captcha.class) : null;
        boolean ok = captcha != null && captcha.getExpiresAt() != null && captcha.getExpiresAt().isAfter(Instant.now())
                && passwordEncoder.matches(answer.trim().toUpperCase(Locale.ROOT), captcha.getAnswerHash());
        if (!ok) throw ApiException.badRequest("CAPTCHA_INVALID", "Captcha khong dung hoac da het han.");
    }

    private void ensureIndexes() {
        var resolver = new MongoPersistentEntityIndexResolver(mongo.getConverter().getMappingContext());
        var ops = mongo.indexOps(Captcha.class);
        resolver.resolveIndexFor(Captcha.class).forEach(ops::ensureIndex);
    }

    static byte[] render(String text) {
        int w = 170, h = 56;
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(247, 243, 238));
            g.fillRect(0, 0, w, h);
            for (int i = 0; i < 7; i++) { // nhieu: duong cat ngang
                g.setColor(new Color(150 + RANDOM.nextInt(80), 150 + RANDOM.nextInt(80), 150 + RANDOM.nextInt(80)));
                g.drawLine(RANDOM.nextInt(w), RANDOM.nextInt(h), RANDOM.nextInt(w), RANDOM.nextInt(h));
            }
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
            int step = w / (text.length() + 1);
            for (int i = 0; i < text.length(); i++) {
                g.setColor(new Color(20 + RANDOM.nextInt(110), 20 + RANDOM.nextInt(80), 20 + RANDOM.nextInt(110)));
                AffineTransform original = g.getTransform();
                g.rotate(Math.toRadians(RANDOM.nextInt(41) - 20), step * (i + 1) + 8, h / 2.0);
                g.drawString(String.valueOf(text.charAt(i)), step * (i + 1) - 4 + RANDOM.nextInt(5), 38 + RANDOM.nextInt(8));
                g.setTransform(original);
            }
            for (int i = 0; i < 90; i++) { // nhieu: cham
                g.setColor(new Color(RANDOM.nextInt(200), RANDOM.nextInt(200), RANDOM.nextInt(200)));
                g.fillRect(RANDOM.nextInt(w), RANDOM.nextInt(h), 2, 2);
            }
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Khong tao duoc anh captcha", e);
        }
    }
}
