# platform — Implementation plan

Status: draft for approval (session 06, 2026-12-01)
Derived from: `docs/modules/platform/spec.md` (commit `b3983b6`) and `docs/modules/platform/test.md` (PLAT-T01..T60)

## 0. Layout and conventions

- **One Maven module, one Spring Boot app** (D-session06-Q1). Base package `com.aieng.medhelp`, with one package
  per SDD module: `platform`, `tools`, `orchestrator`, `eval` (the last three are created by their own modules).
- **Only `com.aieng.medhelp.platform.api` is public to other modules.** Everything else under `platform.*` is
  package-private wherever Java allows it. The ArchUnit rule that enforces this ("agent packages depend only on
  `platform.api`") goes in agent-tools' test.md, because that is the first module with a consumer.
- Main code lives in `src/main/java/com/aieng/medhelp/...` and tests in `src/test/java/com/aieng/medhelp/platform/...`.
  Every test method has `@DisplayName("PLAT-Tnn …")`.
- Test-first per slice (D-session06-Q2): every step has a `test(platform)` commit, then a `feat(platform)` commit.
  The test commit may add the public signatures from spec §2/§4 plus stubs that throw `UnsupportedOperationException`,
  so the new tests **compile and then fail on their assertions**, not on compilation.

## 1. Classes / files

### 1.1 Main code

| Name | Location (`com.aieng.medhelp.` …) | Responsibility | Spec rules |
|---|---|---|---|
| `MedHelpApplication` | (root) | `@SpringBootApplication`, `@ConfigurationPropertiesScan` | — |
| `KnowledgeBase`, `RegistryService`, `DiseaseProfileProvider` | `platform.api` | Interfaces exactly as in spec §2.2 | S50, S51, S41, S30 |
| `DiseaseNames` | `platform.api` | `normalise`: trim, collapse `\s+`, `toLowerCase(Locale.ROOT)` | S19 |
| `DocumentType`, `QueryType`, `DiagnosisStatus`, `DocumentView`, `KbQuery`, `ChunkHit`, `Chunk`, `Citation`, `DiseaseProfile`, `MortalityFigure` | `platform.api` | Shared records/enums exactly as in spec §4 | §4 |
| `MedHelpProperties` | `platform.config` | `@ConfigurationProperties("medhelp")`: `vectorStore.path`, `chunking.chunkSize/overlap`, `search.topK`, `upload.maxSize`, `seed.enabled`, `security.doctorPassword/adminPassword` (bound from `${MEDHELP_DOCTOR_PASSWORD:}` / `${MEDHELP_ADMIN_PASSWORD:}`) | S01, §4 config |
| `ClockConfig` | `platform.config` | `Clock` bean (`Clock.systemUTC()`). Tests override it with a `@Primary` `TestClock` | D-session05-A3 |
| `SecurityConfig` | `platform.security` | Filter chain: HTTP Basic, stateless, CSRF off, `/error` permitted, role rules (S03), JSON entry point and access-denied handler. `InMemoryUserDetailsManager` with BCrypt. Throws `IllegalStateException("MEDHELP_DOCTOR_PASSWORD is not set")` (or the ADMIN one) when a password is blank | S01–S03 |
| `JsonAuthHandlers` | `platform.security` | `AuthenticationEntryPoint` (401 + `WWW-Authenticate: Basic realm="medhelp"`) and `AccessDeniedHandler` (403), both writing `ApiError` | S02, S03, S60 |
| `ApiError` | `platform.web` | `{code, message}`. The 409 variant `DuplicateApiError` adds `existingDocId` | S60, §6 |
| `ApiException` (+ `ValidationException`, `NotFoundException`, `DuplicateDocumentException`, `FileTooLargeException`, `UnsupportedFormatException`, `NoExtractableTextException`) | `platform.web` | Typed errors, each carrying its code and HTTP status | §6 |
| `ApiExceptionHandler` | `platform.web` | `@RestControllerAdvice`. Maps `ApiException`, `MaxUploadSizeExceededException` → 413, bind/type-mismatch/missing-part → 400 `VALIDATION_ERROR`, `NoResourceFoundException` → 404 `NOT_FOUND`, `HttpRequestMethodNotSupportedException` → 405, anything else → 500 `INTERNAL_ERROR` with a generic message, logged at ERROR | S60, §6 |
| `SeedManifest` | `platform.kb.seed` | Reads `classpath:seed/manifest.json` into `SeedEntry(docId, path, title, diseases, type, source, year)` | S04 |
| `SeedLoader` | `platform.kb.seed` | `ApplicationRunner` that runs the startup order (S07): load the store → rebuild the catalog → index missing seed entries (owner `seed`, one shared `uploadedAt` = clock now) → save if anything changed. Skipped when `seed.enabled=false` (the load and rebuild still run) | S07 |
| `ChunkVectorStore` | `platform.kb.store` | `extends SimpleVectorStore` (Spring AI 1.1.8). Adds `addEmbedded(List<Document>, List<float[]>)`, which puts precomputed vectors straight into the protected `store` map (so nothing is half-indexed), `removeDoc(docId)`, `all()` and `search(float[] query, Predicate<Map> filter, int topK)` using `EmbeddingMath.cosineSimilarity` | S17, S22, S50, §6 |
| `VectorStorePersister` / `FileVectorStorePersister` | `platform.kb.store` | `load()`: reads the file if it exists; on a parse failure it throws `IllegalStateException("Vector store file <path> is unreadable …")` and leaves the file untouched. `save()`: `store.save(tmp)` in the same directory, then `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`. An interface, so T16 can spy on it | S07, S08 |
| `TextExtractor` | `platform.kb.ingest` | TXT/MD: UTF-8, CRLF/CR → LF. PDF: `PagePdfDocumentReader` → one `PageText(page, text)` per page. Blank overall → `NoExtractableTextException` | S13 |
| `TokenCounter` | `platform.kb.ingest` | Wraps jtokkit `cl100k_base`: `encode`/`decode`/`count` | S15, S16 |
| `MarkdownChunker` | `platform.kb.ingest` | Splits at `^## ` lines (`###` stays inside; `intro` before the first one). A section over `chunkSize` is split into body windows of `chunkSize − headingTokens` with `overlap`, and the `## heading` line is prepended to each window | S15 |
| `WindowChunker` | `platform.kb.ingest` | Fixed token windows `chunkSize`/`overlap`, per PDF page (`page` metadata) or over the whole TXT | S16 |
| `UploadValidator` | `platform.kb.ingest` | Metadata rules (S10, year limit from `Clock`), format rules (S11: extension, content type, `%PDF-` magic), explicit size check (S12) | S10–S12 |
| `DocumentIndexer` | `platform.kb` | The single write path for seeds and uploads, run under one `ReentrantLock`: hash → duplicate check → extract → chunk → embed **all** (`EmbeddingModel.embed(List<String>)`) → `addEmbedded` → `save` (on failure: `removeDoc`, rethrow) → catalog row. Also `delete(docId)` under the same lock. Logs one INFO line per upload: `docId`, `title`, `chunkCount`, `username` | S08, S14, S17, S18, S22, S61, §6 |
| `DocumentEntity` + `DocumentRepository` | `platform.kb.catalog` | H2 table `documents` (`doc_id` PK, `title`, `type`, `source`, `publication_year`, `uploaded_by`, `uploaded_at`, `chunk_count`, `content_hash` unique), element collection `document_diseases` | S07, S20, S21 |
| `CatalogRebuilder` | `platform.kb.catalog` | Groups `ChunkVectorStore.all()` by `docId` and saves one `DocumentEntity` per group from the first chunk's metadata, with `chunkCount` = the group size | S07 |
| `KnowledgeBaseService` | `platform.kb` | Implements `KnowledgeBase`. `search`: validates `query`/`topK` (`IllegalArgumentException`), embeds the query, filters in Java (normalised disease ∈ `diseases`, `type`, `year ≥ yearFrom` with null years excluded), returns the top-k `ChunkHit`s by score. `chunksOf`: sorted by `chunkIndex`. `document`: from the catalog | S50, S51 |
| `DocumentController` | `platform.kb.web` | `POST/GET /api/documents`, `GET/DELETE /api/documents/{docId}` | S10–S22 |
| `RegistryEntryEntity` + `RegistryEntryRepository` | `platform.registry` | Table `registry_entries` (`id` UUID, `username`, `created_at`, `query_type`, `disease`, `status`) and element collection `registry_cited_docs(entry_id, doc_id)`. No other column | S40 |
| `RegistryServiceImpl` | `platform.registry` | Implements `RegistryService`, takes the timestamp from `Clock` | S40, S41 |
| `RegistryController` | `platform.registry` | `GET /api/registry`: role-based scope, filters, `from ≤ to` and paging checks, returns `RegistryPage` `{content, page, size, totalElements, totalPages}` | S42, S43 |
| `FallbackDiseaseProfileProvider` | `platform.disease` | **Not a bean.** It returns `found: false` with empty lists | S32 |
| `DiseaseController` | `platform.disease` | `GET /api/diseases/{name}`: normalise and validate, use `ObjectProvider<DiseaseProfileProvider>.getIfAvailable(fallback)`, then `recordDiseaseSearch` with the distinct citation docIds (only after the provider returns) | S30–S32 |

### 1.2 Resources

| File | Content |
|---|---|
| `src/main/resources/application.yml` | `spring.servlet.multipart.max-file-size/max-request-size: 10MB`, H2 `jdbc:h2:mem:medhelp`, `ddl-auto: create-drop`, `open-in-view: false`, `medhelp.*` defaults (§4 config), `spring.ai.model.embedding: transformers`, `spring.ai.model.chat: none` (until agent-orchestrator) |
| `src/main/resources/seed/manifest.json` | 18 entries (PLAT-S04) |
| `src/main/resources/seed/facts/<disease-slug>.md` × 12 | `tuberculosis`, `hodgkin-lymphoma`, `hiv`, `infective-endocarditis`, `falciparum-malaria`, `dengue`, `typhoid-fever`, `sepsis`, `brucellosis`, `sarcoidosis`, `influenza`, `community-acquired-pneumonia` → docIds `seed-fact-<slug>` |
| `src/main/resources/seed/cases/<slug>.md` × 6 | `tb-01`, `hodgkin-01`, `malaria-01`, `endocarditis-01`, `brucellosis-01`, `typhoid-01` → docIds `seed-case-<slug>` |
| `src/test/resources/application-test.yml` | `spring.ai.model.embedding: none` (no ONNX), `MEDHELP_DOCTOR_PASSWORD: doctor-pass`, `MEDHELP_ADMIN_PASSWORD: admin-pass`, logging levels |

**Seed content rules** (D-session06-Q3): synthetic, but every figure is **plausible and distinctive**: realistic
range, deliberately unusual precision (one decimal), and not equal to commonly published values. This way an answer
that shows the exact doc figure was grounded in the doc. For example, `tuberculosis.md` `## Mortality`: "untreated
smear-positive pulmonary TB: 43.7% at 5 years; treated drug-susceptible TB: 4.2%". `seed-case-tb-01` reports a
different cohort figure (e.g. "in-hospital case fatality 11.3%"). Sarcoidosis `## Mortality`: "No mortality figure is
available in this source." (no digits anywhere in that section). The injection sentence goes in
`seed-case-brucellosis-01` only. FACT sheets are about 600–1,200 tokens, so most sections become 1–2 chunks. Case
reports have `## Presentation`, `## Examination`, `## Investigations`, `## Outcome`, with clear findings and
negatives, so that `find_similar_cases` and the eval have something to match.

### 1.3 Test code

| Name | Kind | Test IDs |
|---|---|---|
| `support/FakeEmbeddingModel` | fixture (test.md spec), `@Primary` via `support/PlatformTestConfig` | — |
| `support/TestClock` | fixture, mutable, starts `2026-12-01T10:00:00Z`, `@Primary` | — |
| `support/PlatformTest` | meta-annotation: `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, `@Import(PlatformTestConfig)`, `@DirtiesContext` + a `@DynamicPropertySource` temp store path | — |
| `support/TestFiles` | builders: `leptospirosis.md`, `threePagePdf()`, `imageOnlyPdf()` (PDFBox), `bytes(11 MB)`, `numberedWords(n)` | — |
| `support/Apps` | starts and stops the app with `SpringApplicationBuilder` on a given store path (restart tests) | — |
| `seed/SeedCorpusTest` | unit | T07, T08, T09 |
| `api/DiseaseNamesTest` | unit | T34 |
| `kb/ingest/MarkdownChunkerTest`, `WindowChunkerTest` | unit | T27–T30, T31 |
| `security/SecurityTest` | web (+ restart-style for T01) | T01, T02, T03, T06 |
| `kb/KnowledgeBaseStartupTest` | restart | T10, T13 |
| `kb/KnowledgeBaseSearchTest` | web | T54, T56, T57 |
| `kb/UploadTest` | web | T04, T14, T15, T18–T26, T32, T33, T55 |
| `kb/UploadFailureTest` | web (spy persister, throwing embedder) | T16, T17 |
| `kb/UploadLoggingTest` | web + `OutputCaptureExtension` | T59 |
| `registry/RegistryTest` | web | T48–T53 |
| `kb/DocumentReadDeleteTest` | web | T05, T35–T40 |
| `kb/SeedRestartTest` | restart | T11, T12 |
| `disease/DiseaseEndpointTest` | web (fallback, and with `StubDiseaseProfileProvider`) | T41–T46 |
| `disease/DiseaseProviderOverrideTest` | context (`ApplicationContextRunner` or a slim `@SpringBootTest`) | T47 |
| `web/ErrorBodyTest` | web + output capture | T58 |
| `eval/OnnxEmbeddingSmokeIT` | `@Tag("eval")`, real ONNX | T60 |

## 2. Dependencies

| Dependency | Version | Why |
|---|---|---|
| `spring-boot-starter-parent` | 3.5.16 | NFR-02. Boot 3.5 line. Spring AI 2.x needs Boot 4, so it's out |
| `spring-ai-bom` | 1.1.8 | Latest Spring AI on Boot 3.5 |
| `spring-boot-starter-web`, `-security`, `-data-jpa`, `-validation` | from Boot | — |
| `com.h2database:h2` (runtime) | 2.3.232 (Boot) | — |
| `spring-ai-vector-store` (`SimpleVectorStore`) | 1.1.8 | S17 |
| `spring-ai-starter-model-transformers` | 1.1.8 (ONNX Runtime 1.20.0, DJL tokenizers 0.32.0) | Local all-MiniLM-L6-v2 embeddings |
| `spring-ai-pdf-document-reader` | 1.1.8 (PDFBox 3.0.7) | S13. PDFBox is also used by tests to generate PDFs |
| `com.knuddels:jtokkit` | 1.1.0 (via `spring-ai-commons`), declared explicitly | S15, S16 |
| `spring-boot-starter-test`, `spring-security-test` | from Boot | Tests |
| Maven wrapper | 3.3.4, Maven 3.9.x distribution | No global Maven installed |
| surefire / failsafe | 3.5.6 (Boot) | Surefire excludes the `eval` tag; the `eval` profile runs failsafe on `*IT` with `groups=eval` |

The Anthropic starter is **not** added here; agent-orchestrator adds it. Other modules used: none (platform is first).
`maven.compiler.release=21` (built on the local JDK 25).

## 3. Steps

Every step ends with `./mvnw.cmd test` green (after its feat commit), or with exactly the new tests failing on
assertions (after its test commit). Push after each commit.

| # | Work | Tests | Commits |
|---|---|---|---|
| 0 | Scaffold: Maven wrapper + `pom.xml` (§2) + `MedHelpApplication`, `application.yml`, `application-test.yml`, `.gitignore` += `data/`. Shared test fixtures (`support/*`). `mvnw test` runs 0 tests and is green | — | `chore(platform): scaffold Spring Boot project with Maven wrapper` |
| 1 | Seed corpus: manifest + 12 FACT sheets + 6 case reports, following the §1.2 content rules | T07–T09 | `test(platform): add seed corpus checks (PLAT-T07..T09)` → `feat(platform): add synthetic seed corpus` |
| 2 | `platform.api` records and interfaces, `DiseaseNames`, `TokenCounter`, `MarkdownChunker`, `WindowChunker` | T27–T31, T34 | `test(platform): add chunking and disease-name tests` → `feat(platform): add shared API types, disease names and chunkers` |
| 3 | Security + error handling: `MedHelpProperties`, `SecurityConfig`, JSON 401/403, `ApiExceptionHandler` (incl. `NOT_FOUND`/`METHOD_NOT_ALLOWED`) | T01, T02, T03, T06 | `test(platform): add security tests` → `feat(platform): add HTTP Basic security and JSON errors` |
| 4 | Knowledge base core: `ChunkVectorStore`, `FileVectorStorePersister`, `TextExtractor`, `DocumentIndexer` (index path), catalog + `CatalogRebuilder`, `SeedLoader`, `KnowledgeBaseService` | T10, T13, T54, T56, T57 | `test(platform): add knowledge base startup and search tests` → `feat(platform): index seed corpus into persistent vector store` |
| 5 | Upload: `UploadValidator`, duplicate check, `POST /api/documents`, rollback on a save failure, INFO log line | T04, T14–T26, T32, T33, T55, T59 | `test(platform): add upload tests` → `feat(platform): add document upload` |
| 6 | Registry: entity, `RegistryServiceImpl`, `GET /api/registry` | T48–T53 | `test(platform): add registry tests` → `feat(platform): add registry audit log` |
| 7 | Document read/delete: list with filters and sort, get, delete (+ store save) | T05, T12, T35–T40 | `test(platform): add document read and delete tests` → `feat(platform): add document list, get and delete` |
| 8 | Disease search endpoint + fallback provider + registry write; restart test with upload + search | T11, T41–T47 | `test(platform): add disease search tests` → `feat(platform): add disease search endpoint` |
| 9 | Error-body sweep over all error paths (fix any gaps the sweep finds) | T58 | `test(platform): add error body sweep` → `feat(platform): …` only if a fix is needed |
| 10 | `eval` Maven profile (failsafe, `groups=eval`) + real ONNX smoke test | T60 | `test(platform): add ONNX embedding smoke test (eval profile)` + `chore(platform): add eval Maven profile` |

Why this order differs from test.md's section order: T04/T05/T11/T12/T39 need the upload, list, registry or disease
endpoints, so each of them lands in the first step where all its dependencies exist.

## 4. Risks / open points

| Risk | Mitigation |
|---|---|
| `SimpleVectorStore.doAdd` embeds and stores one chunk at a time, so an embedding failure on chunk 2 would leave chunk 1 stored (breaks §6 / T17) | `ChunkVectorStore.addEmbedded` takes vectors computed up front, and `DocumentIndexer` embeds everything before touching the store. Verified: `store` is a `protected` map in 1.1.8 |
| `SimpleVectorStore` metadata filters are SpEL-based and don't do "value in list" for `diseases` | Filter in Java over `store.values()` (the corpus is small: hundreds of chunks). Revisit only if the corpus grows |
| MockMvc bypasses the multipart resolver, so `MaxUploadSizeExceededException` never fires in T22 | `UploadValidator` also checks `file.getSize() > upload.maxSize` → 413. The exception mapping stays for real servers |
| The Transformers auto-config downloads ONNX (~90 MB) on context start | `spring.ai.model.embedding: none` in the `test` profile + `FakeEmbeddingModel`. Only T60 (`-Peval`) uses the real model. First real start needs network or a warm cache (documented in the README later) |
| H2 2.x keywords (`YEAR`, `VALUE`, possibly `TIMESTAMP`) as column names | The columns are named `publication_year` and `created_at`. T49 asserts the actual column list (`ID, USERNAME, CREATED_AT, QUERY_TYPE, DISEASE, STATUS` + `ENTRY_ID, DOC_ID`) |
| `@ConditionalOnMissingBean` on a user `@Configuration` is order-dependent | The fallback provider isn't a bean; `DiseaseController` uses `ObjectProvider.getIfAvailable` (T41, T47) |
| `ATOMIC_MOVE` can fail on some Windows filesystems | Temp file in the same directory. If `AtomicMoveNotSupportedException` is thrown, fall back to `REPLACE_EXISTING` |
| Restart tests start full contexts several times (slow) | Only `KnowledgeBaseStartupTest`/`SeedRestartTest`/T01 do this. Everything else shares a cached context per class |
| `SimpleVectorStore` logs "Calling EmbeddingModel for document id …" | Our path doesn't call `doAdd`; even if it did, only ids are logged (S61 OK) |
| Scaffold needs the Maven wrapper with no global Maven | Generate the project via start.spring.io (Boot 3.5.16) or download `maven-wrapper` 3.3.4 from Maven Central; commit `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` |

## 5. Definition of done

- PLAT-T01..T59 implemented, each with its ID in `@DisplayName`, all passing under `./mvnw.cmd test` (offline, no
  API key, no ONNX download). PLAT-T60 passing under `./mvnw.cmd verify -Peval`.
- Every spec rule in the test.md coverage table has a passing test.
- Spec unchanged during implementation, or amended and committed before the matching code.
- `./mvnw.cmd test` with `MEDHELP_*` passwords unset still passes (the tests supply their own). A real start with the
  passwords set serves the 18 seed documents at `GET /api/documents`.
- No document text or request bodies in the logs (T59). No `data/`, `target/` or secrets committed.

## 6. Decision log

| ID | Question | Decision |
|---|---|---|
| D-session06-Q1 | Code layout for the 4 modules | One Maven module, one Boot app, a package per module; only `platform.api` is public. An ArchUnit boundary rule is added with agent-tools |
| D-session06-Q2 | Commit granularity | Vertical slices (11 steps), each a failing `test(platform)` commit followed by a `feat(platform)` commit |
| D-session06-Q3 | Numbers in the synthetic seed corpus | Plausible but distinctive (realistic range, unusual one-decimal precision) so grounding can be proven |
| D-session06-A1 | Decided without asking (spec amended in `b3983b6`) | `NOT_FOUND` 404 / `METHOD_NOT_ALLOWED` 405 error codes for framework errors |
| D-session06-A2 | Decided without asking | Base package `com.aieng.medhelp`; Spring Boot 3.5.16 + Spring AI 1.1.8 (latest 1.x; 2.x needs Boot 4) |
| D-session06-A3 | Decided without asking | `ChunkVectorStore extends SimpleVectorStore`: embed all chunks first, then insert; Java-side metadata filtering for search |
| D-session06-A4 | Decided without asking | Fallback disease provider is not a bean; resolved via `ObjectProvider.getIfAvailable` |
| D-session06-A5 | Decided without asking | Explicit size check in `UploadValidator` in addition to the multipart limit (MockMvc doesn't enforce it) |
| D-session06-A6 | Decided without asking | H2 column names `publication_year` / `created_at` to avoid H2 keywords |
| D-session06-A7 | Decided without asking | Test commits may add signatures + `UnsupportedOperationException` stubs so the tests fail on assertions, not on compilation |
| D-session06-A8 | Decided without asking | The test profile disables the Transformers embedding auto-config (`spring.ai.model.embedding: none`); the Anthropic starter is not a platform dependency |
