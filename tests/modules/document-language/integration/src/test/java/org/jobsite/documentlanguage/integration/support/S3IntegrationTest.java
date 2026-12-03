package org.jobsite.documentlanguage.integration.support;

import java.net.URI;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
 * Base of the BC-03 tests on the S3 adapter (Q-BC03-PL-03): {@code S3BlobStorage} and {@code
 * S3PresignedUrlIssuer} selected by {@code jobsite.adapters.blob-storage=s3}, against a MinIO
 * container with a KMS key so SSE-S3 works. Image {@code cgr.dev/chainguard/minio} (P3-ENV-01:
 * {@code minio/minio} cannot be pulled in this environment).
 *
 * <p>The bucket {@link #BUCKET} is provisioned here as operations would provision it (private, no
 * policy, default encryption SSE-S3) before the application context starts, so the adapter's
 * startup encryption check (INV-BC03-06) has something to verify.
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
      "jobsite.adapters.blob-storage=s3",
      "jobsite.adapters.text-extraction=tika",
      "jobsite.adapters.machine-translation=stub",
      "jobsite.document-language.public-base-url=https://jobsite.example",
      "jobsite.document-language.s3.region=us-east-1",
      "jobsite.document-language.s3.bucket=" + S3IntegrationTest.BUCKET
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-03")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class S3IntegrationTest {

  public static final String BUCKET = "jobsite-documents";
  private static final String USER = "jobsite-it";
  private static final String PASSWORD = "jobsite-it-secret";

  protected static final MinIOContainer MINIO =
      new MinIOContainer(
              DockerImageName.parse("cgr.dev/chainguard/minio")
                  .asCompatibleSubstituteFor("minio/minio"))
          .withUserName(USER)
          .withPassword(PASSWORD)
          .withEnv(
              "MINIO_KMS_SECRET_KEY", "jobsite-key:pVusMOabVt+4Ts9l0QBwAR4ndtdpSHH0LYtgXtyVX6c=");

  static {
    MINIO.start();
    try (S3Client admin = adminClient()) {
      admin.createBucket(b -> b.bucket(BUCKET));
      restoreDefaultEncryption(admin);
    }
  }

  @DynamicPropertySource
  static void s3(DynamicPropertyRegistry registry) {
    registry.add("jobsite.document-language.s3.endpoint", MINIO::getS3URL);
    registry.add("jobsite.document-language.s3.access-key", () -> USER);
    registry.add("jobsite.document-language.s3.secret-key", () -> PASSWORD);
  }

  /** Sets the bucket default encryption to SSE-S3 (operations provisioning). */
  protected static void restoreDefaultEncryption(S3Client admin) {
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

  /** An S3 client with the MinIO root credentials (test inspection only). */
  protected static S3Client adminClient() {
    return S3Client.builder()
        .endpointOverride(URI.create(MINIO.getS3URL()))
        .region(Region.US_EAST_1)
        .forcePathStyle(true)
        .credentialsProvider(
            StaticCredentialsProvider.create(AwsBasicCredentials.create(USER, PASSWORD)))
        .build();
  }

  @Autowired protected JdbcClient jdbc;
}
