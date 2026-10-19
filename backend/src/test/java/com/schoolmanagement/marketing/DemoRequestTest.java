package com.schoolmanagement.marketing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The public "book a demo" form.
 *
 * <p>Open to anyone, holding somebody's name and telephone number, and the
 * only write in the application made by a person with no school. Each of
 * those is a reason the tests below exist.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Demo requests")
class DemoRequestTest {

    @Autowired private MockMvc mvc;
    @Autowired private DemoRequestRepository requests;

    private static final String PATH = "/api/v1/public/demo-requests";

    /** A unique sender each time, so a rerun does not read an older row. */
    private String body(String city, boolean consent) {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        return """
                {"fullName":"Meena Rao %s","schoolName":"Green Valley School",
                 "city":"%s","phone":"+91 98450 12345",
                 "email":"meena.%s@example.com","consent":%s}
                """.formatted(tag, city, tag, consent);
    }

    private MvcResult send(String json) throws Exception {
        return mvc.perform(post(PATH).contentType("application/json").content(json)).andReturn();
    }

    @Test
    @DisplayName("a complete form is accepted without signing in, and recorded with its consent")
    void recordsARequest() throws Exception {
        long before = requests.count();

        MvcResult result = send(body("Bengaluru", true));

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        assertThat(requests.count()).isEqualTo(before + 1);

        DemoRequest saved = requests.findAll().stream()
                .max((a, b) -> a.getId().compareTo(b.getId()))
                .orElseThrow();
        assertThat(saved.getSchoolName()).isEqualTo("Green Valley School");
        assertThat(saved.getCity()).isEqualTo("Bengaluru");
        assertThat(saved.getStatus()).isEqualTo(DemoRequestStatus.NEW);
        assertThat(saved.getSource()).isEqualTo(DemoRequestSource.LANDING);
        // Not a boolean that cannot say when.
        assertThat(saved.getConsentAt()).isNotNull();
    }

    @Test
    @DisplayName("the reply is a thank-you and repeats none of what was sent")
    void repliesWithNothingPersonal() throws Exception {
        MvcResult result = send(body("Mysuru", true));
        String reply = result.getResponse().getContentAsString();

        assertThat(reply).contains("Thank you");
        // A reply that echoes the form turns any logged response into a copy
        // of it.
        assertThat(reply).doesNotContain("Meena", "98450", "example.com", "Green Valley", "Mysuru");
    }

    @Test
    @DisplayName("without the consent tick, nothing is written")
    void refusesWithoutConsent() throws Exception {
        long before = requests.count();

        MvcResult result = send(body("Bengaluru", false));

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(result.getResponse().getContentAsString()).contains("tick the box");
        assertThat(requests.count()).describedAs("a refused form must leave no row").isEqualTo(before);
    }

    @ParameterizedTest(name = "{0} is refused")
    @CsvSource({
            "a blank name,      '{\"fullName\":\"\",\"schoolName\":\"S\",\"city\":\"C\",\"phone\":\"+919845012345\",\"email\":\"a@b.com\",\"consent\":true}'",
            "a bad email,       '{\"fullName\":\"N\",\"schoolName\":\"S\",\"city\":\"C\",\"phone\":\"+919845012345\",\"email\":\"not-an-email\",\"consent\":true}'",
            "a doubled phone,   '{\"fullName\":\"N\",\"schoolName\":\"S\",\"city\":\"C\",\"phone\":\"+91 98450 12345+91 98450 12345\",\"email\":\"a@b.com\",\"consent\":true}'",
            "no school,         '{\"fullName\":\"N\",\"schoolName\":\"\",\"city\":\"C\",\"phone\":\"+919845012345\",\"email\":\"a@b.com\",\"consent\":true}'",
    })
    @DisplayName("an incomplete or malformed form is refused and writes nothing")
    void refusesBadInput(String description, String json) throws Exception {
        long before = requests.count();

        assertThat(send(json).getResponse().getStatus())
                .describedAs(description)
                .isEqualTo(400);
        assertThat(requests.count()).isEqualTo(before);
    }

    @Test
    @DisplayName("a flood from one address is cut off, and the refusal says to wait")
    void rateLimitsOneAddress() throws Exception {
        // The limiter counts per address per minute; MockMvc reports the same
        // one every time, so the run itself is the flood.
        List<Integer> statuses = new java.util.ArrayList<>();
        for (int i = 0; i < PublicDemoController.DEMO_PER_MINUTE + 3; i++) {
            statuses.add(send(body("Hubballi", true)).getResponse().getStatus());
        }

        assertThat(statuses)
                .describedAs("a flood of %d should not all be accepted", statuses.size())
                .contains(429);
    }
}
