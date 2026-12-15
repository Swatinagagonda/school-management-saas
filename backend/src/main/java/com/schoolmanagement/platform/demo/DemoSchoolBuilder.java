package com.schoolmanagement.platform.demo;

import com.schoolmanagement.iam.account.AccountProvisioner;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.registration.SchoolRegistrationService;
import com.schoolmanagement.platform.registration.SchoolRegistrationService.DemoStart;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Builds one demo copy, "Sunrise Public School (Demo)" (owner, 2026-11-09):
 * the server-side form of scripts/sample-school/seed.mjs, through the app's
 * own API, so every rule a school meets applies to the demo too.
 *
 * <p>Everyone in it is invented. No photos (initials only), every email ends
 * in .invalid (a name that can never receive mail), and the phones the forms
 * require are +91 50000 ... -- not an Indian mobile, so nothing is ever sent
 * to one. The school year is the current one and the dates follow today.
 * Random choices use a fixed seed, so each copy looks the same.
 *
 * <p>Saves reach the copy only while it is being built (not yet ready): only
 * this builder holds a sign-in for it. At the end every account gets a random
 * password nobody knows, and the copy is marked ready.
 */
@Component
public class DemoSchoolBuilder {

    static final String SCHOOL_NAME = "Sunrise Public School (Demo)";
    static final String DOMAIN = "@sunrise-demo.invalid";
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private static final String[] GIRLS = {"Aanya", "Diya", "Ishita", "Kavya", "Meera", "Nisha", "Pooja", "Riya", "Saanvi",
            "Tanvi", "Anika", "Lakshmi", "Sneha", "Priya", "Divya", "Aditi"};
    private static final String[] BOYS = {"Aarav", "Arjun", "Dev", "Ishaan", "Kabir", "Manav", "Nikhil", "Rohan", "Sahil",
            "Vihaan", "Aditya", "Karthik", "Rahul", "Siddharth", "Varun", "Yash"};
    private static final String[] SURNAMES = {"Sharma", "Iyer", "Reddy", "Nair", "Patel", "Gupta", "Rao", "Menon", "Joshi",
            "Kulkarni", "Das", "Singh", "Pillai", "Verma", "Bhat", "Kapoor"};
    private static final String[] MOTHERS = {"Anita", "Sunita", "Kavitha", "Lata", "Rekha", "Shalini", "Geeta", "Usha", "Padma", "Radha"};
    private static final String[] FATHERS = {"Suresh", "Ramesh", "Vijay", "Anand", "Prakash", "Mahesh", "Rajesh", "Srinivas", "Ashok", "Mohan"};
    private static final String[][] SUBJECTS = {{"English", "ENG"}, {"Hindi", "HIN"}, {"Mathematics", "MATH"},
            {"Science", "SCI"}, {"Social Studies", "SST"}};
    private static final Object[][] STAFF = {
            {"Usha", "Krishnan", "FEMALE", "Principal", "ADMIN", 85000, "PRINCIPAL"},
            {"Ramesh", "Iyer", "MALE", "Accountant", "NON_TEACHING", 38000, "ACCOUNTANT"},
            {"Farida", "Shaikh", "FEMALE", "Office clerk", "NON_TEACHING", 26000, "OFFICE_CLERK"},
            {"Kavitha", "Rao", "FEMALE", "English teacher", "TEACHING", 42000, "TEACHER"},
            {"Amit", "Verma", "MALE", "Hindi teacher", "TEACHING", 40000, "TEACHER"},
            {"Deepa", "Menon", "FEMALE", "Mathematics teacher", "TEACHING", 45000, "TEACHER"},
            {"Sanjay", "Kulkarni", "MALE", "Science teacher", "TEACHING", 44000, "TEACHER"},
            {"Neha", "Joshi", "FEMALE", "Social Studies teacher", "TEACHING", 41000, "TEACHER"},
            {"Arvind", "Pillai", "MALE", "Physical education teacher", "TEACHING", 36000, null},
            {"Meenakshi", "Bhat", "FEMALE", "Librarian", "NON_TEACHING", 28000, null},
            {"Gopal", "Das", "MALE", "Office assistant", "NON_TEACHING", 18000, null},
    };

