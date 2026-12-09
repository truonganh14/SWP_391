package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/**
 * Mot refresh token da phat hanh (nhan dien bang jti). Hai trang thai ket thuc khac nhau:
 * {@code rotatedAt} = da doi lay token moi (cho phep dung lai trong thoi gian ngan vi frontend hay refresh song song);
 * {@code revokedAt} = bi thu hoi (dang xuat, doi mat khau, khoa tai khoan, nghi bi danh cap) - khong dung lai duoc.
 */
@Getter
@Setter
@Document("refresh_tokens")
public class RefreshSession extends BaseDocument {
    @Indexed(unique = true)
    private String jti;

    @Indexed
    @Field(targetType = FieldType.OBJECT_ID)
    private String userId;

    /** MongoDB tu xoa ban ghi khi het han (TTL index). */
    @Indexed(expireAfter = "0s")
    private Instant expiresAt;

    private Instant rotatedAt;
    private Instant revokedAt;
}
