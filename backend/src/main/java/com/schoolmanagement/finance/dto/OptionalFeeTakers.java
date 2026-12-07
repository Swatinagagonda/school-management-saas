package com.schoolmanagement.finance.dto;

import java.util.List;
import java.util.UUID;

/**
 * Who takes one optional fee this school year (owner, 2026-12-07).
 *
 * @param feeHeadName     the optional fee, "Transport fee"
 * @param onClassFeeLists how many class fee lists carry it with an amount; none, and nobody is billed for it
 * @param takers          the students taking it, by name
 */
public record OptionalFeeTakers(String feeHeadName, int onClassFeeLists, List<Taker> takers) {

    public record Taker(UUID studentId, String name, String admissionNumber) {
    }
}
