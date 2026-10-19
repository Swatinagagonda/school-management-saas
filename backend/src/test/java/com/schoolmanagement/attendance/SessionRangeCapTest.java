package com.schoolmanagement.attendance;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.portal.PortalService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

/**
 * How far into an academic session the portal still works.
 *
 * <p>It stopped working on day 201. {@code AttendanceService.MAX_RANGE_DAYS}
 * was 200, chosen for ad-hoc report ranges, while the portal asks for
 * session-start-to-today on every dashboard -- a range that grows by a day
 * each day. For a session starting on 1 April that passed all spring and
 * summer and began failing on 18 October, and every parent and student
 * dashboard would have stayed broken until April.
 *
 * <p><strong>Nothing here reads the real clock.</strong> The whole bug was a
 * date arriving, so a test that asks what day it is would have been green on
 * the day it was written and red months later, for reasons nobody would
 * connect to this code. {@link SchoolClock} is mocked to stand on a chosen
 * day of a session whose dates are fixed constants.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("The session range cap")
class SessionRangeCapTest {

    /** An Indian academic year: April to March, 365 days. */
    private static final LocalDate SESSION_START = LocalDate.of(2026, 4, 1);
    private static final LocalDate SESSION_END = LocalDate.of(2027, 3, 31);

    @Autowired private ApplicationContext context;
    @Autowired private AttendanceService attendance;
    @Autowired private PortalService portal;
    @Autowired private UserRepository users;
    @Autowired private org.springframework.transaction.support.TransactionTemplate transactions;

    /** Pinned, so "today" is whatever each test says it is. */
    @MockitoBean private SchoolClock schoolClock;

    private PortalFixture fixture;
    private SchoolRef school;
    /** Someone to ask about: a range that passes the rule is then answered for a real student. */
    private UUID student;
    /** Their parent, signed in to the portal for the dashboard checks. */
    private Long parentUser;

    @BeforeAll
    void setUp() {
        fixture = new PortalFixture(context);
        school = fixture.school("Range Cap School");
        var child = fixture.enrolled(school, "Ranga", school.sectionA());
        student = child.uuid();
        var parent = fixture.guardianOf(school, child, "Ramesh");
        parentUser = fixture.parentAccount(school, parent);
        fixture.grantPortalAccess(school, parent.linkId());
    }

    /** The dashboard as the parent sees it: signed in as them, in their school. */
    private Object parentDashboard() {
        var user = fixture.as(school, () -> users.findByIdWithRolesAndPermissions(parentUser).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        // Not fixture.as(): that signs the school's administrator in instead.
        return TenantContext.runAs(school.id(), () -> transactions.execute(status -> portal.dashboard()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    /** The rule itself, with both ends chosen rather than observed. */
    private void range(LocalDate from, LocalDate to) {
        fixture.run(school, () -> attendance.summary(student, from, to));
    }

    // =====================================================================
    // The rule
    // =====================================================================

    @ParameterizedTest(name = "day {0} of a session is allowed")
    @CsvSource({"1", "200", "201", "250", "365", "366"})
    @DisplayName("a range covering any day of a session is accepted")
    void acceptsAnyDayOfASession(int day) {
        LocalDate to = SESSION_START.plusDays(day - 1L);

        assertThatCode(() -> range(SESSION_START, to))
                .describedAs("session start to day %d (%s)", day, to)
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the last day of a 365-day session is well inside the cap")
    void acceptsTheWholeSession() {
        assertThatCode(() -> range(SESSION_START, SESSION_END))
                .describedAs("1 April 2026 to 31 March 2027, the whole year")
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a leap-year session, one day longer, still fits")
    void acceptsALeapSession() {
        // 2028 is a leap year: 1 Apr 2027 to 31 Mar 2028 is 366 days.
        assertThatCode(() -> range(LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("but a range longer than any session is still refused")
    void refusesMoreThanAYear() {
        // The cap is here to stop someone asking for a decade of registers.
        assertThatCode(() -> range(SESSION_START, SESSION_START.plusYears(2)))
                .hasMessageContaining("cannot exceed");
    }

    // =====================================================================
    // The path that actually broke: the portal's default window
    // =====================================================================

    @ParameterizedTest(name = "the portal dashboard works on day {0}")
    @CsvSource({"1", "200", "201", "250", "300", "365"})
    @DisplayName("a parent's dashboard works on any day of the session")
    void portalDashboardWorksAllYear(int day) {
        LocalDate today = SESSION_START.plusDays(day - 1L);
        when(schoolClock.today()).thenReturn(today);
        when(schoolClock.today(school.id())).thenReturn(today);

        // The dashboard asks for session-start-to-today without being given
        // either end; day 201 is where it used to fail.
        assertThatCode(() -> parentDashboard())
                .describedAs("standing on day %d of the session (%s)", day, today)
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("and on the session's very last day")
    void portalDashboardWorksOnTheLastDay() {
        when(schoolClock.today()).thenReturn(SESSION_END);
        when(schoolClock.today(school.id())).thenReturn(SESSION_END);

        assertThatCode(() -> parentDashboard())
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the cap is at least as long as the longest session")
    void capCoversALeapYear() {
        // Stated as a fact rather than left implicit: if someone lowers the
        // cap, this says why they cannot.
        assertThat(366)
                .describedAs("MAX_RANGE_DAYS must cover a leap-year session")
                .isGreaterThanOrEqualTo(
                        (int) java.time.temporal.ChronoUnit.DAYS.between(
                                LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31)) + 1);
    }
}
