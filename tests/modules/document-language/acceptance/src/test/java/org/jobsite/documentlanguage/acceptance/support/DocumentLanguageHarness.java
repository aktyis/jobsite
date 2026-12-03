package org.jobsite.documentlanguage.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.documentlanguage.application.DocumentLanguageApplicationModule;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.jobsite.documentlanguage.contracts.api.Translator;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;

/**
 * BC-03 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * DocumentLanguageApplicationModule.handlers(new DocumentLanguageDependencies(...))} on an {@link
 * InMemoryBus}, ports and repository replaced by the fakes of this package. Callers use the public
 * API ({@link DocumentStore}, {@link TextExtractor}, {@link Translator}) built over the same bus
 * (K-47 provider rule, plan rule 3); #8 is delivered through the subscriber name like an inbox row.
 */
public final class DocumentLanguageHarness {

  public static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  public static final ModuleId MODULE = new ModuleId("document-language");
  public static final String PURGE_SUBSCRIBER =
      "document-language.AccountDeletionRequestedSubscriber";

  public static final UUID SEEKER = UUID.fromString("00000000-0000-4000-a000-000000005e01");
  public static final UUID OTHER_SEEKER = UUID.fromString("00000000-0000-4000-a000-000000005e02");
  public static final UUID EMPLOYER = UUID.fromString("00000000-0000-4000-a000-00000000e001");

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryStoredDocumentRepository documents = new InMemoryStoredDocumentRepository();
  public final InMemoryBlobStorage blobs = new InMemoryBlobStorage();
  public final MagicBytesContentTypeDetector detector = new MagicBytesContentTypeDetector();
  public final StubExtractionEngine extraction = new StubExtractionEngine();
  public final ScriptedTranslationEngine translation = new ScriptedTranslationEngine();
  public final FakeSignedUrlIssuer signer = new FakeSignedUrlIssuer();
  public final FakePublicUrlBuilder publicUrls = new FakePublicUrlBuilder();

  public final DocumentLanguageDependencies deps =
      new DocumentLanguageDependencies(
          documents,
          blobs,
          detector,
          extraction,
          translation,
          signer,
          publicUrls,
          UploadPolicyCatalog.defaults(),
          clock,
          ids,
          events);

  public final InMemoryBus bus = InMemoryBus.of(DocumentLanguageApplicationModule.handlers(deps));
  public final DocumentStore store = DocumentLanguageApplicationModule.documentStore(bus, bus);
  public final TextExtractor extractor = DocumentLanguageApplicationModule.textExtractor(bus);
  public final Translator translator = DocumentLanguageApplicationModule.translator(bus);

  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  // ------------------------------------------------------------------ store

  public static StoreDocumentRequest request(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    return new StoreDocumentRequest(
        ownerType,
        ownerId,
        purpose,
        filename,
        "application/octet-stream",
        bytes.length,
        new ByteArrayInputStream(bytes));
  }

  public static StoreDocumentRequest request(
      OwnerType ownerType,
      UUID ownerId,
      DocumentPurpose purpose,
      String filename,
      long declaredSize,
      InputStream content) {
    return new StoreDocumentRequest(
        ownerType, ownerId, purpose, filename, "application/pdf", declaredSize, content);
  }

  public Result<StoredDocumentView> store(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    return store.store(request(ownerType, ownerId, purpose, filename, bytes));
  }

  /** Stores and asserts success (seed step). */
  public DocumentId givenStored(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    Result<StoredDocumentView> r = store(ownerType, ownerId, purpose, filename, bytes);
    assertThat(r.isSuccess())
        .as("seed: store %s -> %s", purpose, ResultAssertions.describe(r))
        .isTrue();
    return r.value().documentId();
  }

  public DocumentId givenSeekerCv(String filename, byte[] bytes) {
    return givenStored(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, filename, bytes);
  }

  public DocumentId givenLogo(String filename, byte[] bytes) {
    return givenStored(OwnerType.EMPLOYER, EMPLOYER, DocumentPurpose.COMPANY_LOGO, filename, bytes);
  }

  /** The stored aggregate (fake read-back, Foundations §10.3). */
  public StoredDocument row(DocumentId id) {
    return documents.findById(id).orElseThrow(() -> new AssertionError("no row for " + id));
  }

  // ------------------------------------------------------------------ #8

  public EventEnvelope<AccountDeletionRequested> accountDeletionRequested(UUID jobSeekerId) {
    return envelopes.envelope(
        new AccountDeletionRequested(new JobSeekerId(jobSeekerId), clock.instant()));
  }

  /** Runs the DLS subscriber with the envelope, like one inbox row (InMemoryBus EVENT frame). */
  public Result<Void> deliver(EventEnvelope<AccountDeletionRequested> envelope) {
    return bus.deliver(PURGE_SUBSCRIBER, envelope);
  }
}
