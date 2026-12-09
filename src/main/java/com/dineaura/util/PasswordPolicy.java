package com.dineaura.util;

/** Quy dinh mat khau dung chung cho dang ky, dat lai, doi mat khau, tao nhan vien. */
public final class PasswordPolicy {
    private PasswordPolicy() {
    }

    public static final int MIN_LENGTH = 8;
    /** BCrypt chi dung 72 byte dau tien nen gioi han o day de khong co mat khau "cat ngam". */
    public static final int MAX_LENGTH = 72;
    public static final String PATTERN = "^(?=.*[A-Za-z])(?=.*\\d).+$";
    public static final String MESSAGE = "phai co it nhat 8 ky tu, gom ca chu va so";
}
