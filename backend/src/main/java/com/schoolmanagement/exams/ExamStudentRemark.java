package com.schoolmanagement.exams;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** The class teacher's remark on one student's result in one exam, printed on the marksheet. */
@Entity
@Table(name = "exam_student_remarks")
public class ExamStudentRemark extends TenantAware {

    public static final int MAX_LENGTH = 600;

    @Column(name = "exam_id", nullable = false, updatable = false)
    private Long examId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    @Column(name = "remark", nullable = false, length = MAX_LENGTH)
    private String remark;

    @Column(name = "written_by", length = 150)
    private String writtenBy;

    protected ExamStudentRemark() {
    }

    public ExamStudentRemark(Long examId, Long studentId) {
        this.examId = examId;
        this.studentId = studentId;
    }

    public void write(String text, String by) {
        this.remark = text;
        this.writtenBy = by;
    }

    public Long getExamId() {
        return examId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public String getRemark() {
        return remark;
    }

    public String getWrittenBy() {
        return writtenBy;
    }
}
