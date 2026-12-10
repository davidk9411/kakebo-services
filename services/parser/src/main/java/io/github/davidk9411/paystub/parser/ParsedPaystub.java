package io.github.davidk9411.paystub.parser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Result of parsing one paystub. Contains amounts only: names, SSNs, employee ids and bank
 * account numbers are intentionally never extracted.
 */
public record ParsedPaystub(
        LocalDate payBeginDate,
        LocalDate payEndDate,
        LocalDate payDate,
        Totals current,
        Totals ytd,
        List<LineItem> items,
        Validation validation) {

    /** Summary totals as printed on the stub, or computed from items when not printed. */
    public record Totals(BigDecimal grossPay, BigDecimal federalTaxableGross, BigDecimal totalTaxes,
                         BigDecimal totalDeductions, BigDecimal netPay) {
    }

    /** gross - taxes - deductions == net check. */
    public record Validation(boolean ok, String message) {
    }

    public List<LineItem> itemsOf(Category category) {
        return items.stream().filter(i -> i.category() == category).toList();
    }
}
