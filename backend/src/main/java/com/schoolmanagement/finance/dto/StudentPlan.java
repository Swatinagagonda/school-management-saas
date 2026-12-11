package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeePlan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** One student's payment plan (owner, 2026-12-07, steps 6 and 7). */
public final class StudentPlan {

    private StudentPlan() {
    }

    /** One part of an own plan: how much, due when. */
    public record Part(
            @NotNull(message = "Enter the amount of every part")
            @DecimalMin(value = "0.01", message = "Every part must be more than zero") BigDecimal amount,
            @NotNull(message = "Enter the due date of every part") LocalDate dueDate) {
    }

    /** What is chosen: a school plan, or an own plan with its parts. */
    public record Choice(
            @NotNull(message = "Choose a plan") FeePlan plan,
            @Size(max = 12, message = "An own plan has at most 12 parts") @Valid List<Part> parts) {
    }

    /**
     * The student's plan as it stands.
     *
     * @param plan       the plan in force: the chosen one, or the school's default
     * @param chosen     whether the family chose it (false: the school's default)
     * @param allowed    the school's plans the family may choose; an own plan is always possible
     * @param yearToPay  the year after discounts (months left for a mid-year joiner); null when the class fees are
     *                   not yearly amounts, and then no plan applies
     * @param parts      an own plan's parts
     * @param settled    a bill was made this school year, so the plan can no longer change
     * @param year       how the year to pay is made up (owner, 2026-12-11); null when no plan applies
     */
    public record View(FeePlan plan, boolean chosen, Set<FeePlan> allowed, String yearToPay, List<Part> parts,
                       boolean settled, Year year) {
    }

    /**
     * How the year to pay is made up, for the screen: "Fees for the year ₹25,000 · joined in December: 4 of 12 months
     * left (Dec 2026 to Mar 2027), ₹8,333.36". Months as "2026-12".
     */
    public record Year(String yearFees, String monthsAmount, String discount, String from, String to,
                       int monthsLeft, int monthsInYear) {
    }
}
