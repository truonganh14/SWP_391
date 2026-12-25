package com.dineaura.security;

import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;

@Slf4j
@Service
public class CassoTokenEncryptionService {
    public static final int FORMAT_VERSION = 1;
    private static final int IV_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private static final HexFormat HEX = HexFormat.of();

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public CassoTokenEncryptionService(@Value("${app.casso.master-key:}") String configuredKey) {
        if (configuredKey == null || configuredKey.isEmpty()) {
            key = null;
            log.warn("CASSO_MASTER_KEY is missing. Casso token operations are disabled.");
        } else {
            if (configuredKey.length() != 64) throw invalidKey();
            try {
                key = new SecretKeySpec(HEX.parseHex(configuredKey), "AES");
            } catch (IllegalArgumentException ex) {
                throw invalidKey();
            }
        }
    }

    // Mã hóa token Casso bằng thuật toán AES-GCM trước khi lưu vào cơ sở dữ liệu
    public EncryptedToken encrypt(String token) {
        if (token == null || token.isBlank() || token.length() > 4096
                || token.codePoints().anyMatch(Character::isISOControl)) {
            throw ApiException.badRequest("INVALID_CASSO_TOKEN", "Casso token is invalid.");
        }
        requireKey();
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            byte[] ciphertextAndTag = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(token.getBytes(StandardCharsets.UTF_8));
            int split = ciphertextAndTag.length - TAG_BYTES;
            return new EncryptedToken(HEX.formatHex(ciphertextAndTag, 0, split), HEX.formatHex(iv),
                    HEX.formatHex(ciphertextAndTag, split, ciphertextAndTag.length));
        } catch (GeneralSecurityException ex) {
            log.error("Casso token encryption failed.");
            throw cryptoError();
        }
    }

    // Giải mã token Casso đã lưu từ tài khoản ngân hàng
    // Internal use only. The caller must resolve and validate the tenant before loading this account.
    public String decrypt(BankAccount account) {
        requireKey();
        if (!hasEncryptedToken(account)) {
            log.warn("Casso token has unsupported or incomplete encryption metadata.");
            throw cryptoError();
        }
        try {
            byte[] iv = HEX.parseHex(account.getIv());
            byte[] tag = HEX.parseHex(account.getAuthTag());
            byte[] ciphertext = HEX.parseHex(account.getCassoSecretToken());
            byte[] ciphertextAndTag = Arrays.copyOf(ciphertext, ciphertext.length + TAG_BYTES);
            System.arraycopy(tag, 0, ciphertextAndTag, ciphertext.length, TAG_BYTES);
            return new String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(ciphertextAndTag), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            log.warn("Casso token authentication failed.");
            throw cryptoError();
        }
    }

    // Kiểm tra tài khoản ngân hàng đã có đủ dữ liệu token Casso mã hóa hợp lệ chưa
    public static boolean hasEncryptedToken(BankAccount account) {
        return account != null && (account.getCassoEncryptionVersion() == null
                || account.getCassoEncryptionVersion() == FORMAT_VERSION)
                && isHex(account.getIv(), IV_BYTES * 2) && isHex(account.getAuthTag(), TAG_BYTES * 2)
                && account.getCassoSecretToken() != null && !account.getCassoSecretToken().isEmpty()
                && isHex(account.getCassoSecretToken(), account.getCassoSecretToken().length());
    }

    // Kiểm tra chuỗi có phải là chuỗi hex đúng độ dài chẵn cho trước không
    private static boolean isHex(String value, int length) {
        return value != null && value.length() == length && length % 2 == 0
                && value.chars().allMatch(c -> c <= 127 && Character.digit(c, 16) >= 0);
    }

    // Khởi tạo đối tượng Cipher AES/GCM/NoPadding theo chế độ mã hóa hoặc giải mã
    private Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * 8, iv));
        return cipher;
    }

    // Kiểm tra khóa chủ Casso đã được cấu hình hay chưa
    private void requireKey() {
        if (key == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CASSO_KEY_UNAVAILABLE",
                "Casso token operations are unavailable.");
    }

    // Tạo lỗi cấu hình khi khóa chủ Casso không đủ 64 ký tự hex
    private static IllegalStateException invalidKey() {
        return new IllegalStateException("CASSO_MASTER_KEY must contain exactly 64 hexadecimal characters.");
    }

    // Tạo lỗi hệ thống khi mã hóa hoặc giải mã token Casso thất bại
    private static ApiException cryptoError() {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "CASSO_TOKEN_CRYPTO_ERROR",
                "Unable to process the stored Casso token.");
    }

    public record EncryptedToken(String ciphertext, String iv, String authTag) {
        // Ẩn thông tin token đã mã hóa khi chuyển sang chuỗi
        @Override public String toString() { return "EncryptedToken[redacted]"; }
    }
}
