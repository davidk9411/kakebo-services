package io.github.davidk9411.paystub.common.domain;

import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

@Embeddable
public record Totals(BigDecimal gross, BigDecimal fedTaxableGross, BigDecimal totalTaxes,
                     BigDecimal totalDeductions, BigDecimal netPay) {

    public static Totals from(io.github.davidk9411.paystub.parser.ParsedPaystub.Totals t) {
        return new Totals(t.grossPay(), t.federalTaxableGross(), t.totalTaxes(), t.totalDeductions(), t.netPay());
    }
}
