package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Code review S7: presigned URLs force attachment and no-store like the HMAC path. */
@Tag("BC-03")
class S3PresignedUrlIssuerTest {

  @Test
  @DisplayName("presigned URL carries response-content-disposition=attachment and no-store")
  void attachment() {
    Instant now = Instant.parse("2026-12-07T10:00:00Z");
    try (S3Presigner presigner =
        S3Presigner.builder()
            .region(Region.US_EAST_1)
            .endpointOverride(URI.create("http://localhost:9000"))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .credentialsProvider(
                StaticCredentialsProvider.create(AwsBasicCredentials.create("ak", "sk")))
            .build()) {
      SignedUrl url =
          new S3PresignedUrlIssuer(presigner, "bucket")
              .issue(
                  new StorageKey("JOB_SEEKER/a/b"),
                  new DocumentId(UUID.fromString("00000000-0000-4000-a000-000000000002")),
                  Duration.ofMinutes(5),
                  now);

      String query = url.url().getRawQuery();
      assertThat(query).contains("response-content-disposition=attachment");
      assertThat(query).contains("response-cache-control=private%2C%20no-store");
      assertThat(url.expiresAt()).isEqualTo(now.plus(Duration.ofMinutes(5)));
    }
  }
}
