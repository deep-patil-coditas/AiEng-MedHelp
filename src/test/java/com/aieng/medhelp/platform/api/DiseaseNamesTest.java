package com.aieng.medhelp.platform.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DiseaseNamesTest {

    @Test
    @DisplayName("PLAT-T34 normalise trims, collapses whitespace, lower-cases with Locale.ROOT, no synonyms")
    void normalise() {
        assertThat(DiseaseNames.normalise("  Infective   Endocarditis ")).isEqualTo("infective endocarditis");
        assertThat(DiseaseNames.normalise("Dengue\tFever\n")).isEqualTo("dengue fever");
        assertThat(DiseaseNames.normalise("TB")).isNotEqualTo(DiseaseNames.normalise("tuberculosis"));

        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(DiseaseNames.normalise("INFLUENZA")).isEqualTo("influenza");
        } finally {
            Locale.setDefault(original);
        }
    }
}
