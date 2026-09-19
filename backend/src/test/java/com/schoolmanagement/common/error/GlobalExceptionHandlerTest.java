package com.schoolmanagement.common.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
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
// The test controller below is a nested class, so component scanning does not
// find it. It has to be registered explicitly with @Import.
// GlobalExceptionHandler is picked up automatically -- @WebMvcTest includes
// @RestControllerAdvice beans.
@WebMvcTest
@Import(GlobalExceptionHandlerTest.TestController.class)
@DisplayName("Global exception handling")
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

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
