package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.hiring.HiringService.CandidateDetail;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

/**
 * Joining, step H3 (owner, 2026-12-16). Only from Offer sent, so an offer letter always comes first. One save makes the
 * staff record (through the staff service, as the Staff screen does), marks the candidate Joined and links the two;
 * if anything fails, nothing is saved. Once only: the candidate is locked while it happens, and the database lets one
 * staff record belong to one candidate (V84). The form comes filled from the candidate, so nothing is typed twice.
 * The offered pay fills the salary only for someone who may see the pay and set salaries; a salary is kept only from
 * someone who may set salaries. They are marked on the day they join, or after: a staff record's joining date is
 * never in the future.
 */
@Service
public class HiringJoinService {

    public static final String JOINED = "HIRING_CANDIDATE_JOINED";
    static final String SALARY = "payroll:manage";

    /** The staff form, filled from the candidate. */
    public record JoinForm(String firstName, String lastName, String phone, String email, String designation,
                           StaffType staffType, UUID campusId, LocalDate joiningDate, BigDecimal basicSalary,
                           long version) {
    }

    /** The staff record as completed by the office, and the candidate's version seen. */
    public record JoinRequest(@Valid @NotNull(message = "Fill in the staff details") StaffRequest staff, Long version) {
    }

    private final HiringService hiring;
    private final CandidateRepository candidates;
    private final HiringLetterRepository letters;
    private final StaffService staffService;
    private final StaffRepository staffRepository;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final AuditLogService audit;

    public HiringJoinService(HiringService hiring, CandidateRepository candidates, HiringLetterRepository letters,
                             StaffService staffService, StaffRepository staffRepository, CurrentUser currentUser,
                             SchoolClock clock, AuditLogService audit) {
        this.hiring = hiring;
        this.candidates = candidates;
        this.letters = letters;
        this.staffService = staffService;
        this.staffRepository = staffRepository;
        this.currentUser = currentUser;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public JoinForm form(UUID id) {
        Candidate c = hiring.findCandidate(id);
        requireOfferSent(c);
        LocalDate joining = letters.findByCandidateOrderByIssuedOnDescIdDesc(c).stream()
                .filter(l -> l.getKind() == LetterKind.OFFER && l.getJoiningOn() != null)
                .max(Comparator.comparing(HiringLetter::getIssuedOn).thenComparing(HiringLetter::getId))
                .map(HiringLetter::getJoiningOn).orElse(clock.today());
        // A staff record's joining date is never in the future (the staff rule), so before the proposed day it is today.
        if (joining.isAfter(clock.today())) {
            joining = clock.today();
        }
        boolean salary = currentUser.has(HiringService.PAY) && currentUser.has(SALARY);
        return new JoinForm(c.getFirstName(), c.getLastName(), c.getPhone(), c.getEmail(), c.getAppliedFor(),
                c.getStaffType(), c.getCampus() == null ? null : c.getCampus().getUuid(), joining,
                salary ? c.getOfferedPay() : null, c.getVersion() == null ? 0 : c.getVersion());
    }

    @Transactional
    public CandidateDetail join(UUID id, JoinRequest request) {
        Candidate c = candidates.findByUuidForUpdate(id).orElseThrow(() -> ResourceNotFoundException.of("Candidate", id));
        if (c.getStage() == HiringStage.JOINED) {
            throw new BusinessRuleException(c.fullName() + " has already joined"
                    + (c.getStaff() == null ? "." : " as " + c.getStaff().getEmployeeNumber() + "."));
        }
        HiringService.checkVersion(c, request.version());
        requireOfferSent(c);

        StaffRequest s = request.staff();
        // A salary is set only by someone who may set salaries, as on the staff record itself.
        BigDecimal salary = currentUser.has(SALARY) ? s.basicSalary() : null;
        StaffRequest made = new StaffRequest(s.firstName(), s.lastName(), s.gender(), s.phone(), s.designation(),
                s.staffType(), s.joiningDate(), s.dateOfBirth(), s.campusId(), s.email(), s.address(), s.city(),
                s.department(), s.qualification(), s.experienceYears(), salary, s.login(), s.bloodGroup());
        StaffDetail hired = staffService.hire(made);
        Staff staff = staffRepository.findByUuid(hired.id())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", hired.id()));
        c.joined(staff, clock.today());
        try {
            candidates.saveAndFlush(c);
        } catch (DataIntegrityViolationException twice) {
            throw new BusinessRuleException(c.fullName() + " has already joined. Nothing was saved.");
        }
        audit.record(JOINED, "HIRING_CANDIDATE", c.getUuid().toString(), null,
                Map.of("staff", staff.getUuid().toString(), "employeeNumber", staff.getEmployeeNumber()));
        return hiring.detailOf(c);
    }

    private static void requireOfferSent(Candidate c) {
        if (c.getStage() != HiringStage.OFFER_SENT) {
            throw new BusinessRuleException("Joining comes after the offer letter: " + c.fullName() + " is "
                    + HiringService.label(c.getStage()) + ".");
        }
    }
}
