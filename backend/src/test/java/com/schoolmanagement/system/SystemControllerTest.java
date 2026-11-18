package com.schoolmanagement.system;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.schoolmanagement.security.AuthenticatedUserLoader;
import com.schoolmanagement.security.jwt.JwtService;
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
// addFilters = false: this slice tests the controller, not security.
// Without it, Spring Security's default chain would 401 every request.
@WebMvcTest(SystemController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("GET /api/v1/system/info")
class SystemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    // JwtAuthenticationFilter is a Filter, so @WebMvcTest instantiates it, but
    // its collaborators are @Service beans that a web slice does not load.
    // Mocking them keeps the slice thin without excluding the filter.
    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticatedUserLoader authenticatedUserLoader;

    // ReadOnlyInterceptor is a web interceptor, so the slice builds it, but its
    // helpers are not web beans (2026-11-13). Unmocked, the context would not
    // start. With nobody signed in it lets every request through.
    @MockitoBean
    private com.schoolmanagement.security.CurrentUser currentUser;

    @MockitoBean
    private com.schoolmanagement.platform.school.SchoolRepository schoolRepository;

    @MockitoBean
    private com.schoolmanagement.platform.subscription.SubscriptionGate subscriptionGate;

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
