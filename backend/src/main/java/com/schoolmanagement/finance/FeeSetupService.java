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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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

    public FeeSetupService(FeeHeadRepository headRepository,
                           FeeStructureRepository structureRepository,
                           StudentConcessionRepository concessionRepository,
                           StudentRepository studentRepository,
                           CampusRepository campusRepository,
                           AcademicStructureService academics,
                           CurrentUser currentUser,
                           LateFeeService lateFees) {
        this.headRepository = headRepository;
        this.structureRepository = structureRepository;
        this.concessionRepository = concessionRepository;
        this.studentRepository = studentRepository;
        this.campusRepository = campusRepository;
        this.academics = academics;
        this.currentUser = currentUser;
        this.lateFees = lateFees;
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

    @Transactional
    public void revokeConcession(UUID id) {
        StudentConcession concession = concessionRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Concession", id));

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
                structure.isActive(), items, Money.format(monthly));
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
