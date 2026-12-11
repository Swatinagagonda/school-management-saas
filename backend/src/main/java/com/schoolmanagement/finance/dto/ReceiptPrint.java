package com.schoolmanagement.finance.dto;

/**
 * Everything a printed receipt shows.
 *
 * @param className        the payer's class this session; null if not enrolled
 * @param amountInWords    "Rupees ... Only"; null when the school does not bill in rupees
 * @param sessionName      the school year, "2026-2027" (owner, 2026-12-11: a receipt with all the information)
 * @param parentName       the main contact's name; null when none is recorded
 * @param parentRelationship FATHER, MOTHER, ...
 * @param parentPhone      the main contact's phone
 * @param bills            each fee bill this payment went to, with its fees by name
 * @param balanceDue       what the student still owes on all their bills, as of printing
 * @param nextDueAmount    the next amount to pay: the oldest open bill's balance, or an own plan's next part
 * @param nextDueDate      when it falls due
 * @param nextDueLabel     what it is: "Fee bill INV-2026-000012" or "Part 2"
 * @param yearToPay        this school year's fees for the student (months left, after discounts); null when the class
 *                         fees are not yearly amounts (owner, 2026-12-11: total, paid now, remaining)
 * @param paidThisYear     paid so far on this school year's bills
 * @param remainingThisYear yearToPay less paidThisYear, never below zero
 */
public record ReceiptPrint(
        Letterhead school,
        PaymentResponse payment,
        String className,
        String sectionName,
        String rollNumber,
        String amountInWords,
        String sessionName,
        String parentName,
        String parentRelationship,
        String parentPhone,
        java.util.List<Bill> bills,
        String balanceDue,
        String nextDueAmount,
        java.time.LocalDate nextDueDate,
        String nextDueLabel,
        String yearToPay,
        String paidThisYear,
        String remainingThisYear
) {
    /** A fee bill on the receipt: its number, month, and fees by name (with any discount and late fee). */
    public record Bill(String invoiceNumber, String billingPeriod, java.util.List<Line> lines) {
    }

    /** One fee on a bill: "Tuition fee", "2083.33". A discount is negative. */
    public record Line(String name, String amount) {
    }
}
