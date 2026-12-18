package com.dineaura.auth.captcha;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** Captcha dang cho giai. Chi luu hash dap an; dung 1 lan; MongoDB tu xoa khi qua expiresAt (TTL index). */
@Getter
@Setter
@Document("captchas")
public class Captcha extends BaseDocument {
    @JsonIgnore
    private String answerHash;

    @Indexed(expireAfter = "0s")
    private Instant expiresAt;
}
