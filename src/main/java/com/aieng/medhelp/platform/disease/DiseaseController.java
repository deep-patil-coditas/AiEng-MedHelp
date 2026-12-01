package com.aieng.medhelp.platform.disease;

import java.security.Principal;
import java.util.List;

import com.aieng.medhelp.platform.api.Citation;
import com.aieng.medhelp.platform.api.DiseaseNames;
import com.aieng.medhelp.platform.api.DiseaseProfile;
import com.aieng.medhelp.platform.api.DiseaseProfileProvider;
import com.aieng.medhelp.platform.api.RegistryService;
import com.aieng.medhelp.platform.web.ApiException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/diseases/{name}} (PLAT-S30..S32). */
@RestController
class DiseaseController {

    static final int MAX_NAME = 100;

    private final ObjectProvider<DiseaseProfileProvider> providers;
    private final RegistryService registry;

    DiseaseController(ObjectProvider<DiseaseProfileProvider> providers, RegistryService registry) {
        this.providers = providers;
        this.registry = registry;
    }

    @GetMapping("/api/diseases/{name}")
    DiseaseProfile profile(@PathVariable String name, Principal principal) {
        String disease = DiseaseNames.normalise(name);
        if (disease == null || disease.isEmpty() || disease.length() > MAX_NAME) {
            throw ApiException.validation("name must be 1.." + MAX_NAME + " characters.");
        }
        DiseaseProfile profile = providers.getIfAvailable(() -> FallbackDiseaseProfileProvider.INSTANCE)
                .profile(disease);
        // Written only after the provider returned; a provider failure leaves no entry (PLAT-S31).
        registry.recordDiseaseSearch(principal.getName(), disease, citedDocIds(profile));
        return profile;
    }

    private static List<String> citedDocIds(DiseaseProfile profile) {
        if (profile.citations() == null) {
            return List.of();
        }
        return profile.citations().stream().map(Citation::docId).distinct().toList();
    }
}
