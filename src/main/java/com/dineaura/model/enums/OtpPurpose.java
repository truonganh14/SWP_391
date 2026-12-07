package com.dineaura.model.enums;

/** Muc dich cua ma OTP. Moi (email, muc dich) chi co mot ma hieu luc tai mot thoi diem. */
public enum OtpPurpose {
    VERIFY_EMAIL("xac thuc email"),
    RESET_PASSWORD("dat lai mat khau");

    private final String label;

    OtpPurpose(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
