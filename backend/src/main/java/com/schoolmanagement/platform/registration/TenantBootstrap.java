package com.schoolmanagement.platform.registration;

import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.document.DocumentService;
import com.schoolmanagement.people.document.DocumentType;
import com.schoolmanagement.people.document.DocumentTypeRepository;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The transactional steps of creating a tenant.
 *
 * <p><strong>Why creating a school takes two transactions.</strong>
 *
 * <p>Hibernate resolves the current tenant <em>once, when the Session opens</em>
 * -- which, under Spring, is when the transaction begins. Changing
 * {@code TenantContext} part-way through has no effect on a Session that is
 * already open: entities are still stamped with whatever tenant was current at
 * the start.
 *
 * <p>Registration is the one flow where the tenant does not exist yet at the
 * point the transaction starts. So it cannot be a single transaction that
 * creates the school and then writes tenant-scoped rows: those rows would be
 * stamped {@code NO_TENANT} and PostgreSQL would reject them with "new row
 * violates row-level security policy". (It does, which is the isolation
 * machinery working correctly.)
 *
 * <p>The flow is therefore: commit the school, set the tenant, then open a
 * second transaction whose Session picks it up. {@link #deleteSchool} is the
 * compensating action if the second step fails, so a failure never leaves a
 * half-built tenant behind.
 *
 * <p>Each method lives on this separate bean because Spring's transaction
 * support works through a proxy: a method calling another method on
 * {@code this} bypasses the proxy, and {@code @Transactional} is silently
 * ignored.
 */
@Component
public class TenantBootstrap {

    private static final Logger log = LoggerFactory.getLogger(TenantBootstrap.class);

    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final CampusRepository campusRepository;
    private final AcademicSessionRepository sessionRepository;
    private final DocumentTypeRepository documentTypeRepository;

    public TenantBootstrap(SchoolRepository schoolRepository,
                           UserRepository userRepository,
                           CampusRepository campusRepository,
                           AcademicSessionRepository sessionRepository,
                           DocumentTypeRepository documentTypeRepository) {
        this.schoolRepository = schoolRepository;
        this.userRepository = userRepository;
        this.campusRepository = campusRepository;
        this.sessionRepository = sessionRepository;
        this.documentTypeRepository = documentTypeRepository;
    }

    /**
     * Step 1: create the school and its first administrator.
     *
     * <p>Neither table is tenant-filtered, so no tenant context is needed.
     * REQUIRES_NEW guarantees this commits on its own rather than joining a
     * caller's transaction, which is what makes step 2 able to see the school.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public School createSchoolAndAdmin(School school, User admin, Role adminRole) {
        School saved = schoolRepository.save(school);

        admin.setSchoolId(saved.getId());
        admin.addRole(adminRole);
        userRepository.save(admin);

        return saved;
    }

    /**
     * Step 2: create the default campus and academic session.
     *
     * <p>The caller MUST have set {@code TenantContext} before calling this,
     * because the Session that this transaction opens reads the tenant at that
     * moment and never again.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createTenantDefaults(Campus campus, AcademicSession session) {
        campusRepository.save(campus);
        sessionRepository.save(session);
        // The documents a school collects at admission, to start with; each school changes its own list.
        for (int i = 0; i < DocumentService.STARTING_LIST.size(); i++) {
            documentTypeRepository.save(new DocumentType(DocumentService.STARTING_LIST.get(i), i + 1));
        }
        // And the documents staff hand in when they join (owner, 2026-11-07).
        for (int i = 0; i < DocumentService.STAFF_STARTING_LIST.size(); i++) {
            documentTypeRepository.save(new DocumentType(DocumentService.STAFF_STARTING_LIST.get(i), i + 1,
                    com.schoolmanagement.people.document.DocumentAudience.STAFF));
        }
    }

    /**
     * Step 1 for a school the Super Admin adds (owner, 2026-12-07): the school alone, committed on its own. Its
     * first account, the principal, is made in step 2 inside the tenant, with their staff record.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public School createSchool(School school) {
        return schoolRepository.save(school);
    }

    /**
     * Compensating action for a failure in step 2.
     *
     * <p>Foreign keys cascade, so removing the school removes its users and
     * anything else already written for it.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteSchool(Long schoolId) {
        schoolRepository.findById(schoolId).ifPresent(school -> {
            schoolRepository.delete(school);
            log.warn("Rolled back partially created school {}", schoolId);
        });
    }
}
