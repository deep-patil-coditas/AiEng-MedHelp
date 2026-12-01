package com.aieng.medhelp.platform.disease;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.aieng.medhelp.platform.api.Citation;
import com.aieng.medhelp.platform.api.DiseaseProfile;
import com.aieng.medhelp.platform.api.DiseaseProfileProvider;
import com.aieng.medhelp.platform.api.MortalityFigure;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Canned profiles per name; throws for {@code boom}; records every name it receives (test.md fixture). */
public class StubDiseaseProfileProvider implements DiseaseProfileProvider {

    static final Citation TB_FACT = new Citation("seed-fact-tuberculosis", "Tuberculosis — fact sheet",
            "untreated smear-positive pulmonary TB has a mortality of 43.7% at 5 years");
    static final Citation TB_FACT_2 = new Citation("seed-fact-tuberculosis", "Tuberculosis — fact sheet",
            "drug-susceptible TB has a case fatality of 4.2%");
    static final Citation TB_CASE = new Citation("seed-case-tb-01",
            "Case report: pulmonary tuberculosis presenting as prolonged fever and weight loss",
            "the in-hospital case fatality was 11.3%");

    static final DiseaseProfile TUBERCULOSIS = new DiseaseProfile("tuberculosis", true,
            List.of(new MortalityFigure("43.7%", "untreated, 5 years", TB_FACT),
                    new MortalityFigure("11.3%", "in-hospital case fatality", TB_CASE)),
            List.of("Cough lasting more than 2 weeks", "Drenching night sweats"),
            List.of("HIV infection"),
            List.of("Positive sputum culture"),
            List.of(TB_FACT, TB_FACT_2, TB_CASE));

    final List<String> received = new CopyOnWriteArrayList<>();

    @Override
    public DiseaseProfile profile(String normalisedDisease) {
        received.add(normalisedDisease);
        return switch (normalisedDisease) {
            case "tuberculosis" -> TUBERCULOSIS;
            case "boom" -> throw new IllegalStateException("stub provider failure for boom");
            default -> DiseaseProfile.notFound(normalisedDisease);
        };
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        StubDiseaseProfileProvider stubDiseaseProfileProvider() {
            return new StubDiseaseProfileProvider();
        }
    }
}
