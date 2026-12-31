package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Dollars to the cent: how the sales count. */
public final class Money {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {}

    /** With two decimals; fails when it has more than two. */
    public static BigDecimal of(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** More than 0 and with up to two decimals. */
    public static boolean isPositive(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && amount.stripTrailingZeros().scale() <= 2;
    }

    /** The part of a price with VAT that is not VAT, rounded to the cent. */
    public static BigDecimal base(BigDecimal withVat, int vatRate) {
        var divisor = BigDecimal.ONE.add(BigDecimal.valueOf(vatRate).divide(HUNDRED));
        return withVat.divide(divisor, 2, RoundingMode.HALF_UP);
    }
}
