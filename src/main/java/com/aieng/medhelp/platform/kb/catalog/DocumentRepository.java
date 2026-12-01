package com.aieng.medhelp.platform.kb.catalog;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<DocumentEntity, String> {

    Optional<DocumentEntity> findByContentHash(String contentHash);
}
