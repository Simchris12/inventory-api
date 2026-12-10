package com.cristofer.inventory.config;

import com.cristofer.inventory.model.User;
import com.cristofer.inventory.model.enums.Role;
import com.cristofer.inventory.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminDataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.username}")
    private String adminUsername;

    @Value("${app.admin.email}")
    private String adminEmail;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        // Skip creation if no admin password is provided in the environment
        if (adminPassword == null || adminPassword.isBlank()) {
            log.warn("Default admin user creation skipped: ADMIN_PASSWORD is not configured.");
            return;
        }

        // Prevent duplicate creation on subsequent application restarts
        if (userRepository.existsByUsername(adminUsername) || userRepository.existsByEmail(adminEmail)) {
            log.info("Default admin user already exists. Skipping initialization.");
            return;
        }

        User adminUser = User.builder()
                .username(adminUsername)
                .email(adminEmail)
                .password(passwordEncoder.encode(adminPassword))
                .role(Role.ADMIN)
                .build();

        userRepository.save(adminUser);
        log.info("Default admin user '{}' created successfully.", adminUsername);
    }
}