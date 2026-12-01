package com.aieng.medhelp.platform.registry;

import java.util.Collection;

import com.aieng.medhelp.platform.api.DiagnosisStatus;
import com.aieng.medhelp.platform.api.RegistryService;
import org.springframework.stereotype.Service;

/** Stub (test-first). */
@Service
class RegistryServiceImpl implements RegistryService {

    @Override
    public void recordDiseaseSearch(String username, String normalisedDisease, Collection<String> citedDocIds) {
    }

    @Override
    public void recordDiagnosis(String username, DiagnosisStatus status, Collection<String> citedDocIds) {
    }
}