    private final SchoolRegistrationService registration;
    private final JwtService jwt;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final Environment environment;
    private final EntityManager em;
    private final AccountProvisioner accounts;

    public DemoSchoolBuilder(SchoolRegistrationService registration, JwtService jwt, UserRepository users,
                             PasswordEncoder passwordEncoder, TransactionTemplate tx,
                             Environment environment, EntityManager em, AccountProvisioner accounts) {
        this.registration = registration;
        this.jwt = jwt;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tx = tx;
        this.environment = environment;
        this.em = em;
        this.accounts = accounts;
    }

    /** Where the copy got to, so a failed build can be removed. */
    public static final class Progress {
        private Long schoolId;

        public Long schoolId() {
            return schoolId;
        }

        /** The copy the build has made so far (the builder, and tests standing in for it). */
        void started(Long id) {
            this.schoolId = id;
        }
    }

    /**
     * Builds a complete copy and returns its id. Does not mark it ready: the
     * caller does that, once this returns. On failure the copy is left for the
     * caller to delete ({@link Progress#schoolId()}).
     */
    public long build(Progress progress, Consumer<String> step) {
        DemoStart start = registration.registerDemo(SCHOOL_NAME, "office" + DOMAIN);
        progress.schoolId = start.schoolId();
        Api api = new Api(start);
        Run run = new Run(api, step);
        run.all();
        lockAccounts(start.schoolId());
        // Homework comes from the teachers themselves, so only once their accounts are locked: until then
        // each still has "change your temporary password" waiting, and the app refuses them (2026-11-18).
        run.homework();
        return start.schoolId();
    }

