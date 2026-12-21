package com.flowforge.config;

import com.flowforge.entity.User;
import com.flowforge.enums.Role;
import com.flowforge.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the first ADMIN user from ADMIN_EMAIL / ADMIN_PASSWORD when they are configured. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final FlowForgeProperties props;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        String email = props.getBootstrapAdmin().getEmail();
        String password = props.getBootstrapAdmin().getPassword();
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            return;
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        userRepository.save(User.builder().name("Administrator").email(email.toLowerCase())
                .password(passwordEncoder.encode(password)).role(Role.ADMIN).build());
        log.info("Bootstrap admin user created: {}", email);
    }
}
