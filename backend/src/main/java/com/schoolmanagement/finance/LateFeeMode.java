package com.schoolmanagement.finance;

/**
 * How a school charges for paying late.
 *
 * <p>Persisted as a STRING and mirrored by {@code ck_fee_settings_mode}.
 */
public enum LateFeeMode {

    /** No late fee. The default: a school opts in deliberately. */
    NONE,

    /** One fixed amount, as soon as the grace days have passed. */
    FIXED,

    /** An amount for every day after the grace days, up to the cap. */
    PER_DAY
}
