package com.schoolmanagement.security;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;

/**
 * Whether a student's login may be used right now.
 *
 * <p>A student account works only while the student is at the school: status
 * {@code ACTIVE} and not archived. Graduating, withdrawing or archiving the
 * student ends it on the very next request, without anyone having to remember
 * to suspend the login as well -- the student record is the source of truth,
 * and it is asked every time.
 *
 * <p>Every other account is unaffected: staff are governed by their account
 * status, and a parent keeps read-only access after a child leaves (D7).
 *
 * <h2>Why the tenant has to be set first</h2>
 *
 * <p>{@code students} is protected by row-level security. Authentication
 * happens before {@code TenantContextFilter} runs, so a query here without a
 * tenant would match no rows -- which, because the question is phrased as
 * "is there an active student behind this login", refuses the login rather
 * than letting it through. Callers therefore run inside a transaction begun
 * under the account's own school: the per-request path by loading the user
 * under the token's tenant, and login and refresh -- whose transactions
 * started before the account was known -- through
 * {@link #permitsInOwnTransaction}.
 */
@Service
public class StudentAccountStanding {

    /** The system role that marks a student's login. */
    static final String STUDENT_ROLE = "STUDENT";

    private final StudentRepository students;
    private final TransactionTemplate ownReadOnlyTransaction;

    public StudentAccountStanding(StudentRepository students,
                                  PlatformTransactionManager transactionManager) {
        this.students = students;
        this.ownReadOnlyTransaction = new TransactionTemplate(transactionManager);
        this.ownReadOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ownReadOnlyTransaction.setReadOnly(true);
    }

    /**
     * For a caller already inside a transaction begun under the account's
     * school. Costs nothing for an account that is not a student's.
     */
    public boolean permits(User user) {
        if (!user.holdsSystemRole(STUDENT_ROLE)) {
            return true;
        }
        // Fail closed: no tenant, or the wrong one, means RLS would hide the
        // student row anyway -- say no explicitly rather than rely on that.
        if (!TenantContext.isSet() || !Objects.equals(TenantContext.getOrNoTenant(), user.getSchoolId())) {
            return false;
        }
        return students.existsActiveWithUserId(user.getId());
    }

    /**
     * For login and refresh, whose transaction began before the account -- and
     * so its school -- was known.
     *
     * <p>A separate transaction, begun under the account's school, so the
     * tenant is published to PostgreSQL before the student is read. It holds
     * a second connection briefly, which is why the per-request path does not
     * use it.
     */
    public boolean permitsInOwnTransaction(User user) {
        if (!user.holdsSystemRole(STUDENT_ROLE)) {
            return true;
        }
        if (user.getSchoolId() == null) {
            return false;
        }
        return TenantContext.runAs(user.getSchoolId(), () ->
                Boolean.TRUE.equals(ownReadOnlyTransaction.execute(status -> permits(user))));
    }
}
