package io.github.davidk9411.paystub.parser;

/** Which section of the paystub a line item came from. */
public enum Category {
    EARNING,
    TAX,
    PRE_TAX_DEDUCTION,
    POST_TAX_DEDUCTION,
    EMPLOYER_BENEFIT
}
