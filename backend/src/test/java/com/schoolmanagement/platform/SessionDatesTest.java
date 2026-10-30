package com.schoolmanagement.platform;

import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.platform.session.AcademicSessionService;
import com.schoolmanagement.platform.session.dto.AcademicSessionRequest;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Editing a session's dates: allowed, and longer is always fine, but never
 * shortened past days whose registers are already marked. The fixture's
 * session runs 1 April 2026 to 31 March 2027; registers are marked on
 * 6 April and 26 October 2026.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Editing a session's dates")
class SessionDatesTest {

    private static final LocalDate FIRST_MARKED = LocalDate.of(2026, 4, 6);
    private static final LocalDate LAST_MARKED = LocalDate.of(2026, 10, 26);

    @Autowired private ApplicationContext context;
    @Autowired private AcademicSessionService sessions;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private AttendanceService attendance;

    private PortalFixture fixture;
    private SchoolRef school;
    private UUID session;

    @BeforeEach
    void setUp() {
        fixture = new PortalFixture(context);
        school = fixture.school("SessionDates");
        StudentRef asha = fixture.enrolled(school, "Asha", school.sectionA());
        for (LocalDate day : List.of(FIRST_MARKED, LAST_MARKED)) {
            fixture.as(school, () -> attendance.mark(new MarkAttendanceRequest(school.sectionA().id(), day,
                    List.of(new StudentAttendanceEntry(asha.uuid(), AttendanceStatus.PRESENT, null)), false)));
        }
        session = fixture.as(school, () -> sessionRepository.findByCurrentTrue().orElseThrow().getUuid());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private AcademicSessionResponse edit(String name, LocalDate from, LocalDate to) {
        return fixture.as(school, () -> sessions.update(session, new AcademicSessionRequest(name, from, to)));
    }

    @Test
    @DisplayName("the name and dates change; making it longer is always fine")
    void edits() {
        AcademicSessionResponse longer = edit("2026-27", LocalDate.of(2026, 3, 25), LocalDate.of(2027, 4, 15));
        assertThat(longer.name()).isEqualTo("2026-27");
        assertThat(longer.startDate()).isEqualTo(LocalDate.of(2026, 3, 25));
        assertThat(longer.endDate()).isEqualTo(LocalDate.of(2027, 4, 15));
        // Up to the marked days exactly is still fine.
        assertThat(edit("2026-27", FIRST_MARKED, LAST_MARKED).startDate()).isEqualTo(FIRST_MARKED);
    }

    @Test
    @DisplayName("never shortened past a marked register, at either end, with the day named")
    void keepsMarkedDaysInside() {
        assertThatThrownBy(() -> edit("2026-2027", LocalDate.of(2026, 4, 10), LocalDate.of(2027, 3, 31)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Attendance is already marked on 6 Apr 2026, before the new start date");
        assertThatThrownBy(() -> edit("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 10, 20)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Attendance is already marked on 26 Oct 2026, after the new end date");
        // Nothing was changed by either refusal.
        AcademicSessionResponse now = fixture.as(school, () -> sessions.getCurrent());
        assertThat(now.startDate()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(now.endDate()).isEqualTo(LocalDate.of(2027, 3, 31));
    }

    @Test
    @DisplayName("the old rules still hold: the end after the start, and no overlap with another session")
    void oldRules() {
        assertThatThrownBy(() -> edit("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1)))
                .hasMessageContaining("end date must be after the start date");
        fixture.as(school, () -> sessions.create(new AcademicSessionRequest(
                "2027-2028", LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31))));
        assertThatThrownBy(() -> edit("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 6, 30)))
                .isInstanceOf(RuntimeException.class);
    }
}
