package com.dineaura.model;

import com.dineaura.model.enums.OtpPurpose;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** Ma OTP da gui. Chi luu hash cua ma; MongoDB tu xoa ban ghi khi qua expiresAt (TTL index). */
@Getter
@Setter
@Document("otps")
@CompoundIndex(name = "email_purpose", def = "{'email': 1, 'purpose': 1}", unique = true)
public class Otp extends BaseDocument {
    private String email;
    private OtpPurpose purpose;

    @JsonIgnore
    private String codeHash;

    /** So lan da thu nhap ma nay. */
    private int attempts;

    private Instant sentAt;

    @Indexed(expireAfter = "0s")
    private Instant expiresAt;
}
