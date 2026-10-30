package com.schoolmanagement.people.enquiry;

import org.springframework.data.jpa.domain.Specification;

import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/**
 * The enquiry list's filters. Each returns null when not asked for, and the
 * service drops the nulls before combining them.
 */
final class EnquirySpecifications {

    /** As on the student list: "5" alone does not match every phone. */
    private static final int MIN_PHONE_DIGITS = 4;

    private EnquirySpecifications() {
    }

    static Specification<Enquiry> hasStatus(EnquiryStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** New, Contacted or Visit booked: still being followed up. */
    static Specification<Enquiry> onlyOpen(boolean open) {
        if (!open) {
            return null;
        }
        var statuses = Arrays.stream(EnquiryStatus.values()).filter(EnquiryStatus::isOpen).toList();
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    static Specification<Enquiry> forClass(UUID classId) {
        return classId == null ? null
                : (root, query, cb) -> cb.equal(root.get("schoolClass").get("uuid"), classId);
    }

    /** The child's or parent's name, the phone (digits only), or the enquiry number. */
    static Specification<Enquiry> matching(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        String digits = search.replaceAll("[^0-9]", "");
        return (root, query, cb) -> {
            var child = cb.concat(cb.concat(cb.lower(root.get("childFirstName")), " "), cb.lower(root.get("childLastName")));
            var parent = cb.concat(cb.concat(cb.lower(root.get("parentFirstName")), " "), cb.lower(root.get("parentLastName")));
            var byText = cb.or(
                    cb.like(child, like),
                    cb.like(parent, like),
                    cb.like(cb.lower(root.get("enquiryNumber")), like));
            if (digits.length() < MIN_PHONE_DIGITS) {
                return byText;
            }
            // A phone typed with or without spaces and +91 still matches.
            var phoneDigits = cb.function("regexp_replace", String.class,
                    root.get("phone"), cb.literal("[^0-9]"), cb.literal(""), cb.literal("g"));
            return cb.or(byText, cb.like(phoneDigits, "%" + digits + "%"));
        };
    }
}