    /** Every account in the copy: a random password nobody knows, and no "change your password" screen. */
    private void lockAccounts(long schoolId) {
        tx.executeWithoutResult(s -> {
            List<User> accounts = em.createQuery("select u from User u where u.schoolId = :school", User.class)
                    .setParameter("school", schoolId).getResultList();
            for (User user : accounts) {
                user.changePassword(passwordEncoder.encode(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")));
                users.save(user);
            }
        });
    }

    // =====================================================================
    // Calling the app's own API as the copy's office account
    // =====================================================================

    private final class Api {
        private final DemoStart start;
        private final RestClient client;

        Api(DemoStart start) {
            this.start = start;
            String port = environment.getProperty("local.server.port", environment.getProperty("server.port", "8080"));
            String path = environment.getProperty("server.servlet.context-path", "");
            this.client = RestClient.builder().baseUrl("http://127.0.0.1:" + port + path + "/api/v1").build();
        }

        JsonNode call(HttpMethod method, String uri, Object body) {
            // A fresh token for each call: cheap, and never expires halfway through a long build.
            return call(method, uri, body, jwt.issueAccessToken(start.adminId(), start.adminUuid(), start.schoolId(), Set.of("SCHOOL_ADMIN")));
        }

        /**
         * Posts as one of the copy's own staff, found by their demo email (2026-11-18): homework comes
         * from the teacher who sets it, never from the office.
         */
        JsonNode postAs(String email, String role, String uri, Object body) {
            User user = tx.execute(s -> users.findByEmailAndSchoolId(email, start.schoolId())).orElseThrow(
                    () -> new IllegalStateException("No demo account " + email));
            return call(HttpMethod.POST, uri, body, jwt.issueAccessToken(user.getId(), user.getUuid(), start.schoolId(), Set.of(role)));
        }

        /**
         * The copy's principal (owner, 2026-12-07): inside a school only the principal may give the Principal or Admin
         * role, and the provider gives a school its principal. The builder stands for the provider here, as it does when
         * it makes the copy's office account: the staff record comes through the API like everyone else's, and its sign-in
         * with the role is made here. The password is replaced with a random one at the end, as for every account.
         */
        void giveTopRole(UUID staffId, String role, String email, String first, String last) {
            TenantContext.runAs(start.schoolId(), () -> tx.executeWithoutResult(s -> {
                User login = accounts.createAccount(RoleAllowList.STAFF, role, email, "Demo-" + UUID.randomUUID(), first, last);
                Staff record = em.createQuery("select s from Staff s where s.uuid = :id", Staff.class)
                        .setParameter("id", staffId).getSingleResult();
                record.setUser(login);
            }));
        }

        private JsonNode call(HttpMethod method, String uri, Object body, String token) {
            try {
                var request = client.method(method).uri(uri).header("Authorization", "Bearer " + token);
                if (body != null) {
                    request = request.contentType(MediaType.APPLICATION_JSON).body(body);
                }
                return request.retrieve().body(JsonNode.class);
            } catch (RestClientResponseException failed) {
                String text = failed.getResponseBodyAsString();
                throw new IllegalStateException("%s %s -> %d %s".formatted(method, uri, failed.getStatusCode().value(),
                        text.length() > 300 ? text.substring(0, 300) : text), failed);
            }
        }

        JsonNode post(String uri, Object body) {
            return call(HttpMethod.POST, uri, body);
        }

        JsonNode put(String uri, Object body) {
            return call(HttpMethod.PUT, uri, body);
        }

        JsonNode get(String uri) {
            return call(HttpMethod.GET, uri, null);
        }
    }

    // =====================================================================
    // The copy, step by step (as seed.mjs)
    // =====================================================================

    private static final class Run {
        private final Api api;
        private final Consumer<String> step;
        private final LocalDate today = LocalDate.now(INDIA);
        private long seed = 20261023L;
        private int phoneCounter;

        private final List<String> subjects = new ArrayList<>();
        private final List<Grade> grades = new ArrayList<>();
        private final List<String> staff = new ArrayList<>();
        private final Map<String, String> teacherFor = new LinkedHashMap<>();
        private final List<Pupil> pupils = new ArrayList<>();
        private final Set<String> owesThisMonth = new HashSet<>();
        private LocalDate sessionStart;

        private record Grade(int level, String id, List<String> sections) {
        }

        private record Pupil(String id, String guardianId, String sectionId, int gradeIndex) {
        }

        Run(Api api, Consumer<String> step) {
            this.api = api;
            this.step = step;
        }

        void all() {
            int startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
            sessionStart = LocalDate.of(startYear, 4, 1);
            profile();
            classes();
            staff();
            students();
            teachers();
            timetable();
            attendance();
            fees();
            expenses();
            staffAttendance();
            salary();
            exams();
            notices();
            enquiries();
            portal();
        }

        // ---------------------------------------------------------- helpers

        double random() {
            seed = (seed * 1103515245L + 12345L) % 2147483648L;
            return seed / 2147483648.0;
        }

        String pick(String[] list) {
            return list[(int) Math.floor(random() * list.length)];
        }

        int between(int low, int high) {
            return (int) Math.round(low + random() * (high - low));
        }

        /** Not an Indian mobile (those start 6-9), so the app never sends anything to it. */
        String phone() {
            return "+91 50000 %05d".formatted(10000 + phoneCounter++);
        }

        static String id(JsonNode node) {
            return node.path("id").asString();
        }

        /** Monday to Saturday, from..to inclusive. */
        static List<LocalDate> workingDays(LocalDate from, LocalDate to) {
            List<LocalDate> days = new ArrayList<>();
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                if (d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    days.add(d);
                }
            }
            return days;
        }

        static Map<String, Object> map(Object... kv) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (int i = 0; i < kv.length; i += 2) {
                if (kv[i + 1] != null) {
                    m.put((String) kv[i], kv[i + 1]);
                }
            }
            return m;
        }

        LocalDate notAfterToday(LocalDate d) {
            return d.isAfter(today) ? today : d;
        }

        LocalDate admissionDate() {
            return notAfterToday(sessionStart.plusDays(5));
        }

        // ------------------------------------------------------------ steps

        void profile() {
            JsonNode current = api.get("/settings/school");
            Map<String, Object> body = new LinkedHashMap<>();
            for (String k : List.of("name", "email", "phone", "address", "city", "country", "timezone", "currency", "locale", "settings")) {
                if (current.has(k) && !current.get(k).isNull()) {
                    body.put(k, current.get(k));
                }
            }
            body.put("email", "office" + DOMAIN);
            body.remove("phone");
            body.put("address", "12, Demo Road");
            body.put("city", "Bengaluru");
            body.put("country", "India");
            api.put("/settings/school", body);
            api.put("/attendance/settings", map(
                    "workingDays", List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"),
                    "minimumPercentage", "75.00", "notifyGuardianOnAbsence", false, "allowHolidayOverride", true));
            step.accept("school details");
        }

        void classes() {
            for (String[] s : SUBJECTS) {
                subjects.add(id(api.post("/academics/subjects", map("name", s[0], "code", s[1], "subjectType", "CORE"))));
            }
            for (int level : new int[] {5, 6, 7, 8}) {
                String grade = id(api.post("/academics/classes", map("name", "Grade " + level, "numericLevel", level)));
                for (String subject : subjects) {
                    api.post("/academics/classes/" + grade + "/subjects",
                            map("subjectId", subject, "maxMarks", 100, "passingMarks", 33, "elective", false));
                }
                List<String> sections = new ArrayList<>();
                for (String name : List.of("A", "B")) {
                    sections.add(id(api.post("/academics/classes/" + grade + "/sections", map("name", name, "capacity", 40))));
                }
                grades.add(new Grade(level, grade, sections));
            }
            step.accept("classes and subjects");
        }

        void staff() {
            for (Object[] p : STAFF) {
                String first = (String) p[0];
                String last = (String) p[1];
                String role = (String) p[6];
                Map<String, Object> body = map("firstName", first, "lastName", last, "gender", p[2],
                        "phone", phone(), "designation", p[3], "staffType", p[4], "joiningDate", sessionStart.minusYears(3).withMonth(6).toString(),
                        "basicSalary", p[5] + ".00");
                String email = (first + "." + last).toLowerCase() + DOMAIN;
                boolean top = "PRINCIPAL".equals(role) || "SCHOOL_ADMIN".equals(role);
                if (role != null && !top) {
                    // The password is replaced with a random one at the end; nobody ever uses this one.
                    body.put("login", map("email", email, "initialPassword", "Demo-" + UUID.randomUUID(), "roleCode", role));
                }
                String id = id(api.post("/staff", body));
                staff.add(id);
                if (top) {
                    api.giveTopRole(UUID.fromString(id), role, email, first, last);
                }
            }
            for (int i = 0; i < SUBJECTS.length; i++) {
                teacherFor.put(SUBJECTS[i][0], staff.get(3 + i));
            }
            step.accept("staff");
        }

        void students() {
            for (int gi = 0; gi < grades.size(); gi++) {
                Grade g = grades.get(gi);
                for (String section : g.sections()) {
                    for (int roll = 1; roll <= 9; roll++) {
                        boolean girl = random() < 0.5;
                        String first = girl ? pick(GIRLS) : pick(BOYS);
                        String last = pick(SURNAMES);
                        LocalDate born = LocalDate.of(sessionStart.getYear() - 5 - g.level(), between(1, 12), between(1, 28));
                        JsonNode s = api.post("/students", map(
                                "firstName", first, "lastName", last, "dateOfBirth", born.toString(),
                                "gender", girl ? "FEMALE" : "MALE", "admissionDate", admissionDate().toString(),
                                "sectionId", section, "rollNumber", String.valueOf(roll),
                                "guardians", List.of(
                                        map("firstName", pick(MOTHERS), "lastName", last, "phone", phone(), "relationship", "MOTHER",
                                                "primary", true, "emergencyContact", true, "canPickup", true),
                                        map("firstName", pick(FATHERS), "lastName", last, "phone", phone(), "relationship", "FATHER",
                                                "primary", false, "emergencyContact", false, "canPickup", true))));
                        pupils.add(new Pupil(id(s), id(s.path("guardians").get(0)), section, gi));
                    }
                }
            }
            step.accept(pupils.size() + " students");
        }

        void teachers() {
            for (Grade g : grades) {
                for (String section : g.sections()) {
                    for (int i = 0; i < subjects.size(); i++) {
                        api.post("/teacher-assignments", map("staffId", teacherFor.get(SUBJECTS[i][0]),
                                "sectionId", section, "subjectId", subjects.get(i)));
                    }
                }
            }
        }

        void timetable() {
            Object[][] slotsDef = {
                    {1, "Period 1", "08:30", "09:15", false}, {2, "Period 2", "09:15", "10:00", false},
                    {3, "Period 3", "10:00", "10:45", false}, {4, "Short break", "10:45", "11:00", true},
                    {5, "Period 4", "11:00", "11:45", false}, {6, "Period 5", "11:45", "12:30", false},
                    {7, "Lunch", "12:30", "13:10", true}, {8, "Period 6", "13:10", "13:55", false}};
            List<String> teaching = new ArrayList<>();
            for (Object[] s : slotsDef) {
                String slot = id(api.post("/timetable/period-slots", map("periodNumber", s[0], "label", s[1],
                        "startTime", s[2], "endTime", s[3], "breakSlot", s[4])));
                if (!(Boolean) s[4]) {
                    teaching.add(slot);
                }
            }
            // Hour by hour across every class, the first class in turn changing each hour, and the next
            // subject when a subject's teacher is busy (2026-11-18). Filling one class at a time gave some
            // classes the same subject as an earlier one in every period: they ended with no lessons at all.
            record Seat(Grade grade, int index) { }
            List<Seat> seats = new ArrayList<>();
            for (Grade g : grades) {
                for (int si = 0; si < g.sections().size(); si++) {
                    seats.add(new Seat(g, si));
                }
            }
            for (int day = 1; day <= 6; day++) {
                for (int pi = 0; pi < teaching.size(); pi++) {
                    int turn = (day * teaching.size() + pi) % seats.size();
                    for (int n = 0; n < seats.size(); n++) {
                        Seat seat = seats.get((turn + n) % seats.size());
                        Grade g = seat.grade();
                        int si = seat.index();
                        int first = (day + pi + si * 2 + g.level()) % subjects.size();
                        for (int tryNo = 0; tryNo < subjects.size(); tryNo++) {
                            int k = (first + tryNo) % subjects.size();
                            try {
                                api.post("/timetable/entries", map("sectionId", g.sections().get(si), "dayOfWeek", day,
                                        "periodSlotId", teaching.get(pi), "subjectId", subjects.get(k),
                                        "staffId", teacherFor.get(SUBJECTS[k][0]), "room", g.level() + (si == 0 ? "A" : "B")));
                                break;
                            } catch (IllegalStateException refused) {
                                // Only "that teacher is in another class then" (409) moves on to the next
                                // subject. Anything else is a real fault: it used to be swallowed here.
                                if (!refused.getMessage().contains(" -> 409 ")) {
                                    throw refused;
                                }
                            }
                        }
                    }
                }
            }
            step.accept("timetable");
        }

        LocalDate attendanceFrom() {
            LocalDate from = today.minusMonths(1).withDayOfMonth(1);
            return from.isBefore(admissionDate()) ? admissionDate() : from;
        }

        void attendance() {
            for (LocalDate day : workingDays(attendanceFrom(), today)) {
                boolean isToday = day.equals(today);
                for (int gi = 0; gi < grades.size(); gi++) {
                    for (int si = 0; si < grades.get(gi).sections().size(); si++) {
                        String section = grades.get(gi).sections().get(si);
                        List<Map<String, Object>> records = new ArrayList<>();
                        int i = 0;
                        for (Pupil p : pupils) {
                            if (!p.sectionId().equals(section)) {
                                continue;
                            }
                            String status;
                            if (isToday) {
                                status = i == (gi + si) % 9 ? "ABSENT" : i == (gi + si + 4) % 9 && si == 0 ? "EXCUSED"
                                        : i == 7 && gi % 2 == 1 ? "LATE" : "PRESENT";
                            } else {
                                status = random() < 0.935 ? "PRESENT" : random() < 0.4 ? "LATE" : random() < 0.5 ? "EXCUSED" : "ABSENT";
                            }
                            records.add(map("studentId", p.id(), "status", status));
                            i++;
                        }
                        api.post("/attendance/mark", map("sectionId", section, "date", day.toString(), "override", true,
                                "records", records));
                    }
                }
            }
            step.accept("student attendance");
        }

        List<LocalDate> months() {
            List<LocalDate> months = new ArrayList<>();
            for (int back = 3; back >= 0; back--) {
                LocalDate m = today.minusMonths(back).withDayOfMonth(1);
                if (!m.isBefore(sessionStart)) {
                    months.add(m);
                }
            }
            return months;
        }

        void fees() {
            String tuition = id(api.post("/fees/heads", map("name", "Tuition fee", "code", "TUITION", "headType", "RECURRING",
                    "defaultAmount", "3500.00", "refundable", false, "displayOrder", 0)));
            String lab = id(api.post("/fees/heads", map("name", "Computer lab", "code", "LAB", "headType", "RECURRING",
                    "defaultAmount", "400.00", "refundable", false, "displayOrder", 1)));
            for (Grade g : grades) {
                int base = 3000 + g.level() * 150;
                api.post("/fees/structures", map("name", "Grade " + g.level() + " fees", "classId", g.id(), "items", List.of(
                        map("feeHeadId", tuition, "amount", base + ".00", "frequency", "MONTHLY", "dueDayOfMonth", 10),
                        map("feeHeadId", lab, "amount", "400.00", "frequency", "MONTHLY", "dueDayOfMonth", 10))));
            }
            List<LocalDate> months = months();
            for (LocalDate m : months) {
                api.post("/fees/invoices/generate", map("billingPeriod", "%d-%02d".formatted(m.getYear(), m.getMonthValue()),
                        "issueDate", m.toString()));
            }
            for (int mi = 0; mi < months.size(); mi++) {
                LocalDate m = months.get(mi);
                boolean current = mi == months.size() - 1;
                for (Pupil p : pupils) {
                    if (random() > (current ? 0.65 : 0.92)) {
                        if (current) {
                            owesThisMonth.add(p.id());
                        }
                        continue;
                    }
                    int amount = 3000 + grades.get(p.gradeIndex()).level() * 150 + 400;
                    int day = current ? Math.min(between(1, 12), today.getDayOfMonth()) : between(2, 14);
                    String method = pick(new String[] {"CASH", "CASH", "ONLINE", "BANK_TRANSFER", "CHEQUE"});
                    api.post("/finance/payments", map("studentId", p.id(), "amount", amount + ".00", "method", method,
                            "paymentDate", m.withDayOfMonth(day).toString(),
                            "referenceNumber", method.equals("CASH") ? null
                                    : (method.equals("CHEQUE") ? "CHQ-" : "TXN-") + between(100000, 999999)));
                }
            }
            step.accept("fees and payments");
        }

        void expenses() {
            List<LocalDate> months = months();
            for (int mi = 0; mi < months.size(); mi++) {
                LocalDate m = months.get(mi);
                int last = mi == months.size() - 1 ? today.getDayOfMonth() : 26;
                Object[][] spend = {
                        {"Utilities", "Electricity bill", between(14000, 19000)},
                        {"Utilities", "Water and internet", between(4000, 6000)},
                        {"Supplies", "Stationery and chalk", between(3000, 7000)},
                        {"Maintenance", "Classroom repairs", between(5000, 12000)}};
                for (int i = 0; i < spend.length; i++) {
                    api.post("/finance/expenses", map("category", spend[i][0], "description", spend[i][1],
                            "amount", spend[i][2] + ".00", "paymentMethod", pick(new String[] {"CASH", "BANK_TRANSFER"}),
                            "expenseDate", m.withDayOfMonth(Math.min(5 + i * 6, last)).toString()));
                }
            }
            step.accept("expenses");
        }

        void staffAttendance() {
            for (LocalDate day : workingDays(attendanceFrom(), today)) {
                List<Map<String, Object>> entries = new ArrayList<>();
                for (String s : staff) {
                    entries.add(map("staffId", s, "status", random() < 0.95 ? "PRESENT" : "ABSENT"));
                }
                api.put("/staff-attendance/day", map("date", day.toString(), "entries", entries));
            }
            step.accept("staff attendance");
        }

        void salary() {
            LocalDate lastMonth = today.minusMonths(1).withDayOfMonth(1);
            if (lastMonth.isBefore(sessionStart)) {
                return;
            }
            String period = "%d-%02d".formatted(lastMonth.getYear(), lastMonth.getMonthValue());
            api.post("/payroll/generate", map("period", period));
            api.post("/payroll/issue-all", map("period", period));
            JsonNode month = api.get("/payroll/months/" + period);
            for (JsonNode slip : month.path("slips")) {
                api.post("/payroll/slips/" + id(slip) + "/pay", map("paidOn", today.withDayOfMonth(1).toString(),
                        "method", "BANK_TRANSFER", "reference", "NEFT-" + between(100000, 999999)));
            }
            step.accept("salary");
        }

        void exams() {
            api.post("/exams/grade-bands/presets/CBSE", null);
            Object[][] exams = {
                    {"Unit Test 1", "TEST", examStart(120, 10)},
                    {"Half-Yearly Examination", "MIDTERM", examStart(55, 25)}};
            for (Object[] e : exams) {
                LocalDate start = (LocalDate) e[2];
                String exam = id(api.post("/exams", map("name", e[0], "examType", e[1], "weightage", "50.00",
                        "startDate", start.toString(), "endDate", start.plusDays(6).toString())));
                for (Grade g : grades) {
                    for (int i = 0; i < subjects.size(); i++) {
                        LocalDate date = start.plusDays(i);
                        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                            date = date.plusDays(1);
                        }
                        String paper = id(api.post("/exams/" + exam + "/schedules", map("classId", g.id(),
                                "subjectId", subjects.get(i), "examDate", date.toString(), "startTime", "09:30",
                                "endTime", "12:30", "maxMarks", "100.00", "passingMarks", "33.00", "room", "Hall " + g.level())));
                        for (String section : g.sections()) {
                            List<Map<String, Object>> marks = new ArrayList<>();
                            for (Pupil p : pupils) {
                                if (p.sectionId().equals(section)) {
                                    marks.add(map("studentId", p.id(), "marksObtained", String.valueOf(between(46, 98)), "absent", false));
                                }
                            }
                            api.post("/results/marks?sectionId=" + section, map("scheduleId", paper, "marks", marks));
                        }
                    }
                }
                api.post("/exams/" + exam + "/publish", null);
            }
            step.accept("exams");
        }

