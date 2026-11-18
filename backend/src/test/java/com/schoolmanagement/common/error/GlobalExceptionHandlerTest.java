package com.schoolmanagement.common.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.schoolmanagement.security.AuthenticatedUserLoader;
import com.schoolmanagement.security.jwt.JwtService;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that the error contract in {@code API_DESIGN.md} is what the API
 * actually produces.
 *
 * <p>Uses a small controller defined inside the test rather than a real
 * endpoint, so these tests stay valid as the real API grows.
 */
// Scoping to TestController keeps real controllers (and their service
// dependencies) out of this slice. The nested class still needs @Import,
// because component scanning does not pick up classes nested in a test.
// GlobalExceptionHandler is included automatically: @WebMvcTest loads
// @RestControllerAdvice beans.
@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandlerTest.TestController.class)
@DisplayName("Global exception handling")
class GlobalExceptionHandlerTest {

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
    @DisplayName("validation failure returns 400 with per-field details")
    void validationFailureReturnsFieldErrors() throws Exception {
        String body = """
                { "name": "", "email": "not-an-email" }
                """;

        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors", hasSize(2)))
                .andExpect(jsonPath("$.path").value("/test/validate"));
    }

    @Test
    @DisplayName("unknown JSON field is rejected (blocks mass assignment)")
    void unknownFieldIsRejected() throws Exception {
        String body = """
                { "name": "Ayesha", "email": "a@example.com", "isAdmin": true }
                """;

        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.message").value(containsString("isAdmin")));
    }

    @Test
    @DisplayName("malformed JSON returns 400, not 500")
    void malformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("domain exceptions map to their declared status")
    void domainExceptionsMapToDeclaredStatus() throws Exception {
        mockMvc.perform(post("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(post("/test/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(post("/test/business-rule"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    @DisplayName("unexpected exception returns a correlation id and leaks nothing")
    void unexpectedExceptionLeaksNothing() throws Exception {
        mockMvc.perform(post("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.correlationId").exists())
                // The secret from the exception message must not reach the client.
                .andExpect(content().string(not(containsString("SECRET_INTERNAL_DETAIL"))))
                .andExpect(content().string(not(containsString("java.lang"))));
    }

    // ---------------------------------------------------------------------

    record TestRequest(
            @NotBlank(message = "Name is required") String name,
            @Email(message = "Enter a valid email address") String email) {
    }

    @RestController
    @RequestMapping("/test")
    static class TestController {

        @PostMapping("/validate")
        public String validate(@Valid @RequestBody TestRequest request) {
            return "ok";
        }

        @PostMapping("/not-found")
        public String notFound() {
            throw ResourceNotFoundException.of("Student", 42);
        }

        @PostMapping("/duplicate")
        public String duplicate() {
            throw DuplicateResourceException.of("Student", "admissionNumber", "ADM-1");
        }

        @PostMapping("/business-rule")
        public String businessRule() {
            throw new BusinessRuleException("Student has payment history and cannot be deleted");
        }

        @PostMapping("/boom")
        public String boom() {
            throw new IllegalStateException("SECRET_INTERNAL_DETAIL: connection string leaked here");
        }
    }
}
