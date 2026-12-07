package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.OptionalFeeTakers;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Optional fees (owner, 2026-12-07): which students take transport, a trip or a club this school year. Only they
 * are billed the optional item; the amount and how often come from their class fee list. Students are found
 * through the school wall and the campus limit, as every student lookup is.
 */
@Service
public class OptionalFeeService {

    private static final Logger log = LoggerFactory.getLogger(OptionalFeeService.class);

    private final StudentOptionalFeeRepository choices;
    private final FeeHeadRepository heads;
    private final FeeStructureRepository structures;
    private final StudentRepository students;
    private final AcademicStructureService academics;

    public OptionalFeeService(StudentOptionalFeeRepository choices, FeeHeadRepository heads,
                              FeeStructureRepository structures, StudentRepository students,
                              AcademicStructureService academics) {
        this.choices = choices;
        this.heads = heads;
        this.structures = structures;
        this.students = students;
        this.academics = academics;
    }

    @Transactional(readOnly = true)
    public OptionalFeeTakers takers(UUID headId) {
        AcademicSession session = academics.requireCurrentSession();
        FeeHead head = optionalHead(headId);
        List<OptionalFeeTakers.Taker> takers = choices.findTaking(session.getId(), head.getId()).stream()
                .map(choice -> new OptionalFeeTakers.Taker(choice.getStudent().getUuid(),
                        choice.getStudent().fullName(), choice.getStudent().getAdmissionNumber()))
                .toList();
        return new OptionalFeeTakers(head.getName(), onClassFeeLists(session, head), takers);
    }

    /** Adds students to an optional fee; one already taking it is left as is. Returns how many were added. */
    @Transactional
    public int add(UUID headId, List<UUID> studentIds) {
        AcademicSession session = academics.requireCurrentSession();
        FeeHead head = optionalHead(headId);
        int added = 0;
        for (UUID studentId : studentIds) {
            Student student = student(studentId);
            if (choices.findByStudentIdAndSessionIdAndFeeHeadId(student.getId(), session.getId(), head.getId()).isEmpty()) {
                choices.save(new StudentOptionalFee(student, session, head));
                added++;
            }
        }
        log.info("{} student(s) added to optional fee {}", added, head.getId());
        return added;
    }

    /** Takes a student off an optional fee: bills made from now on leave it out; bills made keep it. */
    @Transactional
    public void remove(UUID headId, UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        FeeHead head = optionalHead(headId);
        Student student = student(studentId);
        StudentOptionalFee choice = choices
                .findByStudentIdAndSessionIdAndFeeHeadId(student.getId(), session.getId(), head.getId())
                .orElseThrow(() -> new BusinessRuleException("%s does not take %s.".formatted(student.fullName(), head.getName())));
        choices.delete(choice);
    }

    /** How many students take each optional fee this school year, by fee head id. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> counts() {
        AcademicSession session = academics.requireCurrentSession();
        Map<Long, Long> byId = new HashMap<>();
        choices.countByHead(session.getId()).forEach(row -> byId.put((Long) row[0], (Long) row[1]));
        Map<UUID, Long> counts = new HashMap<>();
        heads.findAllById(byId.keySet()).forEach(head -> counts.put(head.getUuid(), byId.get(head.getId())));
        return counts;
    }

    private int onClassFeeLists(AcademicSession session, FeeHead head) {
        List<FeeStructure> active = structures.findBySession(session.getId()).stream().filter(FeeStructure::isActive).toList();
        if (active.isEmpty()) {
            return 0;
        }
        return (int) structures.findItemsForStructures(active.stream().map(FeeStructure::getId).toList()).stream()
                .filter(item -> item.getFeeHead().getId().equals(head.getId()))
                .map(item -> item.getFeeStructure().getId())
                .distinct()
                .count();
    }

    private FeeHead optionalHead(UUID id) {
        FeeHead head = heads.findByUuid(id)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Fee head", id));
        if (head.getHeadType() != FeeHeadType.OPTIONAL) {
            throw new BusinessRuleException("%s is billed to everyone in the class; only optional fees have a list of who takes them."
                    .formatted(head.getName()));
        }
        return head;
    }

    private Student student(UUID id) {
        return students.findByUuid(id)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }
}
