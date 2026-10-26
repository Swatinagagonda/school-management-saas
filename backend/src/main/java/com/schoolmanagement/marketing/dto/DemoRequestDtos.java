package com.schoolmanagement.marketing.dto;

import com.schoolmanagement.common.validation.PhoneNumber;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The "book a demo" form, and what the server says back. */
public final class DemoRequestDtos {

    private DemoRequestDtos() {
    }

    /**
     * What the form sends.
     *
     * <p>Every field is required, including the consent tick: a demo request
     * is a request to be telephoned, and a row that cannot prove consent is
     * worse than no row.
     */
    public record Request(

            @NotBlank(message = "Your name is required")
            @Size(max = 120, message = "Name can be at most 120 characters")
            String fullName,

            @NotBlank(message = "The school's name is required")
            @Size(max = 160, message = "School name can be at most 160 characters")
            String schoolName,

            @NotBlank(message = "City is required")
            @Size(max = 80, message = "City can be at most 80 characters")
            String city,

            @NotBlank(message = "A phone number is required")
            @PhoneNumber
            @Size(max = 30, message = "Phone can be at most 30 characters")
            String phone,

            @NotBlank(message = "An email address is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 255, message = "Email can be at most 255 characters")
            String email,

            /**
             * {@code @AssertTrue} rather than {@code @NotNull}: false is a
             * present value, and a form that sends it has not consented.
             */
            @AssertTrue(message = "Please tick the box so we may contact you")
            boolean consent,

            /**
             * A spam trap (before-launch list, item 10): a field the page hides
             * from people, so only a bot fills it in. Optional; a form that
             * fills it is thanked as usual and stored nowhere.
             */
            @Size(max = 200)
            String website
    ) {

        /** True when the hidden field was filled in: a bot, not a person. */
        public boolean caughtInTrap() {
            return website != null && !website.isBlank();
        }
    }

    /**
     * What comes back: a thank-you and nothing else.
     *
     * <p>None of the sender's details are echoed. A reply that repeats a
     * phone number turns any logged response body into a copy of the form.
     */
    public record Response(String message) {

        public static Response thankYou() {
            return new Response(
                    "Thank you. We will call you within one working day to arrange your demo.");
        }
    }
}
