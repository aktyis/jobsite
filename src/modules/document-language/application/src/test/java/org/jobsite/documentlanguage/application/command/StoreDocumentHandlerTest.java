package org.jobsite.documentlanguage.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class StoreDocumentHandlerTest {

  private static final UUID SEEKER = UUID.fromString("00000000-0000-4000-a000-000000005e01");
  private static final byte[] PDF = "%PDF-1.4 cv".getBytes(StandardCharsets.US_ASCII);

  private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC);
  private final Fakes.Repo repo = new Fakes.Repo();
  private final Fakes.Blobs blobs = new Fakes.Blobs();
  private final StoreDocumentHandler handler =
      new StoreDocumentHandler(
          repo, blobs, new Fakes.Detector(), UploadPolicyCatalog.defaults(), clock, Fakes.ids());

  private static StoreDocument command(InputStream content, long size) {
    return new StoreDocument(
        new StoreDocumentRequest(
            OwnerType.JOB_SEEKER,
            SEEKER,
            DocumentPurpose.CV,
            "cv.pdf",
            "application/pdf",
            size,
            content));
  }

  @Test
  @DisplayName("S4: a broken upload stream is STORAGE_UNAVAILABLE, not an exception")
  void brokenStream() {
    InputStream broken =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("client aborted");
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            throw new IOException("client aborted");
          }
        };

    Result<StoredDocumentView> r = handler.handle(command(broken, 100));

    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.STORAGE_UNAVAILABLE);
    assertThat(blobs.blobs).isEmpty();
    assertThat(repo.rows).isEmpty();
  }

  @Test
  @DisplayName("PL-05: a failed row write deletes the blob and rethrows")
  void compensation() {
    IllegalStateException boom = new IllegalStateException("flush failed (test)");
    repo.failSave = boom;

    assertThatThrownBy(() -> handler.handle(command(new ByteArrayInputStream(PDF), PDF.length)))
        .isSameAs(boom);
    assertThat(blobs.deletes).hasSize(1);
    assertThat(blobs.blobs).isEmpty();
  }

  @Test
  @DisplayName("PL-05: a failing compensation delete still rethrows the original exception")
  void compensationFails() {
    IllegalStateException boom = new IllegalStateException("flush failed (test)");
    repo.failSave = boom;
    blobs.throwOnDelete = true;

    assertThatThrownBy(() -> handler.handle(command(new ByteArrayInputStream(PDF), PDF.length)))
        .isSameAs(boom);
    assertThat(blobs.deletes).hasSize(1);
    assertThat(blobs.blobs).hasSize(1);
  }

  @Test
  @DisplayName("a stored document has the detected type, size and sha256 of the bytes")
  void stored() {
    Result<StoredDocumentView> r =
        handler.handle(command(new ByteArrayInputStream(PDF), PDF.length));

    assertThat(r.value().contentType()).isEqualTo("application/pdf");
    assertThat(r.value().sizeBytes()).isEqualTo(PDF.length);
    assertThat(repo.rows.values().iterator().next().sha256()).hasSize(64);
    assertThat(blobs.deletes).isEmpty();
  }
}
