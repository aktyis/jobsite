package org.jobsite.documentlanguage.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.jobsite.documentlanguage.contracts.api.Translator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the BC-03 integration tests on the Phase 1 runtime adapters (Foundations §7.3, §10.5):
 * {@code FileSystemBlobStorage} under a temporary root, {@code HmacSignedUrlIssuer}, {@code
 * AppPublicUrlBuilder} with base {@link #PUBLIC_BASE_URL}, Tika (+ Tesseract when installed),
 * profile {@code it}, stub security, Flyway per schema on the singleton PostgreSQL container,
 * MockMvc with the real security filter chain. Tests isolate themselves with fresh owner ids.
 */
@SpringBootTest(
    classes = DocumentLanguageTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.adapters.blob-storage=filesystem",
      "jobsite.adapters.text-extraction=tika-tesseract",
      "jobsite.adapters.machine-translation=stub",
      "jobsite.document-language.public-base-url="
          + DocumentLanguageIntegrationTest.PUBLIC_BASE_URL,
      "jobsite.document-language.signed-url.hmac-secret=it-only-hmac-secret-0123456789abcdef"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-03")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class DocumentLanguageIntegrationTest {

  public static final String PUBLIC_BASE_URL = "https://jobsite.example";

  private static final Path STORAGE_ROOT;

  static {
    try {
      STORAGE_ROOT = Files.createTempDirectory("dls-it-documents");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @DynamicPropertySource
  static void storageRoot(DynamicPropertyRegistry registry) {
    registry.add("jobsite.storage.root", STORAGE_ROOT::toString);
  }

  @Autowired protected JdbcClient jdbc;
  @Autowired protected DocumentStore documentStore;
  @Autowired protected TextExtractor textExtractor;
  @Autowired protected Translator translator;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  protected static UUID newOwner() {
    return UUID.randomUUID();
  }

  protected Result<StoredDocumentView> store(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    return documentStore.store(
        new StoreDocumentRequest(
            ownerType,
            ownerId,
            purpose,
            filename,
            "application/octet-stream",
            bytes.length,
            new ByteArrayInputStream(bytes)));
  }

  protected DocumentId givenStored(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    Result<StoredDocumentView> r = store(ownerType, ownerId, purpose, filename, bytes);
    assertThat(r.isSuccess()).as("seed: store %s -> %s", purpose, describe(r)).isTrue();
    return r.value().documentId();
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected JsonNode body(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  protected void assertProblem(MockHttpServletResponse response, int status, String code)
      throws Exception {
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    assertThat(body(response).path("code").asText()).isEqualTo(code);
  }

  protected static String describe(Result<?> r) {
    return r.isSuccess()
        ? "Success(" + r.value() + ")"
        : "Failure(" + r.error().code() + ": " + r.error().message() + ")";
  }

  protected static <T> T assertSuccess(Result<T> r) {
    assertThat(r.isSuccess()).as("expected Success but was %s", describe(r)).isTrue();
    return r.value();
  }

  protected static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected Failure(%s) but was %s", code, describe(r)).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }
}
