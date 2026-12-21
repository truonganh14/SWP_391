package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Token cho khach tai ban (khong phai tai khoan User). Ky bang cung JWT_SECRET nhung
 * claim "type" = "guest" nen khong dung thay access token cua nhan vien duoc va nguoc lai.
 */
@Service
public class GuestTokenService {
    public static final String TYPE_GUEST = "guest";
    public static final String ROLE_CUSTOMER = "CUSTOMER";
    private static final Duration TTL = Duration.ofHours(12);

    private final SecretKey key;

    // Tao khoa ky token khach tu JWT_SECRET
    public GuestTokenService(AppProperties props) {
        String secret = props.jwt().secret();
        // Giong security.JwtService: JWT_SECRET trong (dev) thi dung khoa tam, token khach het hieu luc khi restart.
        this.key = secret == null || secret.isBlank() ? Jwts.SIG.HS256.key().build()
                : Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // Tao guest token (JWT) cho khach vua nhap ten
    public String generate(Guest guest, boolean seeding) {
        return Jwts.builder()
                .subject(guest.getId())
                .claim("type", TYPE_GUEST)
                .claim("role", ROLE_CUSTOMER)
                .claim("guestId", guest.getId())
                .claim("guestName", guest.getName())
                .claim("sessionId", guest.getSessionId())
                .claim("isSeeding", seeding)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(TTL)))
                .signWith(key)
                .compact();
    }

    /** Thoi diem het han cua token (goi sau khi parse thanh cong). */
    public Instant expiresAt(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload()
                .getExpiration().toInstant();
    }

    // Giai ma guest token -> khach, phien ban; token sai / het han thi loi
    public GuestPrincipal parse(String token) {
        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            // Giong backend cu: token het han hay sai deu bao khach dang ky lai.
            throw ApiException.unauthorized("TOKEN_EXPIRED", "Your token has expired! Please register as guest again!");
        }
        if (!TYPE_GUEST.equals(claims.get("type", String.class))
                || !ROLE_CUSTOMER.equals(claims.get("role", String.class))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "API_FOR_CUSTOMER", "API is only for customer");
        }
        return new GuestPrincipal(
                claims.get("guestId", String.class),
                claims.get("guestName", String.class),
                claims.get("sessionId", String.class),
                Boolean.TRUE.equals(claims.get("isSeeding", Boolean.class)));
    }
}
