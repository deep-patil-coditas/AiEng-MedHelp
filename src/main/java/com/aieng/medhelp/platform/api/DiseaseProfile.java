package com.aieng.medhelp.platform.api;

import java.util.List;

/** Disease profile (FR-TOOL-11). Produced by agent-tools; defined here so the disease endpoint can return it. */
public record DiseaseProfile(String disease, boolean found, List<MortalityFigure> mortality, List<String> keySymptoms,
                             List<String> riskFactors, List<String> diagnosticCriteria, List<Citation> citations) {

    /** A {@code found: false} profile with empty lists. */
    public static DiseaseProfile notFound(String disease) {
        return new DiseaseProfile(disease, false, List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
