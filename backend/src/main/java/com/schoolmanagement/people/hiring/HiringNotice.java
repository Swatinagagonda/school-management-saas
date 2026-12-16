package com.schoolmanagement.people.hiring;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * The school's notice to a job candidate, under India's Digital Personal Data Protection Act, 2023 (owner,
 * 2026-12-16). The school is the Data Fiduciary. The notice says what is collected and why, who sees it, how long it
 * is kept, the candidate's rights and whom to ask. Every candidate agrees to it before their details are kept; the
 * version they agreed to is recorded with them. A change to these words is a new {@link #VERSION}.
 */
@Component
public class HiringNotice {

    /** The notice's version, recorded with each candidate's agreement. */
    public static final String VERSION = "HIRING-NOTICE-2026-12-2";

    /** The notice, as shown: a title and its points, with the school's name and contact filled in. */
    public record Notice(String version, String title, List<String> points, String agreement) {
    }

    private final SchoolRepository schools;

    public HiringNotice(SchoolRepository schools) {
        this.schools = schools;
    }

    /** The current school's notice. */
    @Transactional(readOnly = true)
    public Notice current() {
        School school = schools.findById(TenantContext.require()).orElseThrow();
        return of(school.getName(), school.getEmail(), school.getPhone());
    }

    static Notice of(String school, String email, String phone) {
        List<String> contact = new ArrayList<>();
        if (email != null && !email.isBlank()) {
            contact.add("email " + email.strip());
        }
        if (phone != null && !phone.isBlank()) {
            contact.add("phone " + phone.strip());
        }
        String reach = contact.isEmpty() ? "the school office" : school + " (" + String.join(", ", contact) + ")";
        return new Notice(VERSION, "How " + school + " uses your details", List.of(
                "What we collect: your name, phone number, email (if you give it), the post you apply for, your"
                        + " qualification and experience (if you give them) and your resume (if you upload one). We"
                        + " never ask for Aadhaar.",
                "Why: only to consider you for a job at " + school + " and to contact you about it.",
                "Who sees it: only the school's staff who handle hiring. It is not sold or shared for any other purpose.",
                "How long: if you are not selected or you withdraw, your details are deleted 12 months after that."
                        + " If nothing happens on your application for 12 months, it is deleted. If you join, they"
                        + " become part of your staff record.",
                "Future openings (only if you agree): your details are kept on file for other posts until you ask"
                        + " us to remove them, which you can do at any time.",
                "Your rights: you may ask to see, correct or delete your details, or withdraw your agreement, at any"
                        + " time, by contacting " + reach + ". You may also complain to the Data Protection Board of"
                        + " India."),
                "I am 18 or older, I have read this notice, and I agree that " + school
                        + " may keep and use my details as it says.");
    }
}
