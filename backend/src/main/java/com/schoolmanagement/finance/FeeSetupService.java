package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ConcessionResponse;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemResponse;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FeeStructureResponse;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Fee configuration: what the school charges, and who pays less (FEE-1..FEE-3).
 *
 * <p>Separated from invoicing because these are slow-moving decisions made once
 * a year by an administrator, while invoicing runs monthly and payments run all
 * day. Mixing them would put a rarely-used admin screen in the same class as
 * the hottest write path in the product.
 */
@Service
public class FeeSetupService {

    private static final Logger log = LoggerFactory.getLogger(FeeSetupService.class);

    private final FeeHeadRepository headRepository;
    private final FeeStructureRepository structureRepository;
    private final StudentConcessionRepository concessionRepository;
    private final StudentRepository studentRepository;
    private final CampusRepository campusRepository;
    private final AcademicStructureService academics;
    private final CurrentUser currentUser;
    private final LateFeeService lateFees;
    private final com.schoolmanagement.platform.session.AcademicSessionRepository sessions;
    private final InvoiceRepository invoices;
    private final com.schoolmanagement.common.audit.AuditLogService audit;

    /** Recorded in the audit log when a discount is removed, with who, when and why (owner, 2026-12-07). */
    public static final String CONCESSION_REMOVED = "CONCESSION_REMOVED";

    public FeeSetupService(FeeHeadRepository headRepository,
                           FeeStructureRepository structureRepository,
                           StudentConcessionRepository concessionRepository,
                           StudentRepository studentRepository,
                           CampusRepository campusRepository,
                           AcademicStructureService academics,
                           CurrentUser currentUser,
                           LateFeeService lateFees,
                           com.schoolmanagement.platform.session.AcademicSessionRepository sessions,
                           InvoiceRepository invoices,
                           com.schoolmanagement.common.audit.AuditLogService audit) {
        this.headRepository = headRepository;
        this.structureRepository = structureRepository;
        this.concessionRepository = concessionRepository;
        this.studentRepository = studentRepository;
        this.campusRepository = campusRepository;
        this.academics = academics;
        this.currentUser = currentUser;
        this.lateFees = lateFees;
        this.sessions = sessions;
        this.invoices = invoices;
        this.audit = audit;
    }

    // =====================================================================
    // Fee heads (FEE-1)
    // =====================================================================

    @Transactional(readOnly = true)
    public List<FeeHeadResponse> listHeads() {
        return headRepository.findAllByDeletedAtIsNullOrderByDisplayOrderAscNameAsc().stream()
                .map(FeeSetupService::toResponse)
                .toList();
    }

    @Transactional
    public FeeHeadResponse createHead(FeeHeadRequest request) {
        String code = request.code().toUpperCase(Locale.ROOT);

        headRepository.findByCodeAndDeletedAtIsNull(code).ifPresent(existing -> {
            throw DuplicateResourceException.of("Fee head", "code", code);
        });

        FeeHead head = new FeeHead(request.name(), code, request.headType());
        head.setDefaultAmount(request.defaultAmount());
        head.setRefundable(request.refundable());
        head.setDisplayOrder(request.displayOrder());

        return toResponse(headRepository.save(head));
    }

    @Transactional
    public FeeHeadResponse updateHead(UUID id, FeeHeadRequest request) {
        FeeHead head = findHead(id);
        String code = request.code().toUpperCase(Locale.ROOT);

        headRepository.findByCodeAndDeletedAtIsNull(code)
                .filter(other -> !other.getId().equals(head.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Fee head", "code", code);
                });

        head.setName(request.name());
        head.setCode(code);
        head.setHeadType(request.headType());
        head.setDefaultAmount(request.defaultAmount());
        head.setRefundable(request.refundable());
        head.setDisplayOrder(request.displayOrder());

        return toResponse(headRepository.save(head));
    }

    /**
     * Archives a fee head.
     *
     * <p>Soft delete, always. Invoice items reference the head, and historical
     * invoices must keep showing what they charged for. The partial unique
     * index on the code excludes deleted rows, so the code can be reused.
     */
    @Transactional
    public void deleteHead(UUID id) {
        FeeHead head = findHead(id);
        head.markDeleted();
        headRepository.save(head);
        log.info("Archived fee head {}", head.getId());
    }

    // =====================================================================
    // Fee structures (FEE-2)
    // =====================================================================

