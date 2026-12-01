package com.aieng.medhelp.platform.registry;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import com.aieng.medhelp.platform.api.DiagnosisStatus;
import com.aieng.medhelp.platform.api.QueryType;
import com.aieng.medhelp.platform.api.RegistryService;
import org.springframework.stereotype.Service;

/** The only registry writer (PLAT-S41). Timestamps come from the {@link Clock} bean. */
@Service
class RegistryServiceImpl implements RegistryService {

    private final RegistryEntryRepository entries;
    private final Clock clock;

    RegistryServiceImpl(RegistryEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    @Override
    public void recordDiseaseSearch(String username, String normalisedDisease, Collection<String> citedDocIds) {
        entries.save(new RegistryEntryEntity(username, clock.instant(), QueryType.DISEASE_SEARCH, normalisedDisease,
                null, ids(citedDocIds)));
    }

    @Override
    public void recordDiagnosis(String username, DiagnosisStatus status, Collection<String> citedDocIds) {
        entries.save(new RegistryEntryEntity(username, clock.instant(), QueryType.DIAGNOSIS, null, status,
                ids(citedDocIds)));
    }

    private static Set<String> ids(Collection<String> citedDocIds) {
        return citedDocIds == null ? Set.of() : new HashSet<>(citedDocIds);
    }
}
