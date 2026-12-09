package com.dineaura.service;

import com.dineaura.config.AppProperties;
import com.dineaura.exception.ApiException;
import com.dineaura.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;

@Service
public class JwtService {
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";
    private static final String ISSUED_AT_MS = "iatMs";

    private final SecretKey key;
    private final AppProperties.Jwt cfg;

    public JwtService(AppProperties props) {
        this.cfg = props.jwt();
        byte[] bytes = cfg.secret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET phai dai it nhat 32 ky tu.");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    public String accessToken(User user) {
        return Jwts.builder()
                .subject(user.getId())
                .claim("type", TYPE_ACCESS)
                .claim("role", user.getRole() == null ? null : user.getRole().name())
                .claim("email", user.getEmail())
                .claim("restaurantId", user.getRestaurantId())
                .claim("branchId", user.getBranchId())
                .claim(ISSUED_AT_MS, System.currentTimeMillis())
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(cfg.accessTokenTtl())))
                .signWith(key)
                .compact();
    }

    public String refreshToken(User user) {
        return build(user.getId(), TYPE_REFRESH, cfg.refreshTokenTtl());
    }

    private String build(String subject, String type, Duration ttl) {
        return Jwts.builder()
                .subject(subject)
                .id(UUID.randomUUID().toString())
                .claim("type", type)
                .claim(ISSUED_AT_MS, System.currentTimeMillis())
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(ttl)))
                .signWith(key)
                .compact();
    }

    /**
     * Thoi diem cap token, chinh xac toi mili-giay (claim "iat" chuan chi toi giay nen token cap ngay truoc luc doi
     * mat khau / dang xuat moi noi se khong bi thu hoi). Token cu khong co claim nay thi dung "iat".
     */
    public static Date issuedAt(Claims claims) {
        Long millis = claims.get(ISSUED_AT_MS, Long.class);
        return millis != null ? new Date(millis) : claims.getIssuedAt();
    }

    /** Giai ma va kiem tra loai token; sai thi nem ApiException 401. */
    public Claims parse(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (!expectedType.equals(claims.get("type", String.class))) {
                throw ApiException.unauthorized("INVALID_TOKEN", "Token khong hop le.");
            }
            return claims;
        } catch (ExpiredJwtException e) {
            throw ApiException.unauthorized("TOKEN_EXPIRED", "Token da het han.");
        } catch (JwtException | IllegalArgumentException e) {
            throw ApiException.unauthorized("INVALID_TOKEN", "Token khong hop le.");
        }
    }
}
