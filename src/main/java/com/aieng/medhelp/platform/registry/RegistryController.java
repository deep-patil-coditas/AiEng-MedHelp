package com.aieng.medhelp.platform.registry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

import com.aieng.medhelp.platform.api.QueryType;
import com.aieng.medhelp.platform.web.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/registry}: a DOCTOR sees own entries, an ADMIN sees all (PLAT-S42, PLAT-S43). */
@RestController
class RegistryController {

    static final int MAX_SIZE = 100;

    private final RegistryEntryRepository entries;

    RegistryController(RegistryEntryRepository entries) {
        this.entries = entries;
    }

    @GetMapping("/api/registry")
    RegistryPage list(@RequestParam(required = false) String queryType,
                      @RequestParam(required = false) String from,
                      @RequestParam(required = false) String to,
                      @RequestParam(defaultValue = "0") int page,
                      @RequestParam(defaultValue = "20") int size,
                      Authentication auth) {
        if (page < 0) {
            throw ApiException.validation("page must be 0 or more.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw ApiException.validation("size must be between 1 and " + MAX_SIZE + ".");
        }
        LocalDate fromDate = date("from", from);
        LocalDate toDate = date("to", to);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw ApiException.validation("from must not be after to.");
        }

        Specification<RegistryEntryEntity> spec = (root, q, cb) -> cb.conjunction();
        if (!isAdmin(auth)) {
            String username = auth.getName();
            spec = spec.and((root, q, cb) -> cb.equal(root.get("username"), username));
        }
        if (queryType != null && !queryType.isBlank()) {
            QueryType type = queryType(queryType);
            spec = spec.and((root, q, cb) -> cb.equal(root.get("queryType"), type));
        }
        if (fromDate != null) {
            Instant start = fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start));
        }
        if (toDate != null) {
            Instant end = toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            spec = spec.and((root, q, cb) -> cb.lessThan(root.get("createdAt"), end));
        }
        Page<RegistryEntryEntity> result = entries.findAll(spec,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new RegistryPage(result.map(RegistryEntryEntity::toView).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    private static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private static LocalDate date(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw ApiException.validation(field + " must be an ISO date (yyyy-MM-dd).");
        }
    }

    private static QueryType queryType(String value) {
        try {
            return QueryType.valueOf(value.strip());
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("queryType must be DISEASE_SEARCH or DIAGNOSIS.");
        }
    }
}
