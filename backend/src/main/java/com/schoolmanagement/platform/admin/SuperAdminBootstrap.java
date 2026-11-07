package com.schoolmanagement.platform.admin;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Makes the first Super Admin account (owner, 2026-11-07), once: when
 * SUPER_ADMIN_EMAIL and SUPER_ADMIN_PASSWORD are set and no Super Admin
 * exists yet. The account belongs to no school, holds only platform:manage,
 * and must change its password at the first sign-in. With a Super Admin
 * already there, or the two values empty, it does nothing.
 */
@Component
public class SuperAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrap.class);
    private static final String ROLE = "SUPER_ADMIN";

    @PersistenceContext
    private EntityManager entityManager;

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public SuperAdminBootstrap(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder,
                               @Value("${app.platform.super-admin-email:}") String email,
                               @Value("${app.platform.super-admin-password:}") String password) {
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        this.password = password == null ? "" : password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isEmpty() || password.isEmpty()) {
            return;
        }
        Long existing = entityManager.createQuery(
                        "select count(u) from User u join u.roles r where u.schoolId is null and r.code = :role", Long.class)
                .setParameter("role", ROLE)
                .getSingleResult();
        if (existing > 0) {
            return;
        }
        if (password.length() < 12) {
            log.warn("SUPER_ADMIN_PASSWORD is shorter than 12 characters; no Super Admin was made.");
            return;
        }
        var role = roles.findSystemRoleByCode(ROLE)
                .orElseThrow(() -> new IllegalStateException("SUPER_ADMIN system role is missing; migration V3 did not run"));
        User admin = new User(null, email, passwordEncoder.encode(password), "Super", "Admin");
        admin.addRole(role);
        admin.setMustChangePassword(true);
        users.save(admin);
        log.info("Made the first Super Admin account ({}). Remove SUPER_ADMIN_PASSWORD from .env now.", email);
    }
}
