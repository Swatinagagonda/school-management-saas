package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeeHeadType;

import java.util.UUID;

/** Amounts are JSON strings, like every other decimal in this API. */
public record FeeHeadResponse(
        UUID id,
        String name,
        String code,
        FeeHeadType headType,
        String defaultAmount,
        boolean refundable,
        int displayOrder
) {
}
