package io.github.davidk9411.paystub.parser;

import java.util.Locale;

/**
 * Normalized meaning of a line item, so the UI and later analytics do not depend on
 * the exact wording printed on the stub.
 */
public enum ItemCode {
    // Earnings
    REGULAR_PAY,
    OVERTIME,
    LOCATION_PAY,
    OTHER_EARNING,
    // Taxes
    FEDERAL_INCOME_TAX,
    SOCIAL_SECURITY,
    MEDICARE,
    STATE_INCOME_TAX,
    LOCAL_INCOME_TAX,
    OTHER_TAX,
    // Deductions
    RETIREMENT_414H,
    DEFERRED_COMP_457,
    HEALTH_INSURANCE,
    FLEX_SPENDING,
    UNION_DUES,
    OTHER_DEDUCTION,
    // Employer paid
    EMPLOYER_BENEFIT;

    /** Best-effort mapping from the printed description to a code. */
    public static ItemCode classify(Category category, String description) {
        String d = description.toUpperCase(Locale.ROOT);
        return switch (category) {
            case EARNING -> {
                if (d.contains("OVERTIME") || d.matches(".*\\bOT\\b.*")) yield OVERTIME;
                if (d.contains("LOCATION") || d.contains("GEOGRAPHIC")) yield LOCATION_PAY;
                if (d.contains("REGULAR") || d.contains("BIWEEKLY") || d.contains("SALARY")) yield REGULAR_PAY;
                yield OTHER_EARNING;
            }
            case TAX -> {
                if (d.contains("OASDI") || d.contains("SOCIAL SEC") || d.contains("FICA")) yield SOCIAL_SECURITY;
                if (d.contains("MEDICARE") || d.matches(".*\\bMED\\b.*")) yield MEDICARE;
                if (d.contains("FED")) yield FEDERAL_INCOME_TAX;
                if (d.contains("NYC") || d.contains("NEW YORK CITY") || d.contains("YONKERS") || d.contains("LOCAL")) yield LOCAL_INCOME_TAX;
                if (d.contains("STATE") || d.startsWith("NY")) yield STATE_INCOME_TAX;
                yield OTHER_TAX;
            }
            case PRE_TAX_DEDUCTION, POST_TAX_DEDUCTION -> {
                if (d.contains("414") || d.contains("RETIRE") || d.contains("ERS") || d.contains("TRS") || d.contains("PFRS")) yield RETIREMENT_414H;
                if (d.contains("457") || d.contains("DEF COMP") || d.contains("DEFERRED")) yield DEFERRED_COMP_457;
                if (d.contains("NYSHIP") || d.contains("HEALTH") || d.contains("DENTAL") || d.contains("VISION")) yield HEALTH_INSURANCE;
                if (d.contains("FLEX") || d.contains("FSA") || d.contains("DCAP") || d.contains("HCSA")) yield FLEX_SPENDING;
                if (d.contains("UNION") || d.contains("DUES") || d.contains("AGENCY SHOP") || d.contains("CSEA") || d.contains("PEF")) yield UNION_DUES;
                yield OTHER_DEDUCTION;
            }
            case EMPLOYER_BENEFIT -> EMPLOYER_BENEFIT;
        };
    }
}
