package com.schoolmanagement.platform.admin;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The one-time Super Admin reset (owner, 2026-11-07): it works once per word, then does nothing. */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Super Admin reset")
class SuperAdminResetTest {

    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenRevocationService tokens;
    @Autowired private ApplicationContext context;
    @Autowired private TransactionTemplate tx;

    @Test
    @DisplayName("moves the Super Admin to the new email and password once; the same word again changes nothing")
    void once() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        Long id = tx.execute(s -> {
            if (users.countPlatformUsers() > 0) {
                return null;
            }
            var role = roles.findSystemRoleByCode("SUPER_ADMIN").orElseThrow();
            User admin = new User(null, "old+" + tag + "@localhost", passwordEncoder.encode("OldPassword12345"), "Super", "Admin");
            admin.addRole(role);
            return users.save(admin).getId();
        });
        String word = "reset-" + tag;
        String email = "owner+" + tag + "@example.in";

        run(word, email, "NewPassword-" + tag);
        User after = tx.execute(s -> users.findAll().stream()
                .filter(u -> u.getSchoolId() == null && u.getEmail().equals(email)).findFirst().orElseThrow());
        assertThat(after.getEmail()).isEqualTo(email);
        assertThat(passwordEncoder.matches("NewPassword-" + tag, after.getPasswordHash())).isTrue();
        if (id != null) {
            assertThat(after.getId()).isEqualTo(id);
        }

        // Same word, other values: the switch has turned itself off.
        run(word, "someone+" + tag + "@example.in", "AnotherPassword-" + tag);
        User still = tx.execute(s -> users.findById(after.getId()).orElseThrow());
        assertThat(still.getEmail()).isEqualTo(email);
        assertThat(passwordEncoder.matches("NewPassword-" + tag, still.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("the fingerprint is SHA-256 of the word, never the word")
    void fingerprint() {
        assertThat(SuperAdminReset.sha256("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    private void run(String word, String email, String password) {
        SuperAdminReset reset = new SuperAdminReset(users, passwordEncoder, tokens, word, email, password);
        context.getAutowireCapableBeanFactory().autowireBean(reset);
        tx.executeWithoutResult(s -> reset.run(null));
    }
}
