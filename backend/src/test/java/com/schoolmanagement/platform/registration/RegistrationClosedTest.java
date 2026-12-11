package com.schoolmanagement.platform.registration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The public sign-up is closed (owner, 2026-12-07, "a"): new schools are added by the provider, so a school cannot
 * register itself, and nothing is created.
 */
@SpringBootTest(properties = "app.registration.open=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Public school sign-up is closed")
class RegistrationClosedTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("registering a school is refused with a plain message, and no school is made")
    void closed() throws Exception {
        String sub = "closed-" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/v1/auth/register-school").contentType(MediaType.APPLICATION_JSON).content("""
                        {"schoolName":"Closed School","subdomain":"%s","adminFirstName":"A","adminLastName":"B",
                         "adminEmail":"%s@school.test","password":"StartPass12345"}
                        """.formatted(sub, sub)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("New schools are added by EasyFlowSchool. Please contact us to get started."));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM schools WHERE subdomain = ?", Long.class, sub)).isZero();
    }
}
