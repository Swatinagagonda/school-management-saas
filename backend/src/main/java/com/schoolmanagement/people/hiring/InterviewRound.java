package com.schoolmanagement.people.hiring;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/** One interview round of a candidate, as a simple record (owner, 2026-12-15): no scheduling. */
@Entity
@Table(name = "hiring_rounds")
public class InterviewRound extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false, updatable = false)
    private Candidate candidate;

    @Column(name = "round_name", nullable = false, length = 100)
    private String roundName;

    @Column(name = "interviewer", nullable = false, length = 150)
    private String interviewer;

    @Column(name = "held_on", nullable = false)
    private LocalDate heldOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 10)
    private RoundResult result;

    @Column(name = "notes", length = 1000)
    private String notes;

    protected InterviewRound() {
    }

    public InterviewRound(Candidate candidate) {
        this.candidate = candidate;
    }

    public void describe(String roundName, String interviewer, LocalDate heldOn, RoundResult result, String notes) {
        this.roundName = roundName;
        this.interviewer = interviewer;
        this.heldOn = heldOn;
        this.result = result;
        this.notes = notes;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Candidate getCandidate() {
        return candidate;
    }

    public String getRoundName() {
        return roundName;
    }

    public String getInterviewer() {
        return interviewer;
    }

    public LocalDate getHeldOn() {
        return heldOn;
    }

    public RoundResult getResult() {
        return result;
    }

    public String getNotes() {
        return notes;
    }
}
