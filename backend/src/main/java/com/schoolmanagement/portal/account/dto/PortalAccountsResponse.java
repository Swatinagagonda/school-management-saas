package com.schoolmanagement.portal.account.dto;

import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.StudentStatus;

import java.util.List;
import java.util.UUID;

/**
 * Portal status for one student and each of their guardians.
 *
 * <p>What the administrator needs to answer "who can see this child": the
 * student's own login, and for every linked guardian whether they have a login
 * and whether access to <em>this</em> child is switched on. The two are
 * independent -- a guardian may have a login and see a sibling but not this
 * child.
 *
 * @param account the student's own login, or null if they have none
 */
public record PortalAccountsResponse(
        UUID studentId,
        String studentName,
        StudentStatus studentStatus,
        PortalAccountView account,
        List<GuardianAccess> guardians
) {

    /**
     * @param portalAccess whether this guardian may see this student
     * @param account      the guardian's login, or null if they have none
     */
    public record GuardianAccess(
            UUID guardianId,
            String fullName,
            Relationship relationship,
            boolean portalAccess,
            PortalAccountView account
    ) {
    }
}
