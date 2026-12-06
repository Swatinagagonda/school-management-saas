package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Today's ID cards, frozen (owner, 2026-12-06, ID card details step a). Before the new card details are added, this
 * records exactly how every ready-made design, Classic and a set of saved styles lay out and print: every layer of
 * each card (its place, size, colours, words and the detail it shows) and every word on the printed PDF with its
 * position and size. After the change, old designs and styles must come out identical.
 *
 * <p>The record lives in {@code src/test/resources/idcard-snapshots/today.txt}. It was written once, from the code as
 * it was before the details work, by running this test with {@code -Didcard.snapshot.write=true}. Never rewrite it to
 * make a failing test pass: a difference means an old card would print differently.
 */
class IdCardSnapshotTest {

    private static final String RESOURCE = "/idcard-snapshots/today.txt";
    private static final Path SOURCE = Path.of("src/test/resources/idcard-snapshots/today.txt");

    private static final List<String> STUDENT = List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL");
    private static final List<String> STAFF = List.of("EMPLOYEE_ID", "DEPARTMENT", "BLOOD_GROUP", "JOINING_DATE", "VALID_TILL");
    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School",
            "12 MG Road, Mysuru", "0821 245 6789", null, null, "2026-2027", LocalDate.of(2027, 3, 31));
    private static final IdCardPdf.Card CHILD = new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null);
    private static final IdCardPdf.Card ADULT = IdCardPdf.Card.staff("Meera Iyer", "Science teacher", Map.of(
            IdCardTemplate.Field.EMPLOYEE_ID, Optional.of("EMP-104"), IdCardTemplate.Field.DEPARTMENT, Optional.of("Science"),
            IdCardTemplate.Field.BLOOD_GROUP, Optional.of("O+"), IdCardTemplate.Field.JOINING_DATE, Optional.of("01-06-2019"),
            IdCardTemplate.Field.VALID_TILL, Optional.of("31-03-2027")), null, "https://example.test/v/0123456789abcdef0123456789abcdef");

    @Test
    @DisplayName("old designs and saved styles lay out and print exactly as they did before the details work")
    void unchanged() throws IOException {
        Map<String, String> now = everyCase();
        if (Boolean.getBoolean("idcard.snapshot.write")) {
            Files.createDirectories(SOURCE.getParent());
            Files.writeString(SOURCE, join(now), StandardCharsets.UTF_8);
            return;
        }
        Map<String, String> before;
        try (InputStream in = IdCardSnapshotTest.class.getResourceAsStream(RESOURCE)) {
            assertThat(in).as("the frozen record " + RESOURCE).isNotNull();
            before = split(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertThat(now.keySet()).as("the same cases").containsExactlyElementsOf(before.keySet());
        for (Map.Entry<String, String> c : before.entrySet()) {
            assertThat(now.get(c.getKey())).as(c.getKey()).isEqualTo(c.getValue());
        }
    }

    // =====================================================================

    private static Map<String, String> everyCase() throws IOException {
        Map<String, String> cases = new LinkedHashMap<>();
        IdCardDesignPolicy policy = new IdCardDesignPolicy();
        for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
            boolean staff = kind == BuiltInDesigns.Kind.STAFF;
            for (String look : List.of("CLASSIC", "MODERN_UPRIGHT", "MODERN_SIDEWAYS", "OWN_PICTURE")) {
                for (Map.Entry<String, Chosen> d : designs(look).entrySet()) {
                    String name = kind + " " + look + " " + d.getKey();
                    CardLayout layout = policy.layout(d.getValue(), kind);
                    if (layout == null) {
                        IdCardTemplate template = policy.template(d.getValue(), kind);
                        cases.put(name, "template " + template + "\n"
                                + printed(IdCardPdf.write(template, SCHOOL, List.of(staff ? ADULT : CHILD))));
                    } else {
                        cases.put(name, card(layout, staff));
                    }
                }
            }
            for (Map.Entry<String, IdCardStyleOptions> s : styles(staff).entrySet()) {
                cases.put(kind + " STYLE " + s.getKey(), card(IdCardStyleRenderer.layout(kind, s.getValue()), staff));
            }
        }
        return cases;
    }

    private static String card(CardLayout layout, boolean staff) throws IOException {
        StringBuilder out = new StringBuilder(layout(layout));
        IdCardPdf.Card person = staff ? ADULT : CHILD;
        out.append("front print\n").append(printed(IdCardLayoutPdf.single(layout, SCHOOL, person, IdCardLayoutPdf.Side.FRONT)));
        if (layout.back() != null) {
            out.append("back print\n").append(printed(IdCardLayoutPdf.single(layout, SCHOOL, person, IdCardLayoutPdf.Side.BACK)));
        }
        return out.toString();
    }

    /** The ready-made designs as schools may have saved them. */
    private static Map<String, Chosen> designs(String look) {
        Map<String, Chosen> d = new LinkedHashMap<>();
        d.put("default", chosen("#0D2B54", "HEADER_RIGHT", STUDENT, STAFF, look, false, "SQUARE", "NORMAL"));
        d.put("maroon left back", chosen("#7A1F2B", "HEADER_LEFT", STUDENT, STAFF, look, true, "SQUARE", "NORMAL"));
        d.put("few round large", chosen("#1E6B3A", "HEADER_RIGHT", List.of("ROLL_NUMBER", "CLASS_SECTION"),
                List.of("DEPARTMENT", "EMPLOYEE_ID"), look, true, "ROUND", "LARGE"));
        d.put("no details", chosen("#111827", "HEADER_RIGHT", List.of(), List.of(), look, false, "SQUARE", "NORMAL"));
        return d;
    }

    private static Chosen chosen(String colour, String logo, List<String> fields, List<String> staffFields, String look,
                                 boolean back, String shape, String size) {
        return new Chosen(colour, logo, fields, staffFields, look, look, colour, logo, back, back, shape, shape, size, size);
    }

    /** Saved styles as schools may have them: the editor's options, steps 1 to 8. */
    private static Map<String, IdCardStyleOptions> styles(boolean staff) {
        List<String> all = staff ? STAFF : STUDENT;
        Map<String, IdCardStyleOptions> s = new LinkedHashMap<>();
        s.put("all defaults", new IdCardStyleOptions(null, null, null, null, null, null, null, all, null, null, null,
                null, null, null, null, null, null, null, null, null, null));
        s.put("sideways gradient serif", new IdCardStyleOptions("SIDEWAYS", "#1F5130", "#A7D7B0", "#10261A", "#F4FAF5",
                "GRADIENT", "NOTO_SERIF", all, null, "ROUND", null, null, null, "LEFT", null, null, null, null, true,
                null, null));
        s.put("picture lines signature border", new IdCardStyleOptions("UPRIGHT", "#7A1F2B", null, null, null, "PICTURE",
                null, all.subList(0, 2), List.of("Learn, lead, serve", "Call 080 2345 6789"), "SQUARE", "LARGE", "LEFT",
                true, null, "SMALL", true, "SQUARE", "THICK", true, null, null));
        s.put("dark back parts", new IdCardStyleOptions("UPRIGHT", "#2F3640", null, "#FFFFFF", "#102030", "PLAIN", null,
                all, List.of("ಕಲಿಯಿರಿ, ಬೆಳೆಯಿರಿ"), null, "SMALL", "RIGHT", null, null, "LARGE", false, null, "THIN", true,
                List.of("PHONE", "RETURN_ADDRESS", "SIGNATURE_LINE"), List.of("Valid only with the school stamp")));
        s.put("sideways photo right", new IdCardStyleOptions("SIDEWAYS", null, null, null, null, null, null, all, null,
                null, "LARGE", "RIGHT", true, null, null, true, null, null, true, List.of("RULES"), null));
        return s;
    }

    /** Every layer, without its generated id: what it is, where, how big, its colours and words. */
    private static String layout(CardLayout l) {
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "card %.3f x %.3f corner %.3f background %s font %s\n",
                l.widthMm(), l.heightMm(), l.cornerMm(), l.background(), l.font()));
        out.append("front\n");
        layers(out, l.front());
        if (l.back() != null) {
            out.append("back\n");
            layers(out, l.back());
        }
        return out.toString();
    }

    private static void layers(StringBuilder out, List<CardLayout.Layer> layers) {
        for (CardLayout.Layer x : layers) {
            out.append(String.format(Locale.ROOT,
                    "  %s|%s|%.3f|%.3f|%.3f|%.3f|%s|%s|%s|%s|%.3f|%.3f|%.3f|%s|%s|%s|%s|%s\n",
                    x.type(), x.name(), x.x(), x.y(), x.w(), x.h(), x.text(), x.field(), x.fill(), x.stroke(),
                    x.strokeWidth(), x.radius(), x.size(), x.color(), x.bold(), x.align(), x.shape(), x.hidden()));
        }
    }

    /** Every word on the printed pages, in order, with where it starts and its size. */
    private static String printed(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            List<String> words = new ArrayList<>();
            PDFTextStripper stripper = new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> positions) {
                    TextPosition first = positions.getFirst();
                    words.add(String.format(Locale.ROOT, "  %s @ %.1f,%.1f size %.1f", text, first.getXDirAdj(),
                            first.getYDirAdj(), first.getFontSizeInPt()));
                }
            };
            stripper.setSortByPosition(false);
            stripper.getText(doc);
            return words.isEmpty() ? "  (no words)\n" : String.join("\n", words) + "\n";
        }
    }

    private static String join(Map<String, String> cases) {
        StringBuilder out = new StringBuilder();
        cases.forEach((name, body) -> out.append("=== ").append(name).append('\n').append(body));
        return out.toString();
    }

    private static Map<String, String> split(String text) {
        Map<String, String> cases = new LinkedHashMap<>();
        String name = null;
        StringBuilder body = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (line.startsWith("=== ")) {
                if (name != null) {
                    cases.put(name, body.toString());
                }
                name = line.substring(4);
                body = new StringBuilder();
            } else if (name != null) {
                body.append(line).append('\n');
            }
        }
        if (name != null) {
            String last = body.toString();
            cases.put(name, last.endsWith("\n\n") ? last.substring(0, last.length() - 1) : last);
        }
        return cases;
    }
}
