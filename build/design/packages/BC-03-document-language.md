# BC-03 Document & Language Services — Handover Package

| Field | Value |
|---|---|
| BC | BC-03 |
| Module folder | `document-language` |
| Java package | `org.jobsite.documentlanguage.{domain,application,infrastructure,api,contracts}` |
| DB schema | `document_language` |
| Error code prefix | `DOCUMENT_LANGUAGE_` |
| Type | **Generic** (ports + adapters: object storage, text extraction/OCR, machine translation) |
| Wave | 1 |
| Tactical Design § | §15 (plus §2, §2.1, §3 `DocumentId`, `Language`; §4.1/§4.5 CVA use of `TextExtractor`, `Translator`; §16.1) |
| Stories | partial: US-09, US-18, US-34 (storage part); supports US-04 / US-24 (public company logo/images via BC-12) |
| Status | **REVISED (G-W1 errata, 2026-12-08)** |
| Date | 2026-11-28 (draft), 2026-11-30 (revision), 2026-12-08 (G-W1 errata) |

**Revision log (2026-12-08, G-W1 errata)**
- §14.1 step 3 now reads "all documents of the owner": blobs of undeleted documents are deleted, and the file name is erased on every row, including rows soft-deleted earlier. The text now matches INV-BC03-07 (P3-BC03-S1 / P3-BC03-B2 / P3-BC03-B2-impl). `StoredDocumentRepository.findAllByOwner` replaces `findUndeletedByOwner` on this path.
- §10 `ExtractText` lists `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` (kind `UNAVAILABLE`, 503) for a failed blob read, as `StoreDocument` / `DeleteDocument` / `PurgeSeekerDocuments` do (P3-BC03-MUT-T2).
- No contract change.

