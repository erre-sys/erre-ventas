package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** How amounts are written as text, in the API and in the events. */
public final class Decimals {

    private Decimals() {}

    /** Without trailing zeros: {@code 2.50} → {@code "2.5"}; null stays null. */
    public static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    /** Dollars with two decimals: {@code 4.5} → {@code "4.50"}. */
    public static String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
