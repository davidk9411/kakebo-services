package io.github.davidk9411.kakebo.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KakeboControllerTest {

    @Test
    void safeNameStripsPathsAndOddCharacters() {
        assertThat(KakeboController.safeName("C:\\Users\\me\\Nov stub.pdf")).isEqualTo("Nov stub.pdf");
        assertThat(KakeboController.safeName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(KakeboController.safeName("a<b>.pdf")).isEqualTo("a_b_.pdf");
        assertThat(KakeboController.safeName(null)).isEqualTo("kakebo.pdf");
    }
}
