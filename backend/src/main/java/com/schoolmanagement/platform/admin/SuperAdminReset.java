package com.schoolmanagement.platform.admin;

import com.schoolmanagement.iam.token.TokenRevocationService;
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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * A one-time way back into the Super Admin account (owner, 2026-11-07).
 *
 * <p>With {@code SUPER_ADMIN_RESET=<any word>} in .env, the next start moves the
 * Super Admin (the platform account holding SUPER_ADMIN) to the email and
 * password in {@code BOOTSTRAP_ADMIN_EMAIL} and {@code BOOTSTRAP_ADMIN_PASSWORD},
 * clears any lockout and signs out its other sessions.
 *
 * <p>It turns itself off: a SHA-256 fingerprint of the word is kept in
 * platform_settings, and a start with the same word does nothing. Another reset
 * needs a new word. The word and the password are never stored or logged; the
 * log says only that the reset happened, and to which email.
 */
@Component
public class SuperAdminReset implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminReset.class);
    private static final int MIN_PASSWORD = 12;

    @PersistenceContext
    private EntityManager em;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenRevocationService tokens;
    private final String word;
    private final String email;
    private final String password;

    public SuperAdminReset(UserRepository users, PasswordEncoder passwordEncoder, TokenRevocationService tokens,
                           @Value("${SUPER_ADMIN_RESET:}") String word,
                           @Value("${BOOTSTRAP_ADMIN_EMAIL:}") String email,
                           @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.word = word == null ? "" : word.trim();
        this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        this.password = password == null ? "" : password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (word.isEmpty()) {
            return;
        }
        String fingerprint = sha256(word);
        String used = (String) em.createNativeQuery("SELECT super_admin_reset_hash FROM platform_settings WHERE id = 1")
                .getSingleResult();
        if (fingerprint.equals(used)) {
            log.info("Super Admin reset skipped: this SUPER_ADMIN_RESET word was already used. Remove it from .env.");
            return;
        }
        if (!email.matches("[^\\s@]+@[^\\s@]+")) {
            log.warn("Super Admin reset not done: BOOTSTRAP_ADMIN_EMAIL is empty or not an email.");
            return;
        }
        if (password.length() < MIN_PASSWORD) {
            log.warn("Super Admin reset not done: BOOTSTRAP_ADMIN_PASSWORD must be at least {} characters.", MIN_PASSWORD);
            return;
        }
        List<User> admins = em.createQuery("select u from User u join u.roles r where u.schoolId is null"
                + " and r.code = 'SUPER_ADMIN' order by u.createdAt", User.class).getResultList();
        if (admins.isEmpty()) {
            log.warn("Super Admin reset not done: there is no Super Admin account.");
            return;
        }
        User admin = admins.getFirst();
        Long others = em.createQuery("select count(u) from User u where lower(u.email) = :e and u.id <> :id", Long.class)
                .setParameter("e", email).setParameter("id", admin.getId()).getSingleResult();
        if (others > 0) {
            log.warn("Super Admin reset not done: {} is already used by another account.", email);
            return;
        }
        admin.setEmail(email);
        admin.completePasswordReset(passwordEncoder.encode(password));
        users.save(admin);
        tokens.revokeAllSessionsNow(admin.getId(), "SUPER_ADMIN_RESET");
        em.createNativeQuery("UPDATE platform_settings SET super_admin_reset_hash = :h WHERE id = 1")
                .setParameter("h", fingerprint).executeUpdate();
        // The email only. Never the password, never the word.
        log.info("Super Admin reset done: the account now signs in as {}. Remove SUPER_ADMIN_RESET from .env.", email);
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
