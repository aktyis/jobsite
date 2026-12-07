package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.jobsite.documentlanguage.acceptance.support.Codes.STORAGE_UNAVAILABLE;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.application.DocumentLanguageApplicationModule;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Phase 3 step 3.8 mutation-kill tests (build/reviews/BC-03.mutation.md T1, T2). The shared fakes
 * are locked, so the throwing / failing blob store and the recording extraction engine are private
 * doubles here. They wrap the harness fakes and the module is re-wired over them with the same
 * {@code DocumentLanguageApplicationModule.handlers(...)} seam (Foundations §5.6 / §10.3).
 */
@Tag("BC-03")
class DocumentLanguageMutationTest {

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();
  private final SwitchableBlobStorage blobs = new SwitchableBlobStorage(dls.blobs);
  private final RecordingExtractionEngine engine = new RecordingExtractionEngine(dls.extraction);

  private final DocumentLanguageDependencies deps =
      new DocumentLanguageDependencies(
          dls.documents,
          blobs,
          dls.detector,
          engine,
          dls.translation,
          dls.signer,
          dls.publicUrls,
          dls.deps.uploadPolicies(),
          dls.clock,
          dls.ids,
          dls.events);

  private final InMemoryBus bus = InMemoryBus.of(DocumentLanguageApplicationModule.handlers(deps));
  private final DocumentStore store = DocumentLanguageApplicationModule.documentStore(bus, bus);
  private final TextExtractor extractor = DocumentLanguageApplicationModule.textExtractor(bus);

  @Test
  @DisplayName(
      "T1 T-BC03-A04 AC-BC03-03 INV-BC03-03 a blob put that THROWS yields STORAGE_UNAVAILABLE (kind UNAVAILABLE), no row, no exception")
  void putThrows() {
    blobs.mode = Mode.THROW_ON_PUT;

    Result<StoredDocumentView>[] holder = newHolder();
    assertThatCode(
            () ->
                holder[0] =
                    store.store(
                        DocumentLanguageHarness.request(
                            OwnerType.JOB_SEEKER,
                            SEEKER,
                            DocumentPurpose.CV,
                            "cv.pdf",
                            Fixtures.pdf("cv"))))
        .doesNotThrowAnyException();

    assertFailure(holder[0], STORAGE_UNAVAILABLE, ErrorKind.UNAVAILABLE);
    assertThat(blobs.putAttempts.get()).isEqualTo(1);
    assertThat(dls.documents.size()).isZero();
    assertThat(dls.blobs.size()).isZero();
  }

  @Test
  @DisplayName(
      "T2 P3-BC03-MUT-T2 AC-BC03-08 a failed blob read yields STORAGE_UNAVAILABLE (kind UNAVAILABLE) and never invokes the engine")
  void getFails() {
    DocumentId id = givenSeekerCv();
    blobs.mode = Mode.FAIL_ON_GET;

    assertFailure(extractor.extract(id), STORAGE_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(blobs.getAttempts.get()).isEqualTo(1);
    assertThat(engine.calls.get()).isZero();
  }

  @Test
  @DisplayName(
      "T2 P3-BC03-MUT-T2 AC-BC03-08 a blob read that THROWS yields STORAGE_UNAVAILABLE (kind UNAVAILABLE) and never invokes the engine")
  void getThrows() {
    DocumentId id = givenSeekerCv();
    blobs.mode = Mode.THROW_ON_GET;

    assertFailure(extractor.extract(id), STORAGE_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(blobs.getAttempts.get()).isEqualTo(1);
    assertThat(engine.calls.get()).isZero();
  }

  @Test
  @DisplayName("T2 control: with a working blob store the same wiring reaches the engine once")
  void controlEngineReached() {
    DocumentId id = givenSeekerCv();

    assertSuccess(extractor.extract(id));

    assertThat(engine.calls.get()).isEqualTo(1);
  }

  // ------------------------------------------------------------------ helpers

  private DocumentId givenSeekerCv() {
    Result<StoredDocumentView> r =
        store.store(
            DocumentLanguageHarness.request(
                OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "cv.pdf", Fixtures.pdf("cv")));
    return assertSuccess(r).documentId();
  }

  @SuppressWarnings("unchecked")
  private static Result<StoredDocumentView>[] newHolder() {
    return (Result<StoredDocumentView>[]) new Result<?>[1];
  }

  private enum Mode {
    NORMAL,
    THROW_ON_PUT,
    FAIL_ON_GET,
    THROW_ON_GET
  }

  /** Delegates to the shared in-memory store unless switched into a failure mode. */
  private static final class SwitchableBlobStorage implements BlobStorage {

    private final BlobStorage delegate;
    private final AtomicInteger putAttempts = new AtomicInteger();
    private final AtomicInteger getAttempts = new AtomicInteger();
    private volatile Mode mode = Mode.NORMAL;

    private SwitchableBlobStorage(BlobStorage delegate) {
      this.delegate = delegate;
    }

    @Override
    public Result<StorageKey> put(
        StorageKey key, InputStream content, long sizeBytes, String contentType) {
      putAttempts.incrementAndGet();
      if (mode == Mode.THROW_ON_PUT) {
        throw new IllegalStateException("S3 SDK exception on put (test)");
      }
      return delegate.put(key, content, sizeBytes, contentType);
    }

    @Override
    public Result<InputStream> get(StorageKey key) {
      getAttempts.incrementAndGet();
      if (mode == Mode.FAIL_ON_GET) {
        return Result.failure(Error.unavailable("TEST_BLOB_STORE_DOWN", "blob store down (test)"));
      }
      if (mode == Mode.THROW_ON_GET) {
        throw new IllegalStateException("S3 SDK exception on get (test)");
      }
      return delegate.get(key);
    }

    @Override
    public Result<Void> delete(StorageKey key) {
      return delegate.delete(key);
    }
  }

  /** Counts invocations, then delegates to the scripted stub engine. */
  private static final class RecordingExtractionEngine implements TextExtractionEngine {

    private final TextExtractionEngine delegate;
    private final AtomicInteger calls = new AtomicInteger();

    private RecordingExtractionEngine(TextExtractionEngine delegate) {
      this.delegate = delegate;
    }

    @Override
    public Result<ExtractedText> extract(InputStream content, String contentType) {
      calls.incrementAndGet();
      return delegate.extract(content, contentType);
    }
  }
}
