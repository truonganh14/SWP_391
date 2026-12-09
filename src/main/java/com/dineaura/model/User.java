package com.dineaura.model;

import com.dineaura.model.enums.Role;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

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

    /** "sub" cua tai khoan Google da lien ket (dang nhap bang Google); khong tra ve client. */
    @JsonIgnore
    private String googleId;

    private Role role;
    private String status = STATUS_ACTIVE;
    // Boolean (khong phai boolean): Lombok luon sinh getIsVerified()/setIsVerified() cho kieu Boolean, nen IDE (VS Code
    // khong doc duoc lombok.config) va Maven hieu giong nhau. Mac dinh false de tai khoan cu thieu truong van chay dung.
    private Boolean isVerified = false;
    private Boolean isFirstLogin = false;

    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    /** So lan nhap sai mat khau lien tiep; dat ve 0 khi dang nhap dung hoac het thoi gian khoa. */
    private int failedLoginAttempts;

    /** Khoa tam (nhap sai nhieu lan) den thoi diem nay. */
    private Instant lockedUntil;

    private Instant lastLoginAt;

    /** Access/refresh token cap truoc moc nay bi coi la da thu hoi (doi mat khau, dang xuat moi noi). */
    private Instant tokensValidAfter;

    public boolean accountActive() {
        return STATUS_ACTIVE.equalsIgnoreCase(status);
    }

    public boolean temporarilyLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /**
     * Token cap luc {@code issuedAt} co bi thu hoi khong (cap truoc {@code tokensValidAfter}). So sanh theo
     * mili-giay (Mongo luu toi mili-giay); token cap sau do, ke ca ngay sau khi doi mat khau, van hop le.
     */
    public boolean tokenRevoked(Date issuedAt) {
        if (tokensValidAfter == null || issuedAt == null) return false;
        return issuedAt.toInstant().isBefore(tokensValidAfter.truncatedTo(ChronoUnit.MILLIS));
    }
}
