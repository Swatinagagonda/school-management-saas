package com.schoolmanagement.exams;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * How a school prints exam results.
 *
 * <p>At most one row per school; a school without one uses the defaults:
 * marksheets do not print the position (owner decision, STEP 2F-a). The
 * tabulation sheet and the position-holder list always do.
 */
@Entity
@Table(name = "exam_settings")
public class ExamSettings extends TenantAware {

    @Column(name = "show_position_on_marksheet", nullable = false)
    private boolean showPositionOnMarksheet;

    public boolean isShowPositionOnMarksheet() {
        return showPositionOnMarksheet;
    }

    public void setShowPositionOnMarksheet(boolean showPositionOnMarksheet) {
        this.showPositionOnMarksheet = showPositionOnMarksheet;
    }
}
