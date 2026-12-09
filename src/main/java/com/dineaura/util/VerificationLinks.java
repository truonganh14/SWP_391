package com.dineaura.util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Link xac thuc email gui kem ma OTP: {frontend}/verify?token=... Frontend (viet theo backend Express cu) doc
 * ?token= tu link roi goi POST /auth/verify?token=... Token chi la "email:otp" ma hoa base64url, nen viec kiem
 * tra van di qua OtpService (het han, gioi han so lan thu, dung mot lan) nhu khi nhap OTP bang tay.
 */
public final class VerificationLinks {
    private VerificationLinks() {
    }

    public static String encode(String email, String otp) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((email + ":" + otp).getBytes(StandardCharsets.UTF_8));
    }

    /** Tach token thanh {email, otp}; tra null neu sai dinh dang. */
    public static String[] decode(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            String raw = new String(Base64.getUrlDecoder().decode(token.trim()), StandardCharsets.UTF_8);
            int colon = raw.lastIndexOf(':');
            if (colon <= 0) return null;
            String email = raw.substring(0, colon);
            String otp = raw.substring(colon + 1);
            if (!email.contains("@") || !otp.matches("\\d{6}")) return null;
            return new String[]{email, otp};
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
