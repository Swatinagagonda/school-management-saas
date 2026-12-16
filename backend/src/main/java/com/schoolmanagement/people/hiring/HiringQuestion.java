package com.schoolmanagement.people.hiring;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One interview question in the school's question bank (owner, 2026-12-16, V87): for a post, with its marks and an
 * optional answer key. Shared by the whole school; never about a candidate.
 */
@Entity
@Table(name = "hiring_questions")
public class HiringQuestion extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "post", nullable = false, length = 100, updatable = false)
    private String post;

    @Column(name = "question", nullable = false, length = 1000)
    private String question;

    @Column(name = "marks", nullable = false, precision = 5, scale = 2)
    private BigDecimal marks;

    @Column(name = "answer_key", length = 2000)
    private String answerKey;

    protected HiringQuestion() {
    }

    public HiringQuestion(String post) {
        this.post = post;
    }

    public void describe(String question, BigDecimal marks, String answerKey) {
        this.question = question;
        this.marks = marks;
        this.answerKey = answerKey;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getPost() {
        return post;
    }

    public String getQuestion() {
        return question;
    }

    public BigDecimal getMarks() {
        return marks;
    }

    public String getAnswerKey() {
        return answerKey;
    }
}
