package io.github.davidk9411.paystub.parser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NysOscPaystubParserTest {

    private static ParsedPaystub stub;

    @BeforeAll
    static void parse() throws Exception {
        stub = new NysOscPaystubParser().parse(FakePaystubPdf.build());
    }

    @Test
    void readsPayPeriodDates() {
        assertThat(stub.payBeginDate()).isEqualTo(LocalDate.of(2026, 11, 13));
        assertThat(stub.payEndDate()).isEqualTo(LocalDate.of(2026, 11, 26));
        assertThat(stub.payDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    @Test
    void readsEarningsWithCurrentAndYtd() {
        assertThat(stub.itemsOf(Category.EARNING)).containsExactly(
                new LineItem(Category.EARNING, ItemCode.REGULAR_PAY, "Regular Pay", money("3609.87"), money("79417.14")),
                new LineItem(Category.EARNING, ItemCode.LOCATION_PAY, "Location Pay", money("115.38"), money("2538.36")),
                new LineItem(Category.EARNING, ItemCode.OTHER_EARNING, "Retro Pay", BigDecimal.ZERO, money("500.00")));
    }

    @Test
    void splitsSideBySideSections() {
        assertThat(stub.itemsOf(Category.TAX)).extracting(LineItem::code).containsExactly(
                ItemCode.FEDERAL_INCOME_TAX, ItemCode.SOCIAL_SECURITY, ItemCode.MEDICARE,
                ItemCode.STATE_INCOME_TAX, ItemCode.LOCAL_INCOME_TAX);
        assertThat(stub.itemsOf(Category.PRE_TAX_DEDUCTION)).extracting(LineItem::code).containsExactly(
                ItemCode.HEALTH_INSURANCE, ItemCode.DEFERRED_COMP_457, ItemCode.RETIREMENT_414H);
        assertThat(stub.itemsOf(Category.POST_TAX_DEDUCTION)).extracting(LineItem::description)
                .containsExactly("CSEA Union Dues");
        assertThat(stub.itemsOf(Category.EMPLOYER_BENEFIT)).extracting(LineItem::current)
                .containsExactly(money("900.00"));
    }

    @Test
    void readsSummaryAndValidates() {
        assertThat(stub.current().grossPay()).isEqualByComparingTo("3725.25");
        assertThat(stub.current().federalTaxableGross()).isEqualByComparingTo("3295.46");
        assertThat(stub.current().totalTaxes()).isEqualByComparingTo("987.88");
        assertThat(stub.current().totalDeductions()).isEqualByComparingTo("474.79");
        assertThat(stub.current().netPay()).isEqualByComparingTo("2262.58");
        assertThat(stub.ytd().netPay()).isEqualByComparingTo("50238.70");
        assertThat(stub.validation().ok()).as(stub.validation().message()).isTrue();
    }

    @Test
    void neverExtractsPersonalHeaderData() {
        assertThat(stub.items()).noneMatch(i -> i.description().contains("SAMPLE") || i.description().contains("Employee"));
    }

    @Test
    void rejectsNonPdf() {
        assertThatThrownBy(() -> new NysOscPaystubParser().parse("hello".getBytes()))
                .isInstanceOf(PaystubParseException.class);
    }

    private static BigDecimal money(String s) {
        return new BigDecimal(s);
    }
}
