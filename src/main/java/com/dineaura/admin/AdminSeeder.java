package com.dineaura.admin;

import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Tao tai khoan ADMIN dau tien khi khoi dong, neu dat ADMIN_EMAIL va ADMIN_PASSWORD trong .env.
 * Khong co mat khau mac dinh trong code. Email da ton tai thi bo qua (khong ghi de).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:}")
    private String email;
    @Value("${app.admin.password:}")
    private String password;
    @Value("${app.admin.name:Super Admin}")
    private String name;

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (email.isBlank() || password.isBlank()) return;
        if (password.length() < 8) {
            log.warn("ADMIN_PASSWORD phai co it nhat 8 ky tu, bo qua tao tai khoan admin.");
            return;
        }
        try {
            String normalized = email.trim().toLowerCase(Locale.ROOT);
            if (users.existsByEmailIgnoreCase(normalized)) return;
            users.ensureIndexes();
            User admin = new User();
            admin.setEmail(normalized);
            admin.setPassword(passwordEncoder.encode(password));
            admin.setName(name);
            admin.setRole(Role.ADMIN);
            admin.setIsVerified(true);
            users.save(admin);
            log.info("Da tao tai khoan ADMIN {}", normalized);
        } catch (RuntimeException e) {
            log.warn("Chua tao duoc tai khoan ADMIN: {}", e.getMessage());
        }
    }
}
