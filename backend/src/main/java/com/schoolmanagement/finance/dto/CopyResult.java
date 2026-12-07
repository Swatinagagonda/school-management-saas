package com.schoolmanagement.finance.dto;

import java.util.List;

/**
 * What a copy of class fees made (owner, 2026-12-07).
 *
 * @param copied  fee lists made
 * @param skipped fee lists not made, each with the reason: the class already has fees, or it was removed
 */
public record CopyResult(int copied, List<String> skipped) {
}
