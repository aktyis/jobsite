package org.jobsite.system.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.host.JobSiteApplication;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.model.ServerSideEncryptionConfiguration;
import software.amazon.awssdk.services.s3.model.ServerSideEncryptionRule;

/**
 * Base of the Phase 4 system tests (Foundations §10.1 "System / saga tests"): the REAL {@link
 * JobSiteApplication} (all wave-1 modules, kernel relay and inbox, full security filter chain) on a
 * random HTTP port, profile {@code it} (stub security), PostgreSQL and MinIO from Testcontainers
 * (random ports only), DLS on its S3 adapter. One shared context; tests isolate themselves with
 * fresh accounts and owner ids.
 */
@SpringBootTest(
    classes = {JobSiteApplication.class, SystemTestConfiguration.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "jobsite.identity-access.purge-interval=1s",
      "jobsite.adapters.blob-storage=s3",
      "jobsite.document-language.public-base-url=https://jobsite.example",
      "jobsite.document-language.s3.region=us-east-1",
      "jobsite.document-language.s3.bucket=" + SystemTest.BUCKET
    })
@ActiveProfiles("it")
@Tag("SYSTEM")
@Timeout(value = 240, unit = TimeUnit.SECONDS)
public abstract class SystemTest {

  public static final String BUCKET = "jobsite-documents";
  public static final String PASSWORD = "Passw0rd";
  public static final String STUB_HEADER = "X-Stub-User";
  private static final String MINIO_USER = "jobsite-system";
  private static final String MINIO_PASSWORD = "jobsite-system-secret";
  private static final Path STORAGE_ROOT;

  protected static final MinIOContainer MINIO =
      new MinIOContainer(
              DockerImageName.parse("cgr.dev/chainguard/minio")
                  .asCompatibleSubstituteFor("minio/minio"))
          .withUserName(MINIO_USER)
          .withPassword(MINIO_PASSWORD)
          .withEnv(
              "MINIO_KMS_SECRET_KEY", "jobsite-key:pVusMOabVt+4Ts9l0QBwAR4ndtdpSHH0LYtgXtyVX6c=");

  static {
    try {
      STORAGE_ROOT = Files.createTempDirectory("jobsite-system-documents");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    MINIO.start();
    // Provisioned as operations would: private bucket, default encryption SSE-S3 (INV-BC03-06).
    try (S3Client admin = minioAdmin()) {
      admin.createBucket(b -> b.bucket(BUCKET));
      admin.putBucketEncryption(b ->
          b.bucket(BUCKET)
              .serverSideEncryptionConfiguration(
                  ServerSideEncryptionConfiguration.builder()
                      .rules(
                          ServerSideEncryptionRule.builder()
                              .applyServerSideEncryptionByDefault(
                                  d -> d.sseAlgorithm(ServerSideEncryption.AES256))
                              .build())
                      .build()));
    }
  }

  @DynamicPropertySource
  static void externalSystems(DynamicPropertyRegistry registry) {
    registry.add("jobsite.storage.root", STORAGE_ROOT::toString);
    registry.add("jobsite.document-language.s3.endpoint", MINIO::getS3URL);
    registry.add("jobsite.document-language.s3.access-key", () -> MINIO_USER);
    registry.add("jobsite.document-language.s3.secret-key", () -> MINIO_PASSWORD);
  }

  protected static S3Client minioAdmin() {
    return S3Client.builder()
        .endpointOverride(URI.create(MINIO.getS3URL()))
        .region(Region.US_EAST_1)
        .forcePathStyle(true)
        .credentialsProvider(
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(MINIO_USER, MINIO_PASSWORD)))
        .build();
  }

  @Autowired protected TestRestTemplate http;
  @Autowired protected JdbcClient jdbc;
  @Autowired protected ObjectMapper json;
  @Autowired protected MutableClock clock;
  @Autowired protected CommandBus commandBus;
  @Autowired protected IdentityProvider identityProvider;
  @Autowired protected DocumentStore documentStore;

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ---------------------------------------------------------------- upstream publishing

  /** Sends a stand-in publish command as a new journey with {@code correlationId}. */
  protected void publish(Command<Void> command, UUID correlationId) {
    Result<Void> r = commandBus.send(command, MessageContext.system(correlationId, null));
    assertThat(r.isSuccess()).as("stand-in publish %s", command).isTrue();
  }

  // ---------------------------------------------------------------- accounts

  private static final AtomicInteger MOBILES =
      new AtomicInteger(ThreadLocalRandom.current().nextInt(5_000_000));

  /** Login data of a fresh account. */
  public record Login(UserAccountId id, String email, String mobile) {}

  /**
   * A seeker account created as BC-04 provisions it ({@link IdentityProvider} contract) and
   * activated through {@code POST /api/v1/account-activations} on the host.
   */
  protected Login givenActiveSeeker() {
    String email = "sys-" + UUID.randomUUID() + "@example.ps";
    String mobile = "+97059" + String.format("%07d", MOBILES.getAndIncrement() % 10_000_000);
    Result<UserAccountId> created =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.JOB_SEEKER,
                email,
                mobile,
                PASSWORD.toCharArray(),
                Language.AR));
    assertThat(created.isSuccess()).as("createUserAccount").isTrue();
    ResponseEntity<String> activated =
        postJson(
            "/api/v1/account-activations",
            Map.of("mobile", mobile, "code", SystemTestConfiguration.OTP),
            null);
    assertThat(activated.getStatusCode().value()).as(activated.getBody()).isEqualTo(204);
    return new Login(created.value(), email, mobile);
  }

  protected ResponseEntity<String> logIn(String loginName, String password) {
    return postJson("/api/v1/sessions", Map.of("loginName", loginName, "password", password), null);
  }

  protected String accountStatus(UserAccountId id) {
    return jdbc.sql("SELECT status FROM identity_access.user_account WHERE user_account_id = :id")
        .param("id", id.value())
        .query(String.class)
        .single();
  }

  // ---------------------------------------------------------------- documents

  protected DocumentId givenStored(
      OwnerType ownerType, UUID ownerId, DocumentPurpose purpose, String filename, byte[] bytes) {
    var r =
        documentStore.store(
            new StoreDocumentRequest(
                ownerType,
                ownerId,
                purpose,
                filename,
                "application/octet-stream",
                bytes.length,
                new ByteArrayInputStream(bytes)));
    assertThat(r.isSuccess())
        .as("store %s -> %s", purpose, r.isSuccess() ? "ok" : r.error().code())
        .isTrue();
    return r.value().documentId();
  }

  // ---------------------------------------------------------------- HTTP and SQL

  protected ResponseEntity<String> get(String path, String stubUser) {
    HttpHeaders headers = new HttpHeaders();
    if (stubUser != null) {
      headers.set(STUB_HEADER, stubUser);
    }
    return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
  }

  protected ResponseEntity<byte[]> getBytes(String path) {
    return http.exchange(path, HttpMethod.GET, HttpEntity.EMPTY, byte[].class);
  }

  protected ResponseEntity<String> postJson(String path, Object body, String stubUser) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    if (stubUser != null) {
      headers.set(STUB_HEADER, stubUser);
    }
    return http.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
  }

  protected JsonNode body(ResponseEntity<String> response) throws IOException {
    return json.readTree(response.getBody());
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected List<Map<String, Object>> rows(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query().listOfRows();
  }

  protected String inboxStatus(String schema, UUID eventId, String handler) {
    List<String> s =
        jdbc.sql(
                "SELECT status FROM " + schema + ".inbox WHERE event_id = :e AND handler_name = :h")
            .param("e", eventId)
            .param("h", handler)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }
}
