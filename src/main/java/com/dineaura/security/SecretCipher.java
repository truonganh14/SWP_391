package com.dineaura.security;

import com.dineaura.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Ma hoa bi mat luu trong DB (token webhook Casso cua tai khoan ngan hang). Cung dinh dang voi backend Express cu
 * (AES-256-GCM, iv 12 byte, tag 16 byte, ba gia tri deu o dang hex) nen doc duoc du lieu da luu bang
 * {@code CASSO_MASTER_KEY} cu.
 *
 * <p>Khoa lay tu {@code CASSO_MASTER_KEY} (64 ky tu hex). De trong thi dung SHA-256 cua JWT secret de chay dev;
 * khi deploy hay dat {@code CASSO_MASTER_KEY} rieng va KHONG doi sau khi da luu du lieu (doi khoa = khong giai ma lai duoc).
 */
@Component
public class SecretCipher {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(@Value("${app.casso.master-key:}") String masterKey,
                        @Value("${app.jwt.secret:}") String jwtSecret) {
        byte[] raw;
        if (masterKey != null && masterKey.matches("[0-9a-fA-F]{64}")) {
            raw = HexFormat.of().parseHex(masterKey);
        } else {
            raw = sha256(jwtSecret == null ? "" : jwtSecret);
        }
        this.key = new SecretKeySpec(raw, "AES");
    }

    /** Ket qua ma hoa; ca ba truong luu vao BankAccount (cassoSecretToken, iv, authTag). */
    public record Sealed(String encrypted, String iv, String tag) {
    }

    public Sealed encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] out = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            int split = out.length - TAG_BITS / 8;   // JCE tra ve ciphertext || tag
            HexFormat hex = HexFormat.of();
            return new Sealed(hex.formatHex(Arrays.copyOfRange(out, 0, split)), hex.formatHex(iv),
                    hex.formatHex(Arrays.copyOfRange(out, split, out.length)));
        } catch (GeneralSecurityException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ENCRYPTION_FAILED",
                    "Khong the ma hoa thong tin bao mat.");
        }
    }

    public String decrypt(String encrypted, String iv, String tag) {
        try {
            HexFormat hex = HexFormat.of();
            byte[] cipherText = hex.parseHex(encrypted);
            byte[] tagBytes = hex.parseHex(tag);
            byte[] joined = new byte[cipherText.length + tagBytes.length];
            System.arraycopy(cipherText, 0, joined, 0, cipherText.length);
            System.arraycopy(tagBytes, 0, joined, cipherText.length, tagBytes.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, hex.parseHex(iv)));
            return new String(cipher.doFinal(joined), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DECRYPTION_FAILED",
                    "Khong the giai ma thong tin bao mat (sai khoa?).");
        }
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
