package com.schoolmanagement.finance.dto;

import java.util.List;

/**
 * Every discount this school year, with what bills have taken off so far (owner, 2026-12-07).
 *
 * @param rows        each discount, its student and whether it needs a look
 * @param totalGiven  the discounts on this year's fee bills so far, cancelled bills left out
 * @param needCheck   how many are a fixed amount on every fee: made before 2026-12-07, they come off each fee line
 */
public record ConcessionList(List<Row> rows, String totalGiven, int needCheck) {

    /**
     * @param needsCheck a fixed amount on every fee, which comes off each fee line of every bill
     */
    public record Row(ConcessionResponse concession, String admissionNumber, boolean needsCheck) {
    }
}
