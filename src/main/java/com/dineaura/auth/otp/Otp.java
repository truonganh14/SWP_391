package com.dineaura.auth.otp;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** Ma OTP dang hieu luc. Chi luu hash; MongoDB tu xoa khi qua expiresAt (TTL index). */
@Getter
@Setter
@Document("otps")
@CompoundIndex(name = "email_purpose", def = "{'email': 1, 'purpose': 1}", unique = true)
public class Otp extends BaseDocument {
    private String email;
    private OtpPurpose purpose;

    @JsonIgnore
    private String codeHash;

    private int attempts;
    private Instant sentAt;

    @Indexed(expireAfter = "0s")
    private Instant expiresAt;
}
