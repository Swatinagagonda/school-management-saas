package com.schoolmanagement.iam.auth;

import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first platform operator so the system can be signed into.
 *
 * <p><strong>Local profile only.</strong> In production the first operator is
 * created out of band, because a credential that ships with the application is
 * a credential that ends up published.
 *
 * <p>Three safeguards:
 * <ul>
 *   <li>It runs only when {@code BOOTSTRAP_ADMIN_PASSWORD} is set, so there is
 *       no default password to guess.</li>
 *   <li>It does nothing if any platform user already exists, so it cannot
 *       overwrite a real account or reset its password.</li>
 *   <li>It logs the email only. The password is never written to a log.</li>
 * </ul>
 */
@Component
@Profile("local")
public class PlatformAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminBootstrap.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public PlatformAdminBootstrap(UserRepository userRepository,
                                  RoleRepository roleRepository,
                                  PasswordEncoder passwordEncoder,
                                  @Value("${BOOTSTRAP_ADMIN_EMAIL:}") String email,
                                  @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") String password) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.debug("Platform admin bootstrap skipped: BOOTSTRAP_ADMIN_* not configured");
            return;
        }

        if (userRepository.countPlatformUsers() > 0) {
            log.debug("Platform admin bootstrap skipped: a platform user already exists");
            return;
        }

        Role superAdmin = roleRepository.findSystemRoleByCode("SUPER_ADMIN")
                .orElseThrow(() -> new IllegalStateException(
                        "SUPER_ADMIN system role is missing; migration V3 did not run"));

        User admin = new User(null, email, passwordEncoder.encode(password), "Platform", "Administrator");
        admin.addRole(superAdmin);
        admin.setEmailVerifiedAt(java.time.Instant.now());
        userRepository.save(admin);

        // Email only. Never the password.
        log.info("Created first platform administrator: {}", email);
    }
}
