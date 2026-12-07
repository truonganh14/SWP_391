package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.RefreshSession;
import com.dineaura.model.User;
import com.dineaura.repository.RefreshSessionRepository;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Quan ly phien dang nhap: refresh token duoc luu trong DB de thu hoi duoc (dang xuat, doi mat khau, khoa
 * tai khoan) va xoay vong (moi lan refresh tra token moi, token cu het tac dung).
 */
@Service
@RequiredArgsConstructor
public class SessionService {
    /** Frontend hay goi refresh song song tu nhieu tab/request; cho phep dung lai token vua xoay trong thoi gian ngan. */
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    private final JwtService jwtService;
    private final RefreshSessionRepository sessionRepository;
    private final MongoTemplate mongoTemplate;

    /** Cap access + refresh token moi cho user va ghi nhan refresh token vao DB. */
    public Map<String, Object> issueTokens(User user) {
        String refreshToken = jwtService.refreshToken(user);
        Claims claims = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
        RefreshSession session = new RefreshSession();
        session.setJti(claims.getId());
        session.setUserId(user.getId());
        session.setExpiresAt(claims.getExpiration().toInstant());
        sessionRepository.save(session);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", jwtService.accessToken(user));
        body.put("refreshToken", refreshToken);
        return body;
    }

    /**
     * Xac thuc va "tieu thu" mot refresh token (se duoc thay bang token moi). Nem 401 neu token khong co trong DB
     * hoac da bi thu hoi. Dung lai token da xoay vong (ngoai thoi gian ngoai le) bi coi la token bi danh cap: thu hoi
     * moi phien cua user.
     */
    public Claims consume(String refreshToken) {
        Claims claims = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
        RefreshSession session = sessionRepository.findByJti(claims.getId())
                .orElseThrow(SessionService::sessionGone);
        if (session.getRevokedAt() != null) {
            throw sessionGone();   // dang xuat / doi mat khau / khoa: khong co thoi gian ngoai le
        }
        Instant now = Instant.now();
        if (session.getRotatedAt() != null) {
            if (session.getRotatedAt().plus(REUSE_GRACE).isAfter(now)) {
                return claims;
            }
            revokeAllRefresh(session.getUserId());
            throw ApiException.unauthorized("REFRESH_TOKEN_REUSED",
                    "Phien dang nhap khong hop le. Vui long dang nhap lai.");
        }
        // Danh dau da xoay vong nguyen tu: hai request cung luc chi mot request "thang", request con lai roi vao
        // thoi gian ngoai le. Khong khop nghia la co nguoi vua xoay vong hoac thu hoi token nay.
        long updated = mongoTemplate.updateFirst(
                new Query(Criteria.where("jti").is(claims.getId()).and("revokedAt").is(null)
                        .and("rotatedAt").is(null)),
                new Update().set("rotatedAt", now), RefreshSession.class).getModifiedCount();
        if (updated == 0 && sessionRepository.findByJti(claims.getId())
                .map(s -> s.getRevokedAt() != null).orElse(true)) {
            throw sessionGone();
        }
        return claims;
    }

    private static ApiException sessionGone() {
        return ApiException.unauthorized("INVALID_TOKEN", "Phien dang nhap khong con hieu luc. Vui long dang nhap lai.");
    }

    /** Dang xuat mot phien. Token sai/het han thi bo qua (dang xuat luon thanh cong). */
    public void revoke(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return;
        try {
            Claims claims = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
            mongoTemplate.updateFirst(new Query(Criteria.where("jti").is(claims.getId()).and("revokedAt").is(null)),
                    new Update().set("revokedAt", Instant.now()), RefreshSession.class);
        } catch (ApiException ignored) {
            // token khong hop le thi khong co gi de thu hoi
        }
    }

    /** Thu hoi moi refresh token con hieu luc cua user. */
    public void revokeAllRefresh(String userId) {
        mongoTemplate.updateMulti(
                new Query(Criteria.where("userId").is(new ObjectId(userId)).and("revokedAt").is(null)),
                new Update().set("revokedAt", Instant.now()), RefreshSession.class);
    }

    /** Dang xuat moi noi: thu hoi moi refresh token VA vo hieu hoa moi access token da cap truoc bay gio. */
    public void terminateAll(String userId) {
        revokeAllRefresh(userId);
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(userId))),
                new Update().set("tokensValidAfter", Instant.now()), User.class);
    }
}