        /** Some weeks back, but inside the school year. */
        LocalDate examStart(int daysBack, int earliestAfterStart) {
            LocalDate wanted = today.minusDays(daysBack);
            LocalDate earliest = sessionStart.plusDays(earliestAfterStart);
            LocalDate start = wanted.isBefore(earliest) ? earliest : wanted;
            return start.getDayOfWeek() == DayOfWeek.SUNDAY ? start.plusDays(1) : start;
        }

        /**
         * Three pieces of homework for every class, each from the teacher of that subject, due over the
         * next few school days (2026-11-18): the parent's and the teacher's Homework pages were empty.
         */
        void homework() {
            String[][] tasks = {
                    {"Read the next chapter and write five new words with their meanings.", "Write a short paragraph about your favourite festival."},
                    {"Learn the poem by heart for recitation on Friday.", "Write ten sentences using the new words from the lesson."},
                    {"Exercise 4.2, questions 1 to 10, in your notebook.", "Practise the multiplication tables of 12 to 15."},
                    {"Draw and label the parts of a plant cell.", "Write down three examples of solids, liquids and gases at home."},
                    {"Mark the rivers of India on the outline map.", "Read pages 40 to 44 and answer the questions at the end."}};
            List<LocalDate> due = new ArrayList<>();
            for (LocalDate d = today.plusDays(1); due.size() < 3; d = d.plusDays(1)) {
                if (d.getDayOfWeek() != java.time.DayOfWeek.SUNDAY) {
                    due.add(d);
                }
            }
            for (Grade g : grades) {
                for (int si = 0; si < g.sections().size(); si++) {
                    for (int n = 0; n < 3; n++) {
                        int k = (g.level() + si + n * 2) % subjects.size();
                        Object[] teacher = STAFF[3 + k];
                        String email = (teacher[0] + "." + teacher[1]).toLowerCase() + DOMAIN;
                        api.postAs(email, "TEACHER", "/homework", map("sectionIds", List.of(g.sections().get(si)),
                                "subjectId", subjects.get(k), "body", tasks[k][(n + si) % 2], "dueOn", due.get(n).toString()));
                    }
                }
            }
            step.accept("homework");
        }

