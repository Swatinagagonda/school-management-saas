package com.schoolmanagement.finance.online;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Rupees to whole paise and back, exactly: what a gateway is sent and
 * reports. Rs 1,234.56 is 123456 paise. Never a float; an amount with a part
 * of a paisa is refused rather than rounded, because money that is rounded
 * silently is money that does not reconcile.
 */
public final class Paise {

    private Paise() {
    }

    public static long of(BigDecimal rupees) {
        if (rupees.signum() < 0) {
            throw new IllegalArgumentException("A negative amount cannot be charged");
        }
        try {
            return rupees.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("An amount must be whole paise: " + rupees.toPlainString(), exception);
        }
    }

    public static BigDecimal toRupees(long paise) {
        return BigDecimal.valueOf(paise).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY);
    }
}
