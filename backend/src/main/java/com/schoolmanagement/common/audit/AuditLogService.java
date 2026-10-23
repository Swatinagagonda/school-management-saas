package com.schoolmanagement.common.audit;

import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.hibernate.query.NativeQuery;
import org.hibernate.type.StandardBasicTypes;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * Writes to the append-only audit log (V34).
 *
 * <p>The caller says what changed; who did it and from where are taken from
 * the request, so no call site can forget them or fill them in wrongly.
 *
 * <p>{@link Propagation#MANDATORY}: an entry is written inside the change it
 * records, never on its own. If the change rolls back, so does its entry, and
 * a change cannot commit without one.
 */
@Service
public class AuditLogService {

    /** A staff member's sign-in role was changed. */
    public static final String ROLE_CHANGED = "ROLE_CHANGED";

    private static final int MAX_USER_AGENT = 500;

    @PersistenceContext
    private EntityManager entityManager;

    private final CurrentUser currentUser;
    private final ObjectMapper json;

    public AuditLogService(CurrentUser currentUser, ObjectMapper json) {
        this.currentUser = currentUser;
        this.json = json;
    }

    /**
     * Records one change.
     *
     * @param entityType what was changed, e.g. {@code USER}
     * @param entityId   its public id
     * @param before     what it was; null when it did not exist
     * @param after      what it became; null when it was removed
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String entityType, String entityId,
                       Map<String, ?> before, Map<String, ?> after) {
        HttpServletRequest request = currentRequest();
        String userAgent = request == null ? null : request.getHeader(HttpHeaders.USER_AGENT);
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }

        entityManager.createNativeQuery("""
                        INSERT INTO audit_log (school_id, user_id, action, entity_type, entity_id,
                                               old_value, new_value, ip_address, user_agent)
                        VALUES (:school, :user, :action, :entityType, :entityId,
                                CAST(:before AS jsonb), CAST(:after AS jsonb), CAST(:ip AS inet), :userAgent)
                        """)
                .unwrap(NativeQuery.class)
                // Typed, so a null is sent as a null of the column's kind rather than a guess.
                .setParameter("school", TenantContext.require(), StandardBasicTypes.LONG)
                .setParameter("user", currentUser.id(), StandardBasicTypes.LONG)
                .setParameter("action", action, StandardBasicTypes.STRING)
                .setParameter("entityType", entityType, StandardBasicTypes.STRING)
                .setParameter("entityId", entityId, StandardBasicTypes.STRING)
                .setParameter("before", before == null ? null : json.writeValueAsString(before), StandardBasicTypes.STRING)
                .setParameter("after", after == null ? null : json.writeValueAsString(after), StandardBasicTypes.STRING)
                .setParameter("ip", request == null ? null : request.getRemoteAddr(), StandardBasicTypes.STRING)
                .setParameter("userAgent", userAgent, StandardBasicTypes.STRING)
                .executeUpdate();
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}
