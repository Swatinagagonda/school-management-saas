package com.schoolmanagement.system;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-slice test for {@link SystemController}.
 *
 * <p>{@code @WebMvcTest} starts only the web layer -- no database, no JPA. That
 * matters here: these tests run on a clean checkout before anyone has
 * configured a database password.
 */
@WebMvcTest(SystemController.class)
@DisplayName("GET /api/v1/system/info")
class SystemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("returns service metadata")
    void returnsServiceMetadata() throws Exception {
        mockMvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application").value("school-management"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.version").exists())
                .andExpect(jsonPath("$.serverTime").exists());
    }

    @Test
    @DisplayName("unknown endpoint returns the standard 404 error envelope")
    void unknownEndpointReturnsErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/system/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.path").value("/api/v1/system/does-not-exist"));
    }
}
