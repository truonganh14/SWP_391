package com.dineaura.user;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

@Getter
@Setter
@Document("users")
public class User extends BaseDocument {
    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_INACTIVE = "inactive";
    public static final String STATUS_BANNED = "banned";

    @Indexed(unique = true)
    private String email;

    @JsonIgnore
    private String password;

    private String name;
    private String phone;
    private String avatar;
    private Role role;
    private String status = STATUS_ACTIVE;
    private boolean isVerified;
    private boolean isFirstLogin;

    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    // WF1: khoa tam khi nhap sai mat khau nhieu lan.
    @JsonIgnore
    private int failedLoginAttempts;
    @JsonIgnore
    private Instant lockedUntil;

    // WF1: token cap truoc moc nay bi vo hieu (dang xuat, doi / dat lai mat khau, admin khoa tai khoan).
    @JsonIgnore
    private Instant tokensValidAfter;

    private Instant lastLoginAt;

    public boolean accountActive() {
        return STATUS_ACTIVE.equalsIgnoreCase(status);
    }

    public boolean temporarilyLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    /** issuedAt cua JWT tinh theo giay, nen so sanh theo giay. */
    public boolean tokenRevoked(Instant issuedAt) {
        return tokensValidAfter != null && issuedAt != null
                && issuedAt.getEpochSecond() < tokensValidAfter.getEpochSecond();
    }
}
