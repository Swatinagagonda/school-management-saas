package com.schoolmanagement.homework;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One section a homework was set for. Its own row (not a plain join) so it carries the school, like every table. */
@Entity
@Table(name = "homework_sections")
public class HomeworkSection extends TenantAware {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "homework_id", nullable = false, updatable = false)
    private Homework homework;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false, updatable = false)
    private Section section;

    protected HomeworkSection() {
    }

    public HomeworkSection(Homework homework, Section section) {
        this.homework = homework;
        this.section = section;
    }

    public Homework getHomework() {
        return homework;
    }

    public Section getSection() {
        return section;
    }
}
