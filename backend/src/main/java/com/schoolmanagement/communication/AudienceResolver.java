package com.schoolmanagement.communication;

import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Turns an audience description into the user accounts it actually means.
 *
 * <p>This is the seam the whole module is built around. Producers say "tell
 * the parents"; only this class knows who that is today. When the parent and
 * student portal arrives (ADR-010), the portal phase changes this file and
 * nothing else -- no producer, no event, no controller.
 *
 * <h2>Why several audiences resolve to nobody</h2>
 *
 * <p>{@code PARENTS}, {@code STUDENTS}, {@code CLASS} and {@code SECTION} all
 * describe families, and families cannot hold accounts yet: the
 * {@code guardians} and {@code students} tables carry no {@code user_id}, only
 * {@code staff} does. So they resolve to the empty set.
 *
 * <p>They resolve to empty <em>loudly</em>. The result carries why it is
 * empty, the API repeats it, and the UI says "in-app only, and parent accounts
 * arrive with the portal". The failure mode worth avoiding is a school
 * believing it has told four hundred families something when it has told
 * nobody -- and a fan-out that reports success to an empty list is exactly how
 * that happens.
 *
 * <h2>Tenancy here is manual, and has to be</h2>
 *
 * <p>{@code User} extends {@code BaseEntity}, not {@code TenantAware}: a
 * platform operator has no school, so the column is nullable and Hibernate's
 * {@code @TenantId} cannot be applied. Every query below therefore passes
 * {@code schoolId} explicitly. This is the one part of the module where
 * forgetting the tenant would compile.
 */
@Component
public class AudienceResolver {

    private static final Logger log = LoggerFactory.getLogger(AudienceResolver.class);

    /** Role held by staff who teach. Drives the TEACHERS audience. */
    private static final String TEACHER_ROLE = "TEACHER";

    private final AudienceRepository audiences;

    public AudienceResolver(AudienceRepository audiences) {
        this.audiences = audiences;
    }

    /**
     * The accounts an audience means right now.
     *
     * @param audience who the author had in mind
     * @return the recipients, and -- when there are none -- why
     */
    public Audience resolve(NoticeAudience audience) {
        Long schoolId = TenantContext.require();

        if (audience.isAwaitingPortal()) {
            // Not a failure. The notice is still a real editorial act; there
            // is simply nobody holding an account to put it in front of.
            log.info("Audience {} resolved to 0 recipients for school {}: no accounts exist yet",
                    audience, schoolId);
            return Audience.emptyAwaitingPortal(audience);
        }

        List<Long> recipients = switch (audience) {
            case ALL -> audiences.findActiveUserIds(schoolId);
            case STAFF -> audiences.findActiveStaffUserIds();
            case TEACHERS -> audiences.findActiveUserIdsWithRole(schoolId, TEACHER_ROLE);
            // Unreachable: every remaining constant is awaitingPortal and was
            // handled above. Listed so that adding a constant breaks the build
            // here rather than silently notifying nobody.
            case PARENTS, STUDENTS, CLASS, SECTION -> List.of();
        };

        return Audience.of(audience, recipients);
    }

    /**
     * The outcome of resolving an audience.
     *
     * @param audience       what was asked for
     * @param userIds        the accounts found, possibly empty
     * @param emptinessReason why it is empty, or null when it is not
     */
    public record Audience(NoticeAudience audience, List<Long> userIds, String emptinessReason) {

        /** Said when an audience describes people who cannot yet hold accounts. */
        public static final String AWAITING_PORTAL =
                "Parent and student accounts do not exist yet, so nobody received an in-app copy. "
                        + "The notice is published and will reach them when the portal is enabled.";

        public Audience {
            userIds = List.copyOf(Objects.requireNonNull(userIds));
        }

        static Audience of(NoticeAudience audience, List<Long> userIds) {
            return new Audience(audience, userIds,
                    userIds.isEmpty() ? "No active accounts match this audience." : null);
        }

        static Audience emptyAwaitingPortal(NoticeAudience audience) {
            return new Audience(audience, List.of(), AWAITING_PORTAL);
        }

        public int size() {
            return userIds.size();
        }

        public boolean isEmpty() {
            return userIds.isEmpty();
        }
    }
}
