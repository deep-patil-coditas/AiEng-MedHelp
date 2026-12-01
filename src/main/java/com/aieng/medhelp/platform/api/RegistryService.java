package com.aieng.medhelp.platform.api;

import java.util.Collection;

/** The only writer of the registry audit log (PLAT-S41). */
public interface RegistryService {

    void recordDiseaseSearch(String username, String normalisedDisease, Collection<String> citedDocIds);

    void recordDiagnosis(String username, DiagnosisStatus status, Collection<String> citedDocIds);
}
