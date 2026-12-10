package io.github.davidk9411.paystub.parser;

import java.math.BigDecimal;

/**
 * One row of the paystub. {@code current} or {@code ytd} can be zero when the stub only prints
 * the other column (e.g. an earning paid earlier in the year shows YTD only).
 */
public record LineItem(Category category, ItemCode code, String description,
                       BigDecimal current, BigDecimal ytd) {
}
