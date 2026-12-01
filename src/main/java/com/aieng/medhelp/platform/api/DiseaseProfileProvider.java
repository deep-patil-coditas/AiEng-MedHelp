package com.aieng.medhelp.platform.api;

/** Implemented by agent-tools (get_disease_profile). The platform has a found:false fallback (PLAT-S32). */
public interface DiseaseProfileProvider {

    DiseaseProfile profile(String normalisedDisease);
}
