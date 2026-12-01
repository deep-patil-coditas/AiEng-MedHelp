package com.aieng.medhelp.platform.disease;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.aieng.medhelp.platform.api.DiseaseProfileProvider;
import com.aieng.medhelp.platform.support.PlatformTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

@PlatformTest
@Import(StubDiseaseProfileProvider.Config.class)
class DiseaseProviderOverrideTest {

    @Autowired
    ApplicationContext context;

    @Test
    @DisplayName("PLAT-T47 a user-defined provider is the only DiseaseProfileProvider bean (the fallback is not a bean)")
    void userProviderWins() {
        Map<String, DiseaseProfileProvider> providers = context.getBeansOfType(DiseaseProfileProvider.class);
        assertThat(providers).hasSize(1);
        assertThat(providers.values().iterator().next()).isInstanceOf(StubDiseaseProfileProvider.class);
    }
}
