package com.dineaura.auth.otp;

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
