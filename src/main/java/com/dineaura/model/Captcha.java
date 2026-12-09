package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Mot captcha dang cho nguoi dung giai. Chi song vai phut, chi duoc thu mot lan (xoa ngay khi kiem tra, dung hay sai
 * deu xoa) va khong chua gi nhay cam, nen luu thang dap an. MongoDB tu xoa ban ghi qua han (TTL index).
 */
@Getter
@Setter
@Document("captchas")
public class Captcha {
    @Id
    private String id;

    /** Dap an viet hoa, khong dau cach. */
    private String answer;

    @Indexed(expireAfter = "0s")
    private Instant expiresAt;
}
