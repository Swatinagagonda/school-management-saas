package com.schoolmanagement.attendance.staff;

import tools.jackson.databind.ObjectMapper;
import com.schoolmanagement.attendance.staff.dto.CheckinSettingsRequest;
import com.schoolmanagement.attendance.staff.dto.MarkStaffDayRequest;
import com.schoolmanagement.attendance.staff.dto.ScanOutcome;
import com.schoolmanagement.attendance.staff.dto.ScanRequest;
import com.schoolmanagement.attendance.staff.dto.ScanResult;
import com.schoolmanagement.attendance.staff.dto.StaffDayBoard;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Staff check-in by ID card, and the staff register by hand.
 *
 * <p>Scans are made at fixed instants in the school's own time (India), so
 * "on time" and "late" are checked against the clock the school keeps, not
 * the moment the suite runs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff check-in")
class StaffCheckinTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalDate DAY = LocalDate.of(2026, 9, 1);
    private static final Instant EIGHT_FIFTY = at(8, 50);
    private static final Instant NINE_TWENTY = at(9, 20);

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private StaffCheckinService checkin;
    @Autowired private StaffService staffService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    private Long schoolId;

    private static Instant at(int hour, int minute) {
        return ZonedDateTime.of(DAY, LocalTime.of(hour, minute), IST).toInstant();
    }

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Checkin");
        signInAs(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "SC" + u, "sc" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private Long user(Long school, String roleCode) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Gate", "Keeper");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = user(school, roleCode);
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private String token(Long school, String roleCode) {
        Long userId = user(school, roleCode);
        User user = in(school, () -> userRepository.findById(userId).orElseThrow());
        return jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private StaffDetail hire(Long school, String first) {
        return in(school, () -> staffService.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("75000.00"), null)));
    }

    private String card(Long school, StaffDetail staff) {
        return in(school, () -> staffService.card(staff.id())).qrPayload();
    }

    private ScanResult scan(String code, Instant when) {
        return scan(code, when, "127.0.0.1", null, null);
    }

    private ScanResult scan(String code, Instant when, String address, Double lat, Double lon) {
        return as(() -> checkin.scanAt(new ScanRequest(code, lat, lon, lat == null ? null : 15.0), address, when));
    }

    private void settings(CheckinSettingsRequest request) {
        as(() -> checkin.updateSettings(request, "127.0.0.1"));
    }

    // =====================================================================

    @Nested
    @DisplayName("Scanning")
    class Scanning {

        @Test
        @DisplayName("a card scanned before the cutoff marks Present, and the count goes up")
        void onTime() {
            StaffDetail priya = hire(schoolId, "Priya");

            ScanResult result = scan(card(schoolId, priya), EIGHT_FIFTY);

            assertThat(result.outcome()).isEqualTo(ScanOutcome.MARKED);
            assertThat(result.status()).isEqualTo(StaffAttendanceStatus.PRESENT);
            assertThat(result.name()).isEqualTo("Priya Teacher");
            assertThat(result.checkInAt()).isEqualTo(EIGHT_FIFTY);
            assertThat(result.atSchoolToday()).isEqualTo(1);
            assertThat(result.message()).isEqualTo("Present · 08:50");
        }

        @Test
        @DisplayName("after the cutoff the same scan marks Late, with no extra step")
        void late() {
            StaffDetail ravi = hire(schoolId, "Ravi");

            ScanResult result = scan(card(schoolId, ravi), NINE_TWENTY);

            assertThat(result.outcome()).isEqualTo(ScanOutcome.MARKED);
            assertThat(result.status()).isEqualTo(StaffAttendanceStatus.LATE);
            assertThat(result.message()).isEqualTo("Late · 09:20");
        }

        @Test
        @DisplayName("the school chooses when late starts")
        void cutoffIsTheSchools() {
            settings(new CheckinSettingsRequest(LocalTime.of(9, 30), false, null, null, 200, false, null));
            StaffDetail ravi = hire(schoolId, "Ravi");

            assertThat(scan(card(schoolId, ravi), NINE_TWENTY).status()).isEqualTo(StaffAttendanceStatus.PRESENT);
        }

        @Test
        @DisplayName("scanning the same card again says so and changes nothing")
        void duplicate() {
            StaffDetail priya = hire(schoolId, "Priya");
            String code = card(schoolId, priya);
            scan(code, EIGHT_FIFTY);

            ScanResult again = scan(code, NINE_TWENTY);

            assertThat(again.outcome()).isEqualTo(ScanOutcome.ALREADY_MARKED);
            assertThat(again.status()).isEqualTo(StaffAttendanceStatus.PRESENT);
            assertThat(again.checkInAt()).isEqualTo(EIGHT_FIFTY);
            assertThat(again.atSchoolToday()).isEqualTo(1);
            assertThat(again.message()).isEqualTo("Already marked Present at 08:50.");
        }

        @Test
        @DisplayName("twenty cards in a row are twenty people present")
        void twenty() {
            List<String> cards = new java.util.ArrayList<>();
            for (int i = 1; i <= 20; i++) {
                cards.add(card(schoolId, hire(schoolId, "Staff" + i)));
            }
            ScanResult last = null;
            for (int i = 0; i < cards.size(); i++) {
                last = scan(cards.get(i), EIGHT_FIFTY.plusSeconds(i * 3L));
                assertThat(last.outcome()).isEqualTo(ScanOutcome.MARKED);
            }
            assertThat(last.atSchoolToday()).isEqualTo(20);
        }

        @Test
        @DisplayName("anything that is not one of our cards is refused without a lookup")
        void notACard() {
            assertThat(scan("https://pay.example/upi?x=1", EIGHT_FIFTY).outcome()).isEqualTo(ScanOutcome.UNKNOWN_CARD);
            assertThat(scan("SMSTAFF1:not-hex", EIGHT_FIFTY).outcome()).isEqualTo(ScanOutcome.UNKNOWN_CARD);
            assertThat(scan("SMSTAFF1:" + "0".repeat(32), EIGHT_FIFTY).outcome()).isEqualTo(ScanOutcome.UNKNOWN_CARD);
        }

        @Test
        @DisplayName("a replaced card stops working; the new one works")
        void replacedCard() {
            StaffDetail priya = hire(schoolId, "Priya");
            String old = card(schoolId, priya);
            String fresh = as(() -> staffService.reissueCard(priya.id())).qrPayload();

            ScanResult withOld = scan(old, EIGHT_FIFTY);
            assertThat(withOld.outcome()).isEqualTo(ScanOutcome.UNKNOWN_CARD);
            assertThat(withOld.name()).isNull();
            assertThat(scan(fresh, EIGHT_FIFTY).outcome()).isEqualTo(ScanOutcome.MARKED);
        }

        @Test
        @DisplayName("someone who has left is shown, but not marked")
        void notActive() {
            StaffDetail gone = hire(schoolId, "Gone");
            String code = card(schoolId, gone);
            as(() -> staffService.changeStatus(gone.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));

            ScanResult result = scan(code, EIGHT_FIFTY);

            assertThat(result.outcome()).isEqualTo(ScanOutcome.NOT_ACTIVE);
            assertThat(result.name()).isEqualTo("Gone Teacher");
            assertThat(result.atSchoolToday()).isZero();
        }

        @Test
        @DisplayName("someone marked absent who then arrives is checked in")
        void absentThenArrives() {
            StaffDetail priya = hire(schoolId, "Priya");
            as(() -> checkin.markDay(new MarkStaffDayRequest(DAY, List.of(
                    new MarkStaffDayRequest.Entry(priya.id(), StaffAttendanceStatus.ABSENT, null)))));

            ScanResult result = scan(card(schoolId, priya), NINE_TWENTY);

            assertThat(result.outcome()).isEqualTo(ScanOutcome.MARKED);
            assertThat(result.status()).isEqualTo(StaffAttendanceStatus.LATE);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Proxy-attendance checks")
    class ProxyChecks {

        @Test
        @DisplayName("with the location check on, a scan from across town is refused and names nobody")
        void location() {
            settings(new CheckinSettingsRequest(LocalTime.of(9, 15), true,
                    new BigDecimal("12.305200"), new BigDecimal("76.655100"), 200, false, null));
            StaffDetail priya = hire(schoolId, "Priya");
            String code = card(schoolId, priya);

            ScanResult away = scan(code, EIGHT_FIFTY, "8.8.8.8", 12.3500, 76.6551);
            assertThat(away.outcome()).isEqualTo(ScanOutcome.BLOCKED);
            assertThat(away.name()).isNull();
            assertThat(away.message()).contains("m from school");

            assertThat(scan(code, EIGHT_FIFTY, "8.8.8.8", null, null).outcome()).isEqualTo(ScanOutcome.BLOCKED);
            assertThat(scan(code, EIGHT_FIFTY, "8.8.8.8", 12.3053, 76.6551).outcome()).isEqualTo(ScanOutcome.MARKED);
        }

        @Test
        @DisplayName("with the network check on, the school's address passes and another is refused")
        void network() {
            settings(new CheckinSettingsRequest(LocalTime.of(9, 15), false, null, null, 200, true, "103.21.4.0/24"));
            StaffDetail priya = hire(schoolId, "Priya");
            String code = card(schoolId, priya);

            assertThat(scan(code, EIGHT_FIFTY, "49.36.1.1", null, null).outcome()).isEqualTo(ScanOutcome.BLOCKED);
            assertThat(scan(code, EIGHT_FIFTY, "103.21.4.77", null, null).outcome()).isEqualTo(ScanOutcome.MARKED);
        }

        @Test
        @DisplayName("settings that could never pass are refused")
        void badSettings() {
            assertThatThrownBy(() -> settings(new CheckinSettingsRequest(LocalTime.of(9, 15), true,
                    null, null, 200, false, null)))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("school's location");
            assertThatThrownBy(() -> settings(new CheckinSettingsRequest(LocalTime.of(9, 15), false,
                    null, null, 200, true, "")))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("internet address");
            assertThatThrownBy(() -> settings(new CheckinSettingsRequest(LocalTime.of(9, 15), false,
                    null, null, 200, true, "school.example.com")))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not an internet address");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("The register by hand")
    class Register {

        @Test
        @DisplayName("the day board lists everyone active, what each is marked, and who is not yet marked")
        void board() {
            StaffDetail priya = hire(schoolId, "Priya");
            StaffDetail ravi = hire(schoolId, "Ravi");
            hire(schoolId, "Uma");
            scan(card(schoolId, priya), EIGHT_FIFTY);
            as(() -> checkin.markDay(new MarkStaffDayRequest(DAY, List.of(
                    new MarkStaffDayRequest.Entry(ravi.id(), StaffAttendanceStatus.LEAVE, "Wedding")))));

            StaffDayBoard board = as(() -> checkin.board(DAY));

            assertThat(board.staff()).extracting(StaffDayBoard.Entry::name)
                    .containsExactly("Priya Teacher", "Ravi Teacher", "Uma Teacher");
            assertThat(board.atSchool()).isEqualTo(1);
            assertThat(board.notMarked()).isEqualTo(1);
            StaffDayBoard.Entry priyaEntry = board.staff().getFirst();
            assertThat(priyaEntry.source()).isEqualTo(AttendanceSource.QR);
            assertThat(priyaEntry.checkInAt()).isEqualTo(EIGHT_FIFTY);
            assertThat(board.staff().get(1).remarks()).isEqualTo("Wedding");
        }

        @Test
        @DisplayName("correcting a scanned day by hand keeps the check-in time")
        void correctionKeepsTime() {
            StaffDetail priya = hire(schoolId, "Priya");
            scan(card(schoolId, priya), NINE_TWENTY);

            StaffDayBoard board = as(() -> checkin.markDay(new MarkStaffDayRequest(DAY, List.of(
                    new MarkStaffDayRequest.Entry(priya.id(), StaffAttendanceStatus.PRESENT, "Bus broke down")))));

            StaffDayBoard.Entry entry = board.staff().getFirst();
            assertThat(entry.status()).isEqualTo(StaffAttendanceStatus.PRESENT);
            assertThat(entry.checkInAt()).isEqualTo(NINE_TWENTY);
        }

        @Test
        @DisplayName("a future day cannot be marked")
        void future() {
            StaffDetail priya = hire(schoolId, "Priya");
            assertThatThrownBy(() -> as(() -> checkin.markDay(new MarkStaffDayRequest(
                    LocalDate.now(IST).plusDays(2),
                    List.of(new MarkStaffDayRequest.Entry(priya.id(), StaffAttendanceStatus.PRESENT, null))))))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("future");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Schools and permissions")
    class Isolation {

        @Test
        @DisplayName("another school's card is unknown here, and our register is not visible there")
        void schools() {
            Long other = newSchool("Other");
            StaffDetail theirs = hire(other, "Their");
            StaffDetail ours = hire(schoolId, "Ours");
            scan(card(schoolId, ours), EIGHT_FIFTY);

            assertThat(scan(card(other, theirs), EIGHT_FIFTY).outcome()).isEqualTo(ScanOutcome.UNKNOWN_CARD);
            StaffDayBoard theirBoard = in(other, () -> checkin.board(DAY));
            assertThat(theirBoard.staff()).extracting(StaffDayBoard.Entry::name).containsExactly("Their Teacher");
            assertThat(theirBoard.atSchool()).isZero();
        }

        @Test
        @DisplayName("only roles with staff_attendance:mark may scan; a teacher may not see a card's QR code")
        void permissions() throws Exception {
            StaffDetail priya = hire(schoolId, "Priya");
            String body = json.writeValueAsString(new ScanRequest(card(schoolId, priya), null, null, null));

            mvc.perform(post("/api/v1/staff-attendance/scan").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("Authorization", "Bearer " + token(schoolId, "TEACHER")))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/staff/" + priya.id() + "/checkin-card")
                            .header("Authorization", "Bearer " + token(schoolId, "ACCOUNTANT")))
                    .andExpect(status().isForbidden());

            mvc.perform(post("/api/v1/staff-attendance/scan").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("Authorization", "Bearer " + token(schoolId, "SCHOOL_ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("MARKED"))
                    .andExpect(jsonPath("$.atSchoolToday").value(1));
        }

        @Test
        @DisplayName("the staff list and profile never carry a card's QR code")
        void tokenStaysOffTheProfile() throws Exception {
            StaffDetail priya = hire(schoolId, "Priya");
            String payload = card(schoolId, priya);
            String admin = token(schoolId, "SCHOOL_ADMIN");

            String profile = mvc.perform(get("/api/v1/staff/" + priya.id()).header("Authorization", "Bearer " + admin))
                    .andReturn().getResponse().getContentAsString();
            String list = mvc.perform(get("/api/v1/staff").header("Authorization", "Bearer " + admin))
                    .andReturn().getResponse().getContentAsString();
            String secret = payload.substring(payload.length() - 32).toLowerCase(java.util.Locale.ROOT);
            assertThat(profile).doesNotContain(secret);
            assertThat(list).doesNotContain(secret);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Where a scan came from (Phase 16 review, findings 2 and 3)")
    class Origin {

        @Test
        @DisplayName("each scan keeps its address, distance from school, accuracy and the check that let it in")
        void recorded() {
            settings(new CheckinSettingsRequest(LocalTime.of(9, 15), true,
                    new BigDecimal("12.305200"), new BigDecimal("76.655100"), 200, false, null));
            StaffDetail priya = hire(schoolId, "Priya");
            StaffDetail ravi = hire(schoolId, "Ravi");
            scan(card(schoolId, priya), EIGHT_FIFTY, "103.21.4.77", 12.3053, 76.6551);
            as(() -> checkin.markDay(new MarkStaffDayRequest(DAY, List.of(
                    new MarkStaffDayRequest.Entry(ravi.id(), StaffAttendanceStatus.PRESENT, null)))));

            StaffDayBoard board = as(() -> checkin.board(DAY));

            StaffDayBoard.ScanFrom from = board.staff().stream()
                    .filter(e -> e.name().equals("Priya Teacher")).findFirst().orElseThrow().scanFrom();
            assertThat(from.address()).isEqualTo("103.21.4.77");
            assertThat(from.distanceMeters()).isBetween(10, 12);
            assertThat(from.accuracyMeters()).isEqualTo(15);
            assertThat(from.via()).isEqualTo(SiteCheck.Via.LOCATION);
            // Marked by hand: nothing to say.
            assertThat(board.staff().stream().filter(e -> e.name().equals("Ravi Teacher"))
                    .findFirst().orElseThrow().scanFrom()).isNull();
        }

        @Test
        @DisplayName("a repeat scan does not overwrite where the first one came from")
        void firstScanKept() {
            StaffDetail priya = hire(schoolId, "Priya");
            String code = card(schoolId, priya);
            scan(code, EIGHT_FIFTY, "103.21.4.77", null, null);
            scan(code, NINE_TWENTY, "49.36.1.1", null, null);

            StaffDayBoard.ScanFrom from = as(() -> checkin.board(DAY)).staff().get(0).scanFrom();
            assertThat(from.address()).isEqualTo("103.21.4.77");
            assertThat(from.via()).isEqualTo(SiteCheck.Via.NONE);
        }

        @Test
        @DisplayName("a forged X-Forwarded-For header does not get a scan past the network check")
        void forgedForwardedFor() throws Exception {
            settings(new CheckinSettingsRequest(LocalTime.of(9, 15), false, null, null, 200, true, "103.21.4.0/24"));
            StaffDetail priya = hire(schoolId, "Priya");
            String body = json.writeValueAsString(new ScanRequest(card(schoolId, priya), null, null, null));

            mvc.perform(post("/api/v1/staff-attendance/scan").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("X-Forwarded-For", "103.21.4.77")
                            .header("Forwarded", "for=103.21.4.77")
                            .header("Authorization", "Bearer " + token(schoolId, "SCHOOL_ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("BLOCKED"))
                    .andExpect(jsonPath("$.name").doesNotExist());
        }
    }
}
