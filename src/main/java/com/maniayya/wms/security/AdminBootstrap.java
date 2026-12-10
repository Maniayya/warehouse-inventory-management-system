package com.maniayya.wms.security;

import com.maniayya.wms.user.UserRepository;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Nobody can create users without being an admin, so the very first admin has to come from
 * somewhere. When the users table is empty and a password is configured, create it here.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecurityProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }
        String password = properties.adminPassword();
        if (password == null || password.isBlank()) {
            log.warn("No users exist and ADMIN_PASSWORD is not set: nobody will be able to log in");
            return;
        }
        User admin = new User();
        admin.setUsername(properties.adminUsername());
        admin.setEmail(properties.adminUsername() + "@wms.local");
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);
        log.info("Created first admin user '{}'", admin.getUsername());
    }
}
