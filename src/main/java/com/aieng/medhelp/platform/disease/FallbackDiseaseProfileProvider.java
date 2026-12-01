package com.aieng.medhelp.platform.disease;

import com.aieng.medhelp.platform.api.DiseaseProfile;
import com.aieng.medhelp.platform.api.DiseaseProfileProvider;

/**
 * Used when no other {@link DiseaseProfileProvider} bean exists, so the platform runs on its own (PLAT-S32).
 * Deliberately <b>not</b> a bean (D-session06-A4); agent-tools supplies the real provider.
 */
final class FallbackDiseaseProfileProvider implements DiseaseProfileProvider {

    static final FallbackDiseaseProfileProvider INSTANCE = new FallbackDiseaseProfileProvider();

    private FallbackDiseaseProfileProvider() {
    }

    @Override
    public DiseaseProfile profile(String normalisedDisease) {
        return DiseaseProfile.notFound(normalisedDisease);
    }
}
