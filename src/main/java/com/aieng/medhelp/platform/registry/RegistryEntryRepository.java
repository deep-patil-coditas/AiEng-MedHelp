package com.aieng.medhelp.platform.registry;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface RegistryEntryRepository extends JpaRepository<RegistryEntryEntity, UUID>,
        JpaSpecificationExecutor<RegistryEntryEntity> {
}
