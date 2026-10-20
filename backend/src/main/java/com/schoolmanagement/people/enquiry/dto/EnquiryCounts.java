package com.schoolmanagement.people.enquiry.dto;

import com.schoolmanagement.people.enquiry.EnquiryStatus;

import java.util.Map;

/**
 * How many enquiries are in each status, every status present (zero when
 * none), and how many are still open.
 */
public record EnquiryCounts(Map<EnquiryStatus, Long> byStatus, long open) {
}
