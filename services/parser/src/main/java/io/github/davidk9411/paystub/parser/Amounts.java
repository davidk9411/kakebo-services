package io.github.davidk9411.paystub.parser;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Pattern;

final class Amounts {

    /** 1,234.56  -12.00  (12.00)  12.00-  $1,234.56 */
    private static final Pattern MONEY = Pattern.compile("^\\(?-?\\$?\\d{1,3}(,\\d{3})*(\\.\\d{2})\\)?-?$|^\\(?-?\\$?\\d+\\.\\d{2}\\)?-?$");
    private static final Pattern NUMBER = Pattern.compile("^\\(?-?\\$?[\\d,]*\\d(\\.\\d+)?\\)?-?$");

    private Amounts() {
    }

    static boolean isMoney(String token) {
        return MONEY.matcher(token).matches();
    }

    static boolean isNumber(String token) {
        return NUMBER.matcher(token).matches();
    }

    static Optional<BigDecimal> parse(String token) {
        if (!isNumber(token)) {
            return Optional.empty();
        }
        boolean negative = token.startsWith("(") || token.startsWith("-") || token.endsWith("-");
        String digits = token.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal value = new BigDecimal(digits);
        return Optional.of(negative ? value.negate() : value);
    }
}