    @Transactional(readOnly = true)
    public List<FeeStructureResponse> listStructures() {
        AcademicSession session = academics.requireCurrentSession();

        return structureRepository.findBySession(session.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FeeStructureResponse createStructure(FeeStructureRequest request) {
        AcademicSession session = academics.requireCurrentSession();
        SchoolClass schoolClass = academics.findClass(request.classId());

        FeeStructure structure = new FeeStructure(session, schoolClass, request.name());
        structure.setAmountsYearly(Boolean.TRUE.equals(request.amountsYearly()));
        if (request.campusId() != null) {
            structure.setCampus(campusRepository.findByUuid(request.campusId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Campus", request.campusId())));
        }

        applyItems(structure, request.items());

        try {
            return toResponse(structureRepository.saveAndFlush(structure));
        } catch (DataIntegrityViolationException exception) {
            // Two partial unique indexes guard this, one school-wide and one
            // per campus; either way the answer is the same.
            throw new BusinessRuleException(
                    "%s already has a fee structure for this session and campus."
                            .formatted(schoolClass.getName()));
        }
    }

    @Transactional
    public FeeStructureResponse updateStructure(UUID id, FeeStructureRequest request) {
        FeeStructure structure = findStructure(id);

        structure.setName(request.name());
        // Left as it was when not sent, so an older screen cannot switch a yearly list back by accident.
        if (request.amountsYearly() != null) {
            structure.setAmountsYearly(request.amountsYearly());
        }
        // orphanRemoval deletes the old items; the new set replaces them
        // wholesale rather than being diffed, because a structure is edited
        // rarely and as a unit.
        structure.clearItems();
        applyItems(structure, request.items());

        return toResponse(structureRepository.save(structure));
    }

    @Transactional
    public void deactivateStructure(UUID id) {
        FeeStructure structure = findStructure(id);
        structure.setActive(false);
        structureRepository.save(structure);
    }

    // =====================================================================
    // Copy from last year (owner, 2026-12-07)
    // =====================================================================

    /** Last school year's class fee lists, and how many could be copied into this one. Read only. */
    @Transactional(readOnly = true)
    public com.schoolmanagement.finance.dto.LastYearFees lastYear() {
        AcademicSession current = academics.requireCurrentSession();
        AcademicSession last = previousSession(current);
        if (last == null) {
            return new com.schoolmanagement.finance.dto.LastYearFees(null, 0, 0);
        }
        List<FeeStructure> lists = activeLists(last);
        Set<String> taken = scopes(activeLists(current));
        int copyable = (int) lists.stream()
                .filter(list -> !list.getSchoolClass().isDeleted() && !taken.contains(scope(list)))
                .count();
        return new com.schoolmanagement.finance.dto.LastYearFees(last.getName(), lists.size(), copyable);
    }

    /**
     * Copies last school year's class fee lists into this one, item by item and amount by amount, for every class
     * that has none yet. Nothing already set this year changes; an archived fee head is left out.
     */
    @Transactional
    public com.schoolmanagement.finance.dto.CopyResult copyFromLastYear() {
        AcademicSession current = academics.requireCurrentSession();
        AcademicSession last = previousSession(current);
        if (last == null) {
            throw new BusinessRuleException("There is no earlier school year to copy fees from.");
        }
        Set<String> taken = scopes(activeLists(current));
        int copied = 0;
        List<String> skipped = new ArrayList<>();
        for (FeeStructure old : activeLists(last)) {
            String className = old.getSchoolClass().getName();
            if (old.getSchoolClass().isDeleted()) {
                skipped.add(className + ": the class was removed");
                continue;
            }
            if (!taken.add(scope(old))) {
                skipped.add(className + ": already has fees this year");
                continue;
            }
            FeeStructure copy = new FeeStructure(current, old.getSchoolClass(), old.getName());
            copy.setCampus(old.getCampus());
            copy.setAmountsYearly(old.isAmountsYearly());
            for (FeeStructureItem item : old.getItems()) {
                if (item.getFeeHead().isDeleted()) {
                    continue;
                }
                FeeStructureItem line = new FeeStructureItem(item.getFeeHead(), item.getAmount(), item.getFrequency());
                line.setDueDayOfMonth(item.getDueDayOfMonth());
                copy.addItem(line);
            }
            structureRepository.save(copy);
            copied++;
        }
        log.info("Copied {} class fee list(s) from {} to {}", copied, last.getName(), current.getName());
        return new com.schoolmanagement.finance.dto.CopyResult(copied, skipped);
    }

    /** The school year that started just before this one, or null. */
    private AcademicSession previousSession(AcademicSession current) {
        return sessions.findAllByOrderByStartDateDesc().stream()
                .filter(session -> session.getStartDate().isBefore(current.getStartDate()))
                .findFirst()
                .orElse(null);
    }

    private List<FeeStructure> activeLists(AcademicSession session) {
        return structureRepository.findBySession(session.getId()).stream().filter(FeeStructure::isActive).toList();
    }

    private static Set<String> scopes(List<FeeStructure> lists) {
        Set<String> scopes = new HashSet<>();
        lists.forEach(list -> scopes.add(scope(list)));
        return scopes;
    }

    /** One fee list per class and campus (school-wide when no campus), as the database holds. */
    private static String scope(FeeStructure list) {
        return list.getSchoolClass().getId() + ":" + (list.getCampus() == null ? "-" : list.getCampus().getId());
    }

    private void applyItems(FeeStructure structure, List<FeeStructureItemRequest> items) {
        Set<UUID> seen = new HashSet<>();

        for (FeeStructureItemRequest item : items) {
            if (!seen.add(item.feeHeadId())) {
                // Two lines for the same head would silently double the bill.
                throw new BusinessRuleException(
                        "The same fee head appears twice in this structure");
            }

            FeeHead head = findHead(item.feeHeadId());
            FeeStructureItem line = new FeeStructureItem(head, item.amount(), item.frequency());
            line.setDueDayOfMonth((short) item.dueDayOfMonth());
            structure.addItem(line);
        }
    }

    // =====================================================================
    // Concessions (FEE-3)
    // =====================================================================

    @Transactional(readOnly = true)
    public List<ConcessionResponse> listConcessionsFor(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = findStudent(studentId);

        return concessionRepository.findForStudent(student.getId(), session.getId()).stream()
                .map(FeeSetupService::toResponse)
                .toList();
    }

    @Transactional
    public ConcessionResponse grantConcession(ConcessionRequest request) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = findStudent(request.studentId());

        if (request.concessionType() == ConcessionType.PERCENTAGE
                && request.value().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessRuleException("A percentage concession cannot exceed 100%");
        }
        if (request.validTo() != null && request.validTo().isBefore(request.validFrom())) {
            throw new BusinessRuleException("The end date cannot be before the start date");
        }
        // Owner, 2026-12-07 (a): a fixed amount on "every fee" comes off each fee line of every bill, not once,
        // so from now on a fixed amount names one fee item. A percentage may still cover every fee, and so may
        // a zero amount kept only to excuse a student from the late fee. Discounts made before stay as they are.
        if (request.concessionType() == ConcessionType.FIXED && request.feeHeadId() == null
                && request.value().signum() > 0) {
            throw new BusinessRuleException(
                    "A fixed amount must be on one fee item. Choose the fee item, or use a percentage for every fee.");
        }

        StudentConcession concession = new StudentConcession(
                student, session, request.concessionType(), request.value(),
                request.reason(), request.validFrom());

        if (request.feeHeadId() != null) {
            concession.setFeeHead(findHead(request.feeHeadId()));
        }
        concession.setValidTo(request.validTo());
        concession.setExemptLateFee(Boolean.TRUE.equals(request.exemptLateFee()));
        // Who approved it. A discount with no accountable person is the gap
        // that makes a fee ledger unauditable.
        concession.setApprovedBy(currentUser.id());

        StudentConcession saved = concessionRepository.save(concession);
        if (saved.isExemptLateFee()) {
            // Clears fines already on the student's unpaid invoices now,
            // rather than leaving them until the nightly run.
            lateFees.applyForStudent(student.getId());
        }
        log.info("Granted {} concession to student {} ({})",
                request.concessionType(), student.getId(), request.reason());

        return toResponse(saved);
    }

    /**
     * Every discount this school year, with the total bills have taken off so far, and the old fixed-amount-on-
     * every-fee ones marked for a look (owner, 2026-12-07). Read only.
     */
    @Transactional(readOnly = true)
    public com.schoolmanagement.finance.dto.ConcessionList allConcessions() {
        AcademicSession session = academics.requireCurrentSession();
        List<com.schoolmanagement.finance.dto.ConcessionList.Row> rows = concessionRepository
                .findAllForSession(session.getId()).stream()
                .map(c -> new com.schoolmanagement.finance.dto.ConcessionList.Row(toResponse(c),
                        c.getStudent().getAdmissionNumber(), needsCheck(c)))
                .toList();
        int needCheck = (int) rows.stream().filter(com.schoolmanagement.finance.dto.ConcessionList.Row::needsCheck).count();
        return new com.schoolmanagement.finance.dto.ConcessionList(rows,
                Money.format(invoices.sumDiscountForSession(session.getId())), needCheck);
    }

    /** A fixed amount on every fee: it comes off each fee line of every bill, which may not be what was meant. */
    private static boolean needsCheck(StudentConcession concession) {
        return concession.getConcessionType() == ConcessionType.FIXED && concession.getFeeHead() == null
                && concession.getValue().signum() > 0;
    }

    /**
     * Removes a discount, with the reason (owner, 2026-12-07): the audit log keeps what it was, who removed it,
     * when and why. Bills already made keep their discount.
     */
    @Transactional
    public void revokeConcession(UUID id, String reason) {
        // Found first, so a discount out of reach is "not found" whatever the reason says.
        StudentConcession concession = concessionRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Concession", id));
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("Give a reason for removing this discount.");
        }
        Map<String, Object> before = new java.util.LinkedHashMap<>();
        before.put("student", concession.getStudent().fullName());
        before.put("admissionNumber", concession.getStudent().getAdmissionNumber());
        before.put("feeHead", concession.getFeeHead() == null ? "Every fee" : concession.getFeeHead().getName());
        before.put("type", concession.getConcessionType().name());
        before.put("value", Money.format(concession.getValue()));
        before.put("reason", concession.getReason());
        audit.record(CONCESSION_REMOVED, "CONCESSION", concession.getUuid().toString(), before,
                Map.of("removed", true, "removalReason", reason.trim()));

        // Hard delete is correct here: a concession is configuration, not a
        // financial record. Invoices already issued keep the discount they
        // were calculated with, because the amount is stored on the line.
        boolean wasExempt = concession.isExemptLateFee();
        Long studentId = concession.getStudent().getId();
        concessionRepository.delete(concession);
        if (wasExempt) {
            // The exemption has ended, so the rule applies again from today.
            concessionRepository.flush();
            lateFees.applyForStudent(studentId);
        }
    }

    // =====================================================================
    // Lookups shared with the invoicing service
    // =====================================================================

    public FeeHead findHead(UUID id) {
        return headRepository.findByUuid(id)
                .filter(head -> !head.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Fee head", id));
    }

    public FeeStructure findStructure(UUID id) {
        return structureRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Fee structure", id));
    }

    private Student findStudent(UUID id) {
        return studentRepository.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    static FeeHeadResponse toResponse(FeeHead head) {
        return new FeeHeadResponse(
                head.getUuid(), head.getName(), head.getCode(), head.getHeadType(),
                Money.formatNullable(head.getDefaultAmount()),
                head.isRefundable(), head.getDisplayOrder());
    }

    private FeeStructureResponse toResponse(FeeStructure structure) {
        List<FeeStructureItemResponse> items = structure.getItems().stream()
                .map(item -> new FeeStructureItemResponse(
                        item.getUuid(),
                        item.getFeeHead().getUuid(),
                        item.getFeeHead().getName(),
                        item.getFeeHead().getCode(),
                        Money.format(item.getAmount()),
                        item.getFrequency(),
                        item.getDueDayOfMonth()))
                .toList();

        BigDecimal monthly = structure.getItems().stream()
                .filter(item -> item.getFrequency() == FeeFrequency.MONTHLY)
                .map(FeeStructureItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new FeeStructureResponse(
                structure.getUuid(), structure.getName(),
                structure.getSchoolClass().getUuid(), structure.getSchoolClass().getName(),
                structure.getCampus() == null ? null : structure.getCampus().getUuid(),
                structure.getCampus() == null ? null : structure.getCampus().getName(),
                structure.isActive(), items, Money.format(monthly),
                structure.isAmountsYearly(),
                structure.isAmountsYearly() ? Money.format(structure.getItems().stream()
                        .map(FeeStructureItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)) : null);
    }

    static ConcessionResponse toResponse(StudentConcession concession) {
        return new ConcessionResponse(
                concession.getUuid(),
                concession.getStudent().getUuid(),
                concession.getStudent().fullName(),
                concession.getFeeHead() == null ? null : concession.getFeeHead().getUuid(),
                concession.getFeeHead() == null ? null : concession.getFeeHead().getName(),
                concession.getConcessionType(),
                Money.format(concession.getValue()),
                concession.getReason(),
                concession.getValidFrom(),
                concession.getValidTo(),
                concession.isExemptLateFee());
    }
}