**Revision log (2026-11-30)**
- Deleted the local `SeekerDataPurged` copy; DLS publishes the BC-04 record `SeekerDataPurged(JobSeekerId, PurgeContext.DLS, Instant)` (XR-01, G-XQ-01). Purge command and payload use typed `JobSeekerId` (XR-23, G-XQ-44).
- `DocumentStore.publicUrl(DocumentId)` added, allowed only for `COMPANY_LOGO` / `COMPANY_IMAGE`, served through a stable public endpoint (XR-18, G-XQ-10). INV-BC03-05 amended.
- Translator stub returns the source text tagged with its language (`translated=false`), as in Foundations §7.3; INV-BC03-09 / AC-BC03-09 rewritten (XR-34, G-XQ-22).
- `uploadPolicy(purpose)` is the single source of upload limits; table per G-XQ-21 (company documents 5 MB, images 2 MB, max 10 images via `maxFilesPerOwner`) (XR-33). BC-04/05 read it and keep no copies.
- `Result` in `contracts.api` allowed (XR-02, G-XQ-02). Versioning additive-only (Q-PROC-01). New events #48–#53: none published or consumed by DLS.
- New ACs AC-BC03-11…13, new tests; Appendix A resolutions; Appendix B updated; Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Store users' files securely, extract raw text from them, and translate text between Arabic and English — as commodity services behind ports. Only the *interpretation* of extracted text belongs to the Core (CVA). The module is called synchronously (Event Map §6: JSP / EMP / CVA / APP / JD → DLS). Its only event is the deletion acknowledgment `SeekerDataPurged(context=DLS)` (#46, BC-04 record).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `DocumentStore`: store, metadata, signed URL, **public URL for company logo/images**, delete, upload policy per purpose | Who may see a private document (owner modules decide: BC-04 visibility, BC-05 "never to seekers") |
| Content-type detection and size limits per purpose (US-09 AC1–2, US-18 AC2); single source of upload limits (G-XQ-21) | Linking a document to a profile, display names, rename, per-owner file counts (BC-04 `SupplementaryDocument`, BC-05 `CompanyDocument` / gallery) |
| `TextExtractor`: PDF / DOCX / TXT, OCR for scanned images (FR-05) | Parsing CV fields, confidence (BC-09) |
| `Translator`: AR ⇄ EN (NFR-90); Phase 1 stub returns source text (G-XQ-22) | Upload REST endpoints (owned by BC-04 / BC-05, which call `DocumentStore`) |
| Purge all seeker documents on `AccountDeletionRequested` (#8) → `SeekerDataPurged(DLS)` (#46) | Employer document purge (no employer deletion flow in Phase 1) |
| Adapters: S3/MinIO (runtime), local filesystem (dev/test); Tika + Tesseract; MT stub | `DocumentUploaded` event (CSV lists it; Event Map does not, G-XQ-37) |

**Use cases (thin module):**

| UC | Name | Operations |
|---|---|---|
| UC1 | Store and delete documents | `StoreDocument`, `DeleteDocument`, `GetUploadPolicy`, `GetDocumentMetadata` |
| UC2 | Access documents | `IssueSignedUrl`, signed content download (local adapter), `GetPublicUrl`, public content download (logo/images) |
| UC3 | Extract and translate text | `ExtractText`, `TranslateText` |
| UC4 | Purge seeker documents | `PurgeSeekerDocuments` (reaction to #8) |

---

## §2 Ubiquitous language

| Term | Meaning | Source |
|---|---|---|
| **Document (File)** | An uploaded file (CV, certificate, company registration, logo) with an identity and a storage location. Identified by `DocumentId` (kernel). | DDD §14 "Document (File)" |
| **Upload Document** | Store a user's file. | DDD "Upload Document" |
| **Document Purpose** | Why the file is stored: `CV`, `SUPPLEMENTARY_DOCUMENT`, `COMPANY_DOCUMENT`, `COMPANY_LOGO`, `COMPANY_IMAGE`. Decides the upload policy and whether the file may be public. | this package (from US-09, US-18, US-34, TD §7.1) |
| **Public purpose** | `COMPANY_LOGO`, `COMPANY_IMAGE`: shown on public job and company pages, readable without a signed URL. | XR-18, G-XQ-10 |
| **Document Owner** | The seeker or employer the file belongs to: `OwnerRef(OwnerType {JOB_SEEKER, EMPLOYER}, UUID ownerId)` (value of `JobSeekerId` / `EmployerId`). IDs only. | TD §2 rule 1 |
| **Upload Policy** | Allowed content types, maximum size and (optional) maximum number of files per owner for a purpose. The single source for BC-04/05 (G-XQ-21). | US-09 AC1–2, US-18 AC2 |
| **Signed URL** | Short-lived link that lets a client read one private document's bytes. | TD §15 "signed URL" |
| **Public URL** | Stable, unsigned link to a public-purpose document; stops working when the document is deleted. | XR-18 |
| **Extract Text** | Get raw text from PDF / DOCX / TXT / scanned image (OCR). Generic operation. | DDD "Extract Text" |
| **Translate Text** | Machine-translate between Arabic and English. Generic operation. In Phase 1 the stub returns the source text marked as untranslated. | DDD "Translate Text", G-XQ-22 |
| **Language** | `AR`, `EN` (kernel). | TD §3 |

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 Job Seeker Profile | DLS upstream | Customer/Supplier (sync `DocumentStore`) | CV and supplementary document storage; signed URLs; upload policies |
| BC-04 Job Seeker Profile | DLS downstream | Conformist (event #8; publishes BC-04's #46 record) | `AccountDeletionRequested` → purge → `SeekerDataPurged(DLS)` |
| BC-05 Employer | DLS upstream | Customer/Supplier (sync `DocumentStore`) | Company documents, logo, images; upload policies (BC-05 `CompanyUploadPolicy` delegates, XR-33) |
| BC-09 CV & Job Posting Analysis | DLS upstream | Customer/Supplier (sync `TextExtractor`, `Translator`) | Raw text for parsing; translation for cross-language matching |
| BC-12 Job Discovery | DLS upstream | sync `DocumentStore.publicUrl` (logos, XR-18); `Translator` via CVA `QueryUnderstanding` (TD §4.3) | Company logo URL on listings; cross-language search |
| BC-13 Application Tracking | DLS upstream | sync `DocumentStore.signedUrl` | CV link in the application snapshot (Event Map §6) |
| S3 / MinIO (external) | DLS downstream | ACL (`BlobStorage` adapter) | Bytes, server-side encryption, presigned URLs |
| Apache Tika + Tesseract (library/external) | DLS downstream | ACL (`TextExtractionEngine` adapter) | Text, OCR |
| MT service (external, later) | DLS downstream | ACL (`MachineTranslationEngine` adapter) | Translations (BC03-Q02) |

---

## §4 Stories covered

| Story | Summary | Part owned here |
|---|---|---|
| US-09 *(partial)* | Upload my CV | Allowed formats, size limit, secure storage, replace support. Linking to profile and sending for parsing are BC-04 (`ResumeUploaded`) |
| US-18 *(partial)* | Upload supplementary documents | Store / delete, upload policy shown before upload. Rename and visibility are BC-04 |
| US-34 *(partial)* | Manage company documents | Store / view (signed URL) / replace / delete; logo/image limits and public URL. Visibility rules and officer access are BC-05 / BC-14 |

---

## §5 Aggregates (port contract, adapter, policy layer)

### 5.1 Ports

| Port | Side | Location | Implemented by |
|---|---|---|---|
| `DocumentStore` | public API | `contracts/api` | `application/DocumentStoreService` |
| `TextExtractor` | public API | `contracts/api` | `application/TextExtractionService` |
| `Translator` | public API | `contracts/api` | `application/TranslationService` |
| `BlobStorage` | outbound ACL | `domain/port` | `S3BlobStorage` (MinIO/S3, SSE on), `FileSystemBlobStorage` (dev/test; Foundations §7.3 "`LocalFileDocumentStore`") |
| `ContentTypeDetector` | outbound | `domain/port` | `TikaContentTypeDetector` (magic bytes, not file extension) |
| `TextExtractionEngine` | outbound ACL | `domain/port` | `TikaTesseractExtractionEngine` (OCR languages `ara+eng`) |
| `MachineTranslationEngine` | outbound ACL | `domain/port` | `PassThroughTranslationEngine` stub (Phase 1 default: returns the source text, `translated=false`; G-XQ-22, Foundations §7.3); `HttpMtEngine` later |
| `SignedUrlIssuer` | outbound | `domain/port` | `S3PresignedUrlIssuer`; `HmacSignedUrlIssuer` (local adapter + download endpoint) |
| `PublicUrlBuilder` | outbound | `domain/port` | `AppPublicUrlBuilder` (both adapters): `${jobsite.document-language.public-base-url}/api/v1/public-documents/{documentId}` |

```java
// domain/port
public interface BlobStorage {
    Result<StorageKey> put(StorageKey key, InputStream content, long sizeBytes, String contentType);
    Result<InputStream> get(StorageKey key);
    Result<Void> delete(StorageKey key);           // idempotent: missing key = ok
}
public interface TextExtractionEngine {
    Result<ExtractedText> extract(InputStream content, String contentType);
}
public interface MachineTranslationEngine {
    Result<EngineTranslation> translate(String text, Language source, Language target);
    // EngineTranslation(String text, boolean translated); the stub returns (text, false)
}
public interface SignedUrlIssuer {
    SignedUrl issue(StorageKey key, DocumentId id, Duration ttl, Instant now);
}
public interface PublicUrlBuilder {
    URI build(DocumentId id);
}
```

### 5.2 Local record: `StoredDocument` (root, table `document`)

| Field | Java type | Notes |
|---|---|---|
| `id` | `DocumentId(UUID value)` (kernel) | |
| `owner` | `OwnerRef(OwnerType type, UUID ownerId)` | |
| `purpose` | `DocumentPurpose` enum | |
| `originalFilename` | `String` (≤255, nullable after purge) | returned only to owner modules |
| `contentType` | `String` | detected, not client-declared |
| `sizeBytes` | `long` | |
| `sha256` | `String` (64 hex) | integrity; also used as public-content `ETag` |
| `storageKey` | `StorageKey(String value)` | `"{ownerType}/{ownerId}/{documentId}"` |
| `uploadedAt` | `Instant` | |
| `deletedAt` | `Instant` (nullable) | tombstone |

Derived: `boolean isPublic()` = purpose ∈ {`COMPANY_LOGO`, `COMPANY_IMAGE`}.

```mermaid
stateDiagram-v2
    [*] --> STORED: StoreDocument (blob put ok)
    STORED --> DELETED: DeleteDocument / PurgeSeekerDocuments
    DELETED --> [*]
```

### 5.3 Value objects

| VO | Fields | Rule |
|---|---|---|
| `UploadPolicy` | `DocumentPurpose purpose`, `Set<String> allowedContentTypes`, `Set<String> allowedExtensions` (display), `long maxSizeBytes`, `Integer maxFilesPerOwner` (nullable = no limit) | per purpose; values below (G-XQ-21) |
| `SignedUrl` | `URI url`, `Instant expiresAt` | TTL ≤ `maxSignedUrlTtl` (15 min) |
| `ExtractedText` | `String text`, `ExtractionMethod method {NATIVE, OCR}` | empty text with method OCR → `DOCUMENT_LANGUAGE_EXTRACTION_FAILED` |
| `TranslatedText` | `String text`, `Language textLanguage`, `Language requestedTarget`, `boolean translated` | `translated=false` ⇒ `text` = source text and `textLanguage` = source language |

**Upload policies — single source (G-XQ-21, XR-33).** Held as defaults in `UploadPolicyCatalog` and overridable by application properties `jobsite.document-language.upload-policies.<purpose>.*`. BC-04 and BC-05 read them through `uploadPolicy(purpose)` and keep no copies.

| Purpose | Allowed types | Max size | Max files per owner | Public |
|---|---|---|---|---|
| `CV` | PDF, DOCX, TXT (US-09 AC1) | 5 MB | – (BC-04 keeps one current CV) | no |
| `SUPPLEMENTARY_DOCUMENT` | PDF, JPEG, PNG | 5 MB | – | no |
| `COMPANY_DOCUMENT` | PDF, JPEG, PNG | 5 MB | – | no |
| `COMPANY_LOGO` | PNG, JPEG | 2 MB | – (BC-05 keeps one current logo) | yes |
| `COMPANY_IMAGE` | PNG, JPEG | 2 MB | 10 | yes |

`maxFilesPerOwner` is published here; the owner module that holds the collection (BC-05 company gallery) enforces it, because replace = store new + delete old and only the owner knows the collection (Appendix C-1).

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC03-01 | A document is stored only if its **detected** content type is allowed for its purpose. | `UploadPolicy.check` in `StoreDocumentHandler` | US-09 AC1, AC2; US-18 AC2 |
| INV-BC03-02 | A document is stored only if `sizeBytes ≤ maxSizeBytes` for its purpose (checked before and while streaming). | `UploadPolicy`, bounded stream | US-09 AC2; US-18 AC2 |
| INV-BC03-03 | The metadata row is written only after the blob put succeeds; a failed put leaves no row. Delete marks the row deleted and removes the blob. | `StoreDocumentHandler`, `DeleteDocumentHandler` | US-09 AC3, US-18 AC1, US-34 AC1 |
| INV-BC03-04 | A deleted document cannot be signed, served publicly, read or extracted (`DOCUMENT_LANGUAGE_NOT_FOUND`). | `StoredDocument.ensureReadable()` | US-18 AC1, US-34 AC1, NFR-33 |
| INV-BC03-05 | Bytes of **private** purposes (`CV`, `SUPPLEMENTARY_DOCUMENT`, `COMPANY_DOCUMENT`) are reachable only through a signed URL bound to one document with an expiry ≤ 15 minutes; there is no public bucket and no unsigned path for them. Bytes of **public** purposes (`COMPANY_LOGO`, `COMPANY_IMAGE`) are additionally served by `GET /api/v1/public-documents/{documentId}`; that endpoint returns 404 for any other purpose. | `SignedUrlIssuer`, `PublicDocumentController`, bucket policy (private) | US-34 AC2, US-18 AC3, DoD-6, XR-18 |
| INV-BC03-06 | Blobs are encrypted at rest (SSE) and transferred over TLS. | adapter configuration + startup check | US-09 AC3, DoD-6 |
| INV-BC03-07 | On `AccountDeletionRequested` (#8) every document with `owner = (JOB_SEEKER, jobSeekerId)` is deleted (blob removed, filename erased) before exactly one `SeekerDataPurged(context=DLS)` (BC-04 record) is published per event ID. | `PurgeSeekerDocumentsHandler` + inbox | US-16 AC3, TD §16.1 |
| INV-BC03-08 | Events and logs carry no file names, file content or extracted text. | event record, logging rules | NFR-39, TD §2 rule 7 |
| INV-BC03-09 | `Translator` never presents untranslated text as a translation: every result states `textLanguage` and `translated`. When no translation is available (Phase 1 stub, or engine down) it returns success with the source text, `textLanguage = source`, `translated = false` (Foundations §7.3). Only invalid input fails. | `TranslationService` | TD §2 rule 10, NFR-90, G-XQ-22 |
| INV-BC03-10 | `publicUrl` succeeds only for undeleted documents of a public purpose; the URL is stable (no expiry) and contains only the `DocumentId`. | `GetPublicUrlHandler` | XR-18, G-XQ-10 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `UploadPolicyCatalog` | Policy | `UploadPolicy forPurpose(DocumentPurpose p)` | values §5.3 (G-XQ-21) |
| `UploadPolicy.check` | Specification | `Result<Void> check(String detectedType, long sizeBytes)` | → `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT` / `DOCUMENT_LANGUAGE_FILE_TOO_LARGE` with `allowedTypes`, `maxSizeBytes` in error detail (US-09 AC2) |
| `StorageKeyFactory` | Factory | `StorageKey create(OwnerRef owner, DocumentId id)` | deterministic path; no filename in key |
| `SignedUrlPolicy` | Policy | `Duration effectiveTtl(Duration requested)` | `min(requested, 15 min)`, default 5 min |
| `PublicAccessPolicy` | Policy | `boolean mayBePublic(DocumentPurpose p)` | `COMPANY_LOGO`, `COMPANY_IMAGE` only (INV-BC03-05, -10) |
| `StoredDocumentFactory` | Factory | `StoredDocument create(DocumentId, OwnerRef, DocumentPurpose, String filename, String detectedType, long size, String sha256, StorageKey, Clock)` | |

---

## §8 Events

Envelope TD §2.1. Versioning: **additive-only** (Q-PROC-01).

### §8.1 Published

| Event | # | Trigger command | Payload (Java record) | aggregateType / aggregateId (partition) |
|---|---|---|---|---|
| `SeekerDataPurged` | 46 | `PurgeSeekerDocuments` (reaction to #8) | **BC-04 record** `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context = DLS, Instant purgedAt)` | `JobSeeker` / `jobSeekerId` (as defined by BC-04); `causationId` = #8 eventId |

DLS defines **no** copy of the record or of `PurgeContext` (XR-01, G-XQ-01). The `application` layer imports BC-04's `contracts.events` (already needed for #8); BC-03 `contracts` gain no dependency.

### §8.2 Consumed

| Event | # | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|---|
| `AccountDeletionRequested` | 8 | BC-04 JSP | `PurgeSeekerDocuments(jobSeekerId, eventId)` → `SeekerDataPurged(DLS)` | `eventId` in `document_language.inbox`; if no undeleted documents remain (e.g. STALLED re-publish with a new eventId), still publish the ack (safe, G-XQ-18) |

New events #48–#53 do not concern DLS.

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler |
|---|---|
| `AccountDeletionRequested` (#8) | `org.jobsite.documentlanguage.application.subscriber.AccountDeletionRequestedSubscriber` → `PurgeSeekerDocumentsHandler` |

### §9.2 APIs called

No other module. External systems only, through `BlobStorage`, `TextExtractionEngine`, `MachineTranslationEngine`.

### §9.3 Public API exposed (`org.jobsite.documentlanguage.contracts.api`)

Uses kernel `DocumentId`, `Language` and `org.jobsite.buildingblocks.domain.Result` (R3 as amended, G-XQ-02).

```java
public interface DocumentStore {
    Result<StoredDocumentView> store(StoreDocumentRequest request);
    Optional<StoredDocumentView> find(DocumentId id);                 // empty if deleted
    Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl);     // caller has already authorized the reader
    Result<URI> publicUrl(DocumentId id);                             // COMPANY_LOGO / COMPANY_IMAGE only (XR-18)
    Result<Void> delete(DocumentId id);                               // idempotent
    UploadPolicyView uploadPolicy(DocumentPurpose purpose);           // single source (G-XQ-21)
}

public interface TextExtractor {
    Result<ExtractedTextView> extract(DocumentId id);
}

public interface Translator {
    Result<TranslatedTextView> translate(String text, Language source, Language target);
}

// DTO records
public record StoreDocumentRequest(OwnerType ownerType, UUID ownerId, DocumentPurpose purpose,
                                   String originalFilename, String declaredContentType,
                                   long sizeBytes, InputStream content) {}
public record StoredDocumentView(DocumentId documentId, OwnerType ownerType, UUID ownerId, DocumentPurpose purpose,
                                 String originalFilename, String contentType, long sizeBytes, Instant uploadedAt) {}
public record SignedUrlView(URI url, Instant expiresAt) {}
public record UploadPolicyView(DocumentPurpose purpose, List<String> allowedContentTypes,
                               List<String> allowedExtensions, long maxSizeBytes,
                               Integer maxFilesPerOwner /* null = no limit */, boolean publicReadable) {}
public record ExtractedTextView(DocumentId documentId, String text, ExtractionMethod method) {}
public record TranslatedTextView(String text, Language textLanguage, Language requestedTarget, boolean translated) {}
public enum OwnerType { JOB_SEEKER, EMPLOYER }
public enum DocumentPurpose { CV, SUPPLEMENTARY_DOCUMENT, COMPANY_DOCUMENT, COMPANY_LOGO, COMPANY_IMAGE }
public enum ExtractionMethod { NATIVE, OCR }
```

`publicUrl` errors: `DOCUMENT_LANGUAGE_NOT_FOUND` (unknown or deleted), `DOCUMENT_LANGUAGE_NOT_PUBLIC` (private purpose, `ErrorKind.FORBIDDEN`).
Replace (US-09 AC4, US-34 AC1) = owner module calls `store` for the new file, then `delete` for the old `DocumentId` after its own aggregate is updated. A public URL of a replaced logo stops working when the old document is deleted; BC-12 re-reads the URL via its logo port.
Consumers whose ports lack a `DocumentPurpose` add it (XR-38, BC-04/05 adapters).

---

## §10 Commands and queries

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `StoreDocument` | `StoreDocumentRequest` | `Result<StoredDocumentView>` | `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT`, `DOCUMENT_LANGUAGE_FILE_TOO_LARGE`, `DOCUMENT_LANGUAGE_EMPTY_FILE`, `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` | – | internal (BC-04, BC-05) |
| `DeleteDocument` | `DocumentId` | `Result<Void>` | `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` | – | internal |
| `IssueSignedUrl` | `(DocumentId, Duration ttl)` | `Result<SignedUrlView>` | `DOCUMENT_LANGUAGE_NOT_FOUND` | – | internal |
| Query `GetPublicUrl` | `DocumentId` | `Result<URI>` | `DOCUMENT_LANGUAGE_NOT_FOUND`, `DOCUMENT_LANGUAGE_NOT_PUBLIC` | – | internal (BC-12, BC-05) |
| `ExtractText` | `DocumentId` | `Result<ExtractedTextView>` | `DOCUMENT_LANGUAGE_NOT_FOUND`, `DOCUMENT_LANGUAGE_EXTRACTION_FAILED`, `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT`, `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` (blob read failed; P3-BC03-MUT-T2) | – | internal (BC-09) |
| `TranslateText` | `(String text ≤ 20,000 chars, Language source, Language target)` | `Result<TranslatedTextView>` (stub: source text, `translated=false`) | `DOCUMENT_LANGUAGE_TEXT_TOO_LONG`, `DOCUMENT_LANGUAGE_SAME_LANGUAGE` | – | internal (BC-09, BC-12) |
| `PurgeSeekerDocuments` | `PurgeSeekerDocumentsCommand(JobSeekerId jobSeekerId, UUID causationEventId)` | `Result<Integer>` (count) | `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` (retry) | `SeekerDataPurged` #46 | internal (subscriber) |
| Query `GetUploadPolicy` | `DocumentPurpose` | `UploadPolicyView` | – | – | any (incl. GUEST via REST) |
| Query `GetDocumentMetadata` | `DocumentId` | `Optional<StoredDocumentView>` | – | – | internal |
| Query `ReadSignedContent` | `String token` | `Result<StreamedContent>` | `DOCUMENT_LANGUAGE_SIGNED_URL_INVALID`, `DOCUMENT_LANGUAGE_SIGNED_URL_EXPIRED`, `DOCUMENT_LANGUAGE_NOT_FOUND` | – | holder of token (local adapter only) |
| Query `ReadPublicContent` | `DocumentId` | `Result<StreamedContent>` | `DOCUMENT_LANGUAGE_NOT_FOUND` (also for private purposes, no oracle) | – | any (GUEST) |

`DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE` is retired: it is no longer returned (INV-BC03-09).

---

## §11 Persistence

Schema `document_language`.

| Table | Columns (SQL types) | PK | Unique / indexes |
|---|---|---|---|
| `document` | `document_id uuid`, `owner_type varchar(16) not null`, `owner_id uuid not null`, `purpose varchar(32) not null`, `original_filename varchar(255) null`, `content_type varchar(100) not null`, `size_bytes bigint not null`, `sha256 char(64) not null`, `storage_key varchar(512) not null`, `uploaded_at timestamptz not null`, `deleted_at timestamptz null` | `document_id` | `ux_document_storage_key (storage_key)`; `ix_document_owner (owner_type, owner_id) where deleted_at is null`; `ix_document_owner_purpose (owner_type, owner_id, purpose) where deleted_at is null` (lets owners count files) |
| `outbox`, `inbox` | created by `db/kernel/V0_1__outbox_inbox.sql` (Foundations §7.4) | | |

**Flyway outline**
- `V1__document_language_init.sql` — `document`, indexes (outbox/inbox from `db/kernel`).

Blob storage (not SQL): bucket `jobsite-documents`, private (also for public purposes: they are streamed by the application), SSE enabled, versioning off (so delete is final for purge).

---

## §12 REST endpoints

Uploads go through owner modules (BC-04 `POST /api/v1/job-seekers/me/resume`, BC-05 company documents). DLS exposes only:

| Method | Path | Role | Request | Response | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| GET | `/api/v1/document-upload-policies` | any (GUEST) | – | `List<UploadPolicyResponse(purpose, allowedContentTypes, allowedExtensions, maxSizeBytes, maxFilesPerOwner)>` | 200 | – |
| GET | `/api/v1/document-upload-policies/{purpose}` | any | – | `UploadPolicyResponse` | 200 | 404 `DOCUMENT_LANGUAGE_UNKNOWN_PURPOSE` |
| GET | `/api/v1/document-contents/{token}` *(local `HmacSignedUrlIssuer` only; S3 presigned URLs bypass the app)* | token holder | – | file bytes, `Content-Type`, `Content-Disposition: attachment` | 200 | 403 `DOCUMENT_LANGUAGE_SIGNED_URL_INVALID`; 410 `DOCUMENT_LANGUAGE_SIGNED_URL_EXPIRED`; 404 `DOCUMENT_LANGUAGE_NOT_FOUND` |
| GET | `/api/v1/public-documents/{documentId}` (`@PublicEndpoint`) | any (GUEST) | – | image bytes, `Content-Type`, `Content-Disposition: inline`, `Cache-Control: public, max-age=86400`, `ETag` = sha256 | 200 / 304 | 404 `DOCUMENT_LANGUAGE_NOT_FOUND` (unknown, deleted, or private purpose) |

Owner modules map DLS error codes to their own responses (e.g. 415 for `UNSUPPORTED_FORMAT`, 413 for `FILE_TOO_LARGE`) and keep the `code` unchanged in problem+json.

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then | Trace |
|---|---|---|---|---|
| T-BC03-U01 | CV policy | check `application/pdf`, 1 MB | ok | INV-01 |
| T-BC03-U02 | CV policy | check DOCX and `text/plain` | ok | INV-01 |
| T-BC03-U03 | CV policy | check `image/png` | `UNSUPPORTED_FORMAT`, detail lists PDF, DOCX, TXT | INV-01 |
| T-BC03-U04 | CV policy max 5 MB | check 5 MB + 1 byte | `FILE_TOO_LARGE`, detail `maxSizeBytes` | INV-02 |
| T-BC03-U05 | stored document | mark deleted, then `ensureReadable` | `NOT_FOUND` | INV-04 |
| T-BC03-U06 | `SignedUrlPolicy` | request 1 h | 15 min; request null → 5 min | INV-05 |
| T-BC03-U07 | `StorageKeyFactory` | create | key contains no filename | INV-08 |
| T-BC03-U08 | `HmacSignedUrlIssuer` | verify token after expiry / with altered documentId | expired / invalid | INV-05 |
| T-BC03-U09 | `UploadPolicyCatalog` | each purpose | values exactly as §5.3 (company documents 5 MB; logo 2 MB; images 2 MB, `maxFilesPerOwner=10`; others null) | AC-12 |
| T-BC03-U10 | `PublicAccessPolicy` | each purpose | true only for `COMPANY_LOGO`, `COMPANY_IMAGE` | INV-05, INV-10 |
| T-BC03-U11 | company image policy | check PNG 2 MB + 1 byte | `FILE_TOO_LARGE` | AC-12 |

### §13.2 Application

Doubles: `InMemoryBlobStorage` (can be set to fail), `StubContentTypeDetector`, `StubExtractionEngine`, `PassThroughTranslationEngine`, in-memory repository, `RecordingOutbox`, fixed `Clock`.

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC03-A01 | `store` CV PDF | blob put once; metadata row; returns `DocumentId` | AC-01 |
| T-BC03-A02 | `store` file named `cv.pdf` whose bytes are PNG | `UNSUPPORTED_FORMAT` (detected type wins); no blob, no row | AC-02 |
| T-BC03-A03 | `store` 6 MB CV | `FILE_TOO_LARGE`; streaming stops at limit; no blob | AC-02 |
| T-BC03-A04 | blob put fails | `STORAGE_UNAVAILABLE`; no row | AC-03 |
| T-BC03-A05 | `delete` then `signedUrl` / `publicUrl` / `extract` | `NOT_FOUND` all; blob removed | AC-05, AC-11 |
| T-BC03-A06 | replace: `store` new, `delete` old | new readable, old not | AC-04 |
| T-BC03-A07 | `uploadPolicy(SUPPLEMENTARY_DOCUMENT)` | types + max size + `maxFilesPerOwner=null` | AC-06 |
| T-BC03-A08 | `extract` text PDF | `NATIVE` text; scanned image PDF → `OCR` text | AC-08 |
| T-BC03-A09 | `extract` on engine failure / empty OCR | `EXTRACTION_FAILED` | AC-08 |
| T-BC03-A10 | `translate("مطور برمجيات", AR, EN)` with stub engine | success: `text` = source, `textLanguage=AR`, `requestedTarget=EN`, `translated=false` | AC-09 |
| T-BC03-A11 | `translate(text, AR, AR)`; text 20,001 chars | `SAME_LANGUAGE`; `TEXT_TOO_LONG` | AC-09 |
| T-BC03-A12 | `PurgeSeekerDocuments(JobSeekerId(s))` with 3 seeker docs + 1 employer doc | 3 blobs deleted, filenames null, deletedAt set; employer doc untouched; outbox one BC-04 `SeekerDataPurged(JobSeekerId(s), DLS, now)` with `aggregateType=JobSeeker`, `causationId` = #8 eventId | AC-07 |
| T-BC03-A13 | purge when blob delete fails | no ack; inbox not marked processed (retry) | AC-07 |
| T-BC03-A14 | capture logs during A01–A12, A15 | no filenames or extracted text in log output | AC-10 |
| T-BC03-A15 | `store` COMPANY_LOGO, then `publicUrl(id)` | `https://<base>/api/v1/public-documents/{id}` (no token, no filename) | AC-11 |
| T-BC03-A16 | `publicUrl` for a CV / COMPANY_DOCUMENT | `NOT_PUBLIC`, no URL | AC-11 |
| T-BC03-A17 | `translate` with an engine double that returns `(text', true)` | `translated=true`, `textLanguage=EN` | AC-09 |

### §13.3 Integration (Testcontainers PostgreSQL + MinIO)

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC03-I01 | Flyway V1 (with `db/kernel`) | schema `document_language` with `document`, `outbox`, `inbox`; no cross-schema FK | §11 |
| T-BC03-I02 | `store` on MinIO container | object exists with SSE header; row present | AC-01, AC-03 |
| T-BC03-I03 | `signedUrl` → HTTP GET before and after expiry | 200 then 403/expired | AC-05 |
| T-BC03-I04 | Direct anonymous GET of object path in the bucket | 403 (private bucket) | AC-05 |
| T-BC03-I05 | Deliver #8 twice with same eventId | one purge, one `SeekerDataPurged` outbox row, committed with row updates | AC-07 |
| T-BC03-I06 | Tika + Tesseract on fixture CVs (EN PDF, AR DOCX, scanned AR image) | non-empty text, Arabic preserved | AC-08 |
| T-BC03-I07 | MockMvc `GET /document-upload-policies/CV` and `/COMPANY_IMAGE` as guest | 200 with PDF/DOCX/TXT, 5 MB; PNG/JPEG, 2 MB, `maxFilesPerOwner=10` | AC-06, AC-12 |
| T-BC03-I08 | MockMvc guest `GET /public-documents/{logoId}`; again with `If-None-Match`; `GET /public-documents/{cvId}`; after deleting the logo | 200 image + cache headers; 304; 404; 404 | AC-11, AC-13 |

---

## §14 Acceptance

### §14.1 Worked slice — `AccountDeletionRequested` (#8) → `PurgeSeekerDocuments` → `SeekerDataPurged` (#46)

DLS has no user-facing command that emits an event; the slice starts at the inbox subscriber instead of a REST endpoint.

1. **Entry.** Outbox relay delivers envelope `AccountDeletionRequested{jobSeekerId, requestedAt}` → `AccountDeletionRequestedSubscriber.on(envelope)`.
2. **Inbox.** `inbox.tryRegister(eventId)` in the handler transaction; duplicate → return.
3. **Handler.** `PurgeSeekerDocumentsHandler.handle(new PurgeSeekerDocumentsCommand(jobSeekerId, eventId))` (one transaction, K-41):
   - `documents = repository.findAllByOwner(OwnerRef(JOB_SEEKER, jobSeekerId.value()))`: all documents of the owner, including ones soft-deleted earlier (P3-BC03-B2-impl).
   - For each **undeleted** document: `blobStorage.delete(doc.storageKey())`. Any failure → `Result.failure(STORAGE_UNAVAILABLE)` → the transaction rolls back and the event is retried. Blobs of documents deleted earlier are already gone.
4. **Aggregate.** `doc.markPurged(clock)` on every row that is still undeleted or still has a file name → `deletedAt = now` (kept if already set), `originalFilename = null`. File names are erased on every row (INV-BC03-07, P3-BC03-S1).
5. **Repository.** `repository.saveAll(documents)`.
6. **Outbox.** `EventPublisher.publish(new SeekerDataPurged(jobSeekerId, PurgeContext.DLS, now))` (BC-04 record; envelope `aggregateType "JobSeeker"`, `aggregateId = jobSeekerId`, `causationId = eventId`) — same transaction as steps 2–5.
7. Relay delivers to BC-04 `AccountDeletion` process manager.
Tests: T-BC03-A12, A13, I05.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC03-01 | A CV in PDF, DOCX or TXT within the size limit is stored and returns a `DocumentId`. | US-09 AC1 |
| AC-BC03-02 | A file with an unsupported detected type or over the size limit is rejected with `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT` / `DOCUMENT_LANGUAGE_FILE_TOO_LARGE`, and the error detail lists the allowed types and the maximum size. | US-09 AC2 |
| AC-BC03-03 | Stored files are encrypted at rest in a private bucket, and no metadata row exists unless the blob was stored. | US-09 AC3 (storage part), DoD-6 |
| AC-BC03-04 | An owner module can replace a document (store new, delete old); afterwards only the new document is readable. | US-09 AC4, US-34 AC1 |
| AC-BC03-05 | Bytes of private documents are readable only through a signed URL that expires within 15 minutes; deleted documents cannot be signed or read. | US-18 AC1, US-34 AC1, AC2 (mechanism), DoD-6 |
| AC-BC03-06 | The upload policy (allowed types, size limit, max files per owner) per purpose is available to any client before upload. | US-18 AC2 |
| AC-BC03-07 | On `AccountDeletionRequested` (#8) all of the seeker's documents are deleted and exactly one `SeekerDataPurged(context=DLS)` (#46, BC-04 record, typed `JobSeekerId`) is published per event ID; documents of other owners are untouched. | US-16 AC3, TD §16.1 |
| AC-BC03-08 | `TextExtractor` returns raw text for PDF, DOCX and TXT, uses OCR for scanned images, and returns `DOCUMENT_LANGUAGE_EXTRACTION_FAILED` when no text can be obtained. | FR-05 (for US-10, BC-09) |
| AC-BC03-09 | `Translator` returns either a real translation (`translated=true`, `textLanguage` = target) or, when no engine is available (Phase 1 stub), the source text with `textLanguage` = source and `translated=false`; it never labels untranslated text as translated. | NFR-90, TD §2 rule 10, G-XQ-22 |
| AC-BC03-10 | No event, log line or error message contains file names, file content or extracted text. | NFR-39 |
| AC-BC03-11 | `DocumentStore.publicUrl` returns a stable URL for an undeleted `COMPANY_LOGO` / `COMPANY_IMAGE` and fails with `DOCUMENT_LANGUAGE_NOT_PUBLIC` for any other purpose and `DOCUMENT_LANGUAGE_NOT_FOUND` for deleted documents. | XR-18, G-XQ-10 (for BC-12 listings) |
| AC-BC03-12 | `uploadPolicy` returns exactly: CV 5 MB PDF/DOCX/TXT; supplementary 5 MB PDF/JPEG/PNG; company documents 5 MB PDF/JPEG/PNG; logo 2 MB PNG/JPEG; images 2 MB PNG/JPEG with max 10 per owner. | G-XQ-21, XR-33 |
| AC-BC03-13 | A guest can load a public company logo/image through `/api/v1/public-documents/{id}` with cache headers; the same path returns 404 for private or deleted documents. | XR-18, US-34 AC2 (private stays private) |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC03-Q01 | File size limits and allowed types for supplementary, company documents, logos and images (only CV formats are given, US-09 AC1). | DEFAULTABLE | Table in §5.3 (CV 5 MB PDF/DOCX/TXT; supplementary 5 MB PDF/JPEG/PNG; company documents 10 MB PDF/JPEG/PNG; logo 2 MB PNG/JPEG; images 5 MB PNG/JPEG), held in config so BC-14 settings can override later. | US-09, US-18, US-34; BC-04, BC-05 | **Resolution: G-XQ-21** — single source `uploadPolicy`; company documents 5 MB, images 2 MB, max 10 images. Closed. |
| BC03-Q02 | Which machine-translation service is available in Phase 1? | DEFAULTABLE | Stub engine returning `DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE`; callers (CVA `QueryUnderstanding`, JD) must degrade to same-language behavior. Real MT adapter added behind the same port. | US-21 (BC-09, BC-12) | **Resolution: G-XQ-22** — stub returns the source text tagged with its language (`translated=false`), per Foundations §7.3; real MT later behind the same port. Closed. |
| BC03-Q03 | OCR engine and languages. | DEFAULTABLE | Apache Tika for PDF/DOCX/TXT, Tesseract with `ara+eng` for images and image-only PDFs, in-process. | US-10 (BC-09) | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC03-Q04 | Malware scanning of uploads (mentioned in DDD §5 build notes, not in stories). | DEFAULTABLE | No AV scan in Phase 1; content-type detection by magic bytes only. A `MalwareScanner` port can be added later without changing the contract. | security review | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC03-Q05 | Runtime blob storage. | DEFAULTABLE | MinIO (S3 API) with SSE and a private bucket; filesystem adapter for dev/test. | ops, §11 | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC03-Q06 | Who authorizes a reader before a signed URL is issued (US-18 AC3, US-34 AC2–3)? | DEFAULTABLE | Owner modules (BC-04, BC-05; BC-14 for the Verification Officer via BC-05) check their own visibility rules and only then call `DocumentStore.signedUrl`. DLS has no user-level access rules. | BC-04, BC-05, BC-14 | **Resolution: G.4 (accepted en bloc)**; BC-14 reads officer document URLs through BC-05 `EmployerVerificationReader.documentUrl` (XR-16). Closed. |

No question remains open for BC-03.

---

## Appendix B — Traceability

| Story AC | Covered by | Note |
|---|---|---|
| US-09 AC1 | AC-BC03-01, AC-BC03-12 | upload endpoint in BC-04 |
| US-09 AC2 | AC-BC03-02 | message text rendered by client from error detail |
| US-09 AC3 | AC-BC03-03 | "linked to my profile" and "sent for AI parsing" (`ResumeUploaded` #3): gap: BC-04 |
| US-09 AC4 | AC-BC03-04 | `currentResume` replacement: BC-04 |
| US-18 AC1 | AC-BC03-01 (store), AC-BC03-05 (delete makes unreadable) | rename = display name in BC-04 `SupplementaryDocument`: gap: BC-04 |
| US-18 AC2 | AC-BC03-06, AC-BC03-12 | |
| US-18 AC3 | AC-BC03-05 (mechanism) | visibility rule: gap: BC-04 (BC03-Q06) |
| US-34 AC1 | AC-BC03-01, AC-BC03-04, AC-BC03-05, AC-BC03-12 | "view" = signed URL; image count enforced by BC-05 with `maxFilesPerOwner` |
| US-34 AC2 | AC-BC03-05 (mechanism), AC-BC03-13 | "never to job seekers": gap: BC-05 (INV 4 of TD §7.1); only logo/images are public |
| US-34 AC3 | AC-BC03-05 (mechanism) | officer access during manual verification: gap: BC-05 / BC-14 |

Additional (design) ACs: AC-BC03-07 (TD §16.1), AC-BC03-08 (FR-05 / US-10), AC-BC03-09 (NFR-90, G-XQ-22), AC-BC03-10 (NFR-39), AC-BC03-11, AC-BC03-13 (XR-18 / BC-12 company logo on listings, US-04 homepage), AC-BC03-12 (G-XQ-21).

---

## Appendix C — Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `maxFilesPerOwner` (10 company images) is published by BC-03 but enforced by BC-05 in its gallery aggregate (BC-03 cannot enforce it because replace = store new + delete old). BC-05's `CompanyUploadPolicy` must read the value from `uploadPolicy(COMPANY_IMAGE)` and keep no own constants. | BC-05 reviser |
| C-2 | Naming differences with Foundations §7.3 (no behaviour difference): Foundations calls the local adapter `LocalFileDocumentStore` and the signed path `/api/v1/documents/{id}/content`; this package uses `FileSystemBlobStorage` + `HmacSignedUrlIssuer` and `/api/v1/document-contents/{token}`. Suggest Foundations adopts the package names (provider is source of truth). | Architect (Foundations §7.3) |
| C-3 | `Translator` no longer fails when MT is unavailable; callers (BC-09 `QueryUnderstanding`, BC-12) should branch on `translated=false` instead of on `DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE` (code retired). | FYI 09, 12 |
| C-4 | DLS publishes BC-04's `SeekerDataPurged` with `aggregateType "JobSeeker"` from its own outbox (same as IAM, CVA, MR, JD, ACT, APP). R16 wording should say "defined once" rather than "published by one module". | Architect (Foundations R16) |