        void notices() {
            Object[][] notices = {
                    {"Parent-teacher meeting on Saturday", "Class teachers will meet parents of Grades 5 to 8 from 9:30 am to 12:30 pm. Report cards for the half-yearly examination will be shared.", "PARENTS", true},
                    {"Diwali holidays", "The school will remain closed for Diwali. Classes resume on the following Monday. Wishing all families a safe and happy festival.", "ALL", false},
                    {"Annual sports day practice", "Students taking part in sports day will practise after the last period on Tuesdays and Thursdays. Please send sports shoes.", "STUDENTS", false},
                    {"Staff meeting", "All teachers to meet in the library at 2:15 pm on Friday to plan the second term.", "STAFF", false}};
            for (Object[] n : notices) {
                String notice = id(api.post("/notices", map("title", n[0], "content", n[1], "audience", n[2], "pinned", n[3])));
                api.post("/notices/" + notice + "/publish", null);
            }
            step.accept("notices");
        }

        void enquiries() {
            String[][] list = {
                    {"Aarohi", "Mehta", "Smita", "MOTHER", "WALK_IN", null},
                    {"Vivaan", "Chopra", "Rakesh", "FATHER", "PHONE", "CONTACTED"},
                    {"Myra", "Saxena", "Pallavi", "MOTHER", "REFERRAL", "VISIT_BOOKED"},
                    {"Reyansh", "Agarwal", "Nitin", "FATHER", "WEBSITE", null},
                    {"Kiara", "Bose", "Moumita", "MOTHER", "SOCIAL_MEDIA", "CONTACTED"},
                    {"Atharv", "Desai", "Hemant", "FATHER", "NEWSPAPER", "VISIT_BOOKED"},
                    {"Navya", "Hegde", "Shruti", "MOTHER", "WALK_IN", "CLOSED"}};
            for (String[] e : list) {
                Grade g = grades.get((int) Math.floor(random() * grades.size()));
                String enquiry = id(api.post("/enquiries", map("childFirstName", e[0], "childLastName", e[1],
                        "parentFirstName", e[2], "parentLastName", e[1], "relationship", e[3], "phone", phone(),
                        "source", e[4], "classId", g.id(), "notes", "Demo enquiry")));
                String status = e[5];
                if ("CONTACTED".equals(status)) {
                    api.post("/enquiries/" + enquiry + "/status", map("status", status));
                } else if ("VISIT_BOOKED".equals(status)) {
                    api.post("/enquiries/" + enquiry + "/status", map("status", status,
                            "visitOn", today.plusDays(2).toString(), "visitTime", "11:00"));
                } else if ("CLOSED".equals(status)) {
                    api.post("/enquiries/" + enquiry + "/status", map("status", status, "reason", "Chose a school nearer home"));
                }
            }
            step.accept("enquiries");
        }

        /** A Grade 7 parent with this month's fee still to pay, so the Parent demo shows a balance. */
        void portal() {
            Pupil child = pupils.stream().filter(p -> p.gradeIndex() == 2 && owesThisMonth.contains(p.id())).findFirst()
                    .orElse(pupils.stream().filter(p -> p.gradeIndex() == 2).findFirst().orElseThrow());
            api.post("/portal-accounts/guardians/" + child.guardianId(), map("email", "parent" + DOMAIN,
                    "initialPassword", "Demo-" + UUID.randomUUID(), "linkExistingAccount", false));
            api.put("/portal-accounts/links/" + child.id() + "/" + child.guardianId(), map("portalAccess", true));
            api.post("/portal-accounts/students/" + child.id(), map("email", "student" + DOMAIN,
                    "initialPassword", "Demo-" + UUID.randomUUID()));
            step.accept("parent and student");
        }
    }
}
