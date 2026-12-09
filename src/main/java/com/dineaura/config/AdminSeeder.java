package com.dineaura.config;

import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Tao tai khoan Super Admin (role ADMIN) luc khoi dong, vi signup chi tao OWNER.
 * Chi chay khi dat ca ADMIN_EMAIL va ADMIN_PASSWORD (khong co mat khau mac dinh trong code).
 * Khong bao gio sua mat khau hay nang quyen mot tai khoan da ton tai.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${ADMIN_EMAIL:}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    @Value("${ADMIN_NAME:Super Admin}")
    private String adminName;

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            log.info("ADMIN_EMAIL / ADMIN_PASSWORD chua dat: bo qua tao Super Admin.");
            return;
        }
        if (adminPassword.length() < MIN_PASSWORD_LENGTH) {
            log.warn("ADMIN_PASSWORD phai co it nhat {} ky tu: bo qua tao Super Admin.", MIN_PASSWORD_LENGTH);
            return;
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        var existing = userRepository.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            if (existing.get().getRole() != Role.ADMIN) {
                log.warn("Email {} da ton tai voi role {}: khong tu dong nang thanh ADMIN.", email,
                        existing.get().getRole());
            }
            return;
        }
        User admin = new User();
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setName(adminName.isBlank() ? "Super Admin" : adminName.trim());
        admin.setRole(Role.ADMIN);
        admin.setIsVerified(true);
        userRepository.save(admin);
        log.info("Da tao tai khoan Super Admin: {}", email);
    }
}
