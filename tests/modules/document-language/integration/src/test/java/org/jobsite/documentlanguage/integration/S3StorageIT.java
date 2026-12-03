package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.jobsite.documentlanguage.integration.support.S3IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;

/**
 * Slices S2/S4 — {@code S3BlobStorage} and {@code S3PresignedUrlIssuer} on MinIO (Q-BC03-PL-03;
 * INV-03, 05, 06; AC-01, 03, 05).
 */
class S3StorageIT extends S3IntegrationTest {

  @Autowired DocumentStore documentStore;

  private final HttpClient http = HttpClient.newHttpClient();

  private StoredDocumentView storeCv(UUID seeker, byte[] pdf) {
    Result<StoredDocumentView> r =
        documentStore.store(
            new StoreDocumentRequest(
                OwnerType.JOB_SEEKER,
                seeker,
                DocumentPurpose.CV,
                "cv-s3.pdf",
                "application/pdf",
                pdf.length,
                new ByteArrayInputStream(pdf)));
    assertThat(r.isSuccess())
        .as("store -> %s", r.isSuccess() ? "ok" : r.error().code() + " " + r.error().message())
        .isTrue();
    return r.value();
  }

  private String storageKey(DocumentId id) {
    return jdbc.sql("SELECT storage_key FROM document_language.document WHERE document_id = :id")
        .param("id", id.value())
        .query(String.class)
        .single();
  }

  private int httpGet(URI uri) throws Exception {
    return http.send(
            HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.discarding())
        .statusCode();
  }

  @Test
  @DisplayName(
      "T-BC03-I02 AC-BC03-01 AC-BC03-03 INV-BC03-06 store on MinIO: the object exists with an SSE header and the row is present")
  void storedEncrypted() {
    UUID seeker = UUID.randomUUID();
    byte[] pdf = RealFiles.textPdf("S3 CV");

    StoredDocumentView view = storeCv(seeker, pdf);

    Map<String, Object> row =
        jdbc.sql("SELECT * FROM document_language.document WHERE document_id = :id")
            .param("id", view.documentId().value())
            .query()
            .singleRow();
    assertThat(row.get("owner_id")).isEqualTo(seeker);
    String key = (String) row.get("storage_key");
    try (S3Client s3 = adminClient()) {
      HeadObjectResponse head = s3.headObject(b -> b.bucket(BUCKET).key(key));
      assertThat(head.serverSideEncryption()).isNotNull();
      assertThat(head.contentLength()).isEqualTo(pdf.length);
      assertThat(s3.getObjectAsBytes(b -> b.bucket(BUCKET).key(key)).asByteArray()).isEqualTo(pdf);
    }
  }

  @Test
  @DisplayName(
      "T-BC03-I02 AC-BC03-03 INV-BC03-06 the adapter requests SSE on every put: with the bucket default encryption removed, a new object is still encrypted")
  void sseRequestedPerPut() {
    try (S3Client s3 = adminClient()) {
      s3.deleteBucketEncryption(b -> b.bucket(BUCKET));
      try {
        StoredDocumentView view = storeCv(UUID.randomUUID(), RealFiles.textPdf("per-put SSE"));
        String key = storageKey(view.documentId());

        HeadObjectResponse head = s3.headObject(b -> b.bucket(BUCKET).key(key));

        assertThat(head.serverSideEncryption())
            .as("object-level SSE without a bucket default")
            .isNotNull();
      } finally {
        restoreDefaultEncryption(s3);
      }
    }
  }

  @Test
  @DisplayName(
      "T-BC03-I04 AC-BC03-05 AC-BC03-03 a direct anonymous GET of the object path in the bucket → 403 (private bucket)")
  void anonymousGetForbidden() throws Exception {
    StoredDocumentView view = storeCv(UUID.randomUUID(), RealFiles.textPdf("private"));
    String key = storageKey(view.documentId());

    int status = httpGet(URI.create(MINIO.getS3URL() + "/" + BUCKET + "/" + key));

    assertThat(status).isEqualTo(403);
  }

  @Test
  @DisplayName(
      "T-BC03-I03 AC-BC03-05 S3 variant (Q-BC03-PL-06): presigned URL → HTTP GET before expiry 200, after expiry 403")
  void presignedBeforeAndAfterExpiry() throws Exception {
    StoredDocumentView view = storeCv(UUID.randomUUID(), RealFiles.textPdf("presigned"));

    Result<SignedUrlView> signed =
        documentStore.signedUrl(view.documentId(), Duration.ofSeconds(2));
    assertThat(signed.isSuccess())
        .as("signedUrl -> %s", signed.isSuccess() ? "ok" : signed.error().code())
        .isTrue();
    SignedUrlView url = signed.value();

    assertThat(url.url().toString()).doesNotContain("cv-s3");
    assertThat(httpGet(url.url())).isEqualTo(200);
    Awaitility.await()
        .atMost(Duration.ofSeconds(15))
        .pollInterval(Duration.ofMillis(250))
        .until(() -> httpGet(url.url()) == 403);
  }

  @Test
  @DisplayName("INV-BC03-03 delete on S3 removes the object and marks the row deleted")
  void deleteRemovesObject() {
    StoredDocumentView view = storeCv(UUID.randomUUID(), RealFiles.textPdf("delete"));
    String key = storageKey(view.documentId());

    assertThat(documentStore.delete(view.documentId()).isSuccess()).isTrue();

    try (S3Client s3 = adminClient()) {
      assertThat(s3.listObjectsV2(b -> b.bucket(BUCKET).prefix(key)).contents()).isEmpty();
    }
    assertThat(documentStore.find(view.documentId())).isEmpty();
  }
}
