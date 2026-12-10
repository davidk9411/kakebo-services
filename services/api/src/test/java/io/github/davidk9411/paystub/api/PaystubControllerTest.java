package io.github.davidk9411.paystub.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaystubControllerTest {

    @Test
    void safeNameStripsPathsAndOddCharacters() {
        assertThat(PaystubController.safeName("C:\\Users\\me\\Nov stub.pdf")).isEqualTo("Nov stub.pdf");
        assertThat(PaystubController.safeName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(PaystubController.safeName("a<b>.pdf")).isEqualTo("a_b_.pdf");
        assertThat(PaystubController.safeName(null)).isEqualTo("paystub.pdf");
    }
}
