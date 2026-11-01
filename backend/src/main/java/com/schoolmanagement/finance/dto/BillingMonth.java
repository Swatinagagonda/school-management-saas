package com.schoolmanagement.finance.dto;

/**
 * One month for the "fee bills are not made yet" warning: whether the school's fee setup has anything due that
 * month (quarterly and termly schools have months with nothing due), and whether any fee bills exist for it.
 */
public record BillingMonth(String period, boolean feesDue, boolean billsMade) {
}
