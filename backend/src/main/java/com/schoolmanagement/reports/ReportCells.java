package com.schoolmanagement.reports;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Small cell helpers the STEP 2D-b reports share. */
final class ReportCells {

    private ReportCells() {
    }

    /** A dash for nothing: an empty cell looks like an export that failed. */
    static String dash(Object value) {
        String text = value == null ? "" : String.valueOf(value).trim();
        return text.isEmpty() ? "-" : text;
    }

    static String date(LocalDate date) {
        return date == null ? "-" : date.toString();
    }

    static String name(String first, String last) {
        return last == null || last.isBlank() ? String.valueOf(first) : first + " " + last;
    }

    /** User names by id in one query, for "recorded by" columns. */
    static Map<Long, String> userNames(UserRepository users, Collection<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        List<Long> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (!wanted.isEmpty()) {
            for (User user : users.findAllById(wanted)) {
                names.put(user.getId(), user.fullName());
            }
        }
        return names;
    }
}
