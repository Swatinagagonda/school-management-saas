package com.schoolmanagement.marketing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The main page's plans (owner, 2026-11-09): open to anyone, the real names,
 * limits and features in display order, and never a price.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Public plans")
class PublicPlansTest {

    @Autowired private MockMvc mvc;

    @Test
    @DisplayName("anyone can read the active plans, in order, with limits and features but no price")
    void plans() throws Exception {
        mvc.perform(get("/api/v1/public/plans"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=300")))
                .andExpect(jsonPath("$[0].code").value("FREE"))
                .andExpect(jsonPath("$[*].code").value(hasItem("PREMIUM")))
                .andExpect(jsonPath("$[0].maxStudents").isNumber())
                .andExpect(jsonPath("$[0].features").isArray())
                .andExpect(jsonPath("$[0].priceMinor").doesNotExist())
                .andExpect(jsonPath("$[*].code").value(not(hasItem("AI"))));
    }
}
