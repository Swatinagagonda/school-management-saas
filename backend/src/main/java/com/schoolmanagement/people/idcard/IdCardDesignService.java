package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Choices;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import com.schoolmanagement.platform.school.IdCardDesign;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A school's own ID card design: read, save, reset to the default, and
 * preview before saving. What may be chosen is {@link IdCardDesignPolicy}'s
 * to say; this service keeps who changed it and when, and writes each change
 * to the audit log.
 */
@Service
public class IdCardDesignService {

    private static final Logger log = LoggerFactory.getLogger(IdCardDesignService.class);

    public static final String DESIGN_CHANGED = "ID_CARD_DESIGN_CHANGED";
    public static final String DESIGN_RESET = "ID_CARD_DESIGN_RESET";

    /**
     * The design page's view: the design in use, whether it is the default,
     * who last changed it, what may be chosen, and how the logo will print.
     */
    public record DesignView(String brandColour, String logoPosition, List<String> fields,
                             List<String> staffFields, boolean isDefault,
                             String changedByName, Instant changedAt, Choices choices,
                             IdCardService.LogoCheck logo) {
    }

    private final SchoolRepository schools;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final AuditLogService audit;
    private final IdCardDesignPolicy policy;
    private final IdCardService idCards;

    public IdCardDesignService(SchoolRepository schools, UserRepository users, CurrentUser currentUser,
                               AuditLogService audit, IdCardDesignPolicy policy, IdCardService idCards) {
        this.schools = schools;
        this.users = users;
        this.currentUser = currentUser;
        this.audit = audit;
        this.policy = policy;
        this.idCards = idCards;
    }

    @Transactional(readOnly = true)
    public DesignView get() {
        return view(school());
    }

    @Transactional
    public DesignView save(Chosen chosen) {
        School school = school();
        Chosen checked = policy.check(school, chosen);
        return store(school, checked, DESIGN_CHANGED);
    }

    /** Back to Classic, navy, logo top right, every detail -- still recorded as a change, with who made it. */
    @Transactional
    public DesignView reset() {
        return store(school(), IdCardDesignPolicy.DEFAULT, DESIGN_RESET);
    }

    /** A card in a design that is not saved yet, for the chosen student or one picked for the purpose. */
    @Transactional(readOnly = true)
    public IdCardService.IdCardPreviewImage preview(Chosen chosen, UUID studentId) {
        Chosen checked = policy.check(school(), chosen);
        return idCards.previewWith(policy.template(checked), studentId);
    }

    /** A staff card in a design that is not saved yet, for the chosen member of staff or one picked. */
    @Transactional(readOnly = true)
    public IdCardService.IdCardPreviewImage previewStaff(Chosen chosen, UUID staffId) {
        Chosen checked = policy.check(school(), chosen);
        return idCards.previewStaffWith(policy.template(checked), staffId);
    }

    // =====================================================================

    private DesignView store(School school, Chosen design, String action) {
        Map<String, Object> before = describe(current(school));
        User user = users.findById(currentUser.id()).orElseThrow();
        school.setIdCardDesign(new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(),
                design.staffFields(), user.getId(), user.fullName(), Instant.now()));
        schools.save(school);
        audit.record(action, "SCHOOL", school.getUuid().toString(), before, describe(design));
        log.info("School {}: ID card design {} by user {}", school.getId(),
                action.equals(DESIGN_RESET) ? "reset" : "changed", user.getId());
        return view(school);
    }

    private DesignView view(School school) {
        Chosen design = current(school);
        IdCardDesign saved = school.getIdCardDesign();
        return new DesignView(design.brandColour(), design.logoPosition(), design.fields(), design.staffFields(),
                design.equals(IdCardDesignPolicy.DEFAULT),
                saved == null ? null : saved.changedByName(), saved == null ? null : saved.changedAt(),
                policy.choices(school), idCards.logoCheck());
    }

    private static Chosen current(School school) {
        IdCardDesign saved = school.getIdCardDesign();
        return saved == null ? IdCardDesignPolicy.DEFAULT
                : new Chosen(saved.brandColour(), saved.logoPosition(), saved.fields(),
                        saved.staffFields().isEmpty() ? null : saved.staffFields());
    }

    private static Map<String, Object> describe(Chosen design) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("brandColour", design.brandColour());
        values.put("logoPosition", design.logoPosition());
        values.put("fields", design.fields());
        values.put("staffFields", design.staffFields());
        return values;
    }

    private School school() {
        Long schoolId = TenantContext.require();
        return schools.findById(schoolId).orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }
}
