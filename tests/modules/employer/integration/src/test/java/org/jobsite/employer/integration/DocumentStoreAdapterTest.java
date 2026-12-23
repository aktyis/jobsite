package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.infrastructure.adapter.DocumentStoreAdapter;
import org.jobsite.employer.integration.support.FakeUpstreamDocumentStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Contract mapping of {@code DocumentStoreAdapter} onto BC-03 (package §9.2, XR-18, XR-33, XR-38).
 */
@Tag("BC-05")
class DocumentStoreAdapterTest {

  private static final long MB = 1024L * 1024L;

  private final MutableClock clock = new MutableClock(Instant.parse("2026-12-08T09:00:00Z"));
  private final FakeUpstreamDocumentStore dls = new FakeUpstreamDocumentStore(clock);
  private final DocumentStoreAdapter adapter = new DocumentStoreAdapter(dls);
  private final EmployerId employer = new EmployerId(UUID.randomUUID());

  private Result<DocumentId> store(CompanyFilePurpose purpose) {
    return adapter.store(
        employer, purpose, "f.png", "image/png", new ByteArrayInputStream(new byte[4]), 4);
  }

  @ParameterizedTest
  @CsvSource({"LOGO, COMPANY_LOGO", "IMAGE, COMPANY_IMAGE", "DOCUMENT, COMPANY_DOCUMENT"})
  @DisplayName(
      "T-BC05-A13 XR-38 store maps the purpose to the BC-03 company purpose with OwnerType.EMPLOYER and the employer id as owner")
  void purposeMapping(CompanyFilePurpose purpose, DocumentPurpose expected) {
    assertThat(store(purpose).isSuccess()).isTrue();

    StoreDocumentRequest req = dls.requests().get(0);
    assertThat(req.purpose()).isEqualTo(expected);
    assertThat(req.ownerType()).isEqualTo(OwnerType.EMPLOYER);
    assertThat(req.ownerId()).isEqualTo(employer.value());
    assertThat(req.originalFilename()).isEqualTo("f.png");
    assertThat(req.declaredContentType()).isEqualTo("image/png");
  }

  @ParameterizedTest
  @CsvSource({
    "DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT, EMPLOYER_UNSUPPORTED_FILE_TYPE",
    "DOCUMENT_LANGUAGE_FILE_TOO_LARGE, EMPLOYER_FILE_TOO_LARGE",
    "DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE, EMPLOYER_DOCUMENT_STORE_UNAVAILABLE"
  })
  @DisplayName("package §9.2 BC-03 store errors are mapped to EMPLOYER_ codes")
  void errorMapping(String upstream, String expected) {
    dls.failStore(new Error(upstream, "upstream", ErrorKind.VALIDATION));

    Result<DocumentId> r = store(CompanyFilePurpose.LOGO);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(expected);
  }

  @Test
  @DisplayName(
      "T-BC05-A26 XR-33 uploadRules come from BC-03 uploadPolicy (logo/image PNG+JPEG 2 MB, document PDF/JPEG/PNG 5 MB)")
  void uploadRulesFromPolicy() {
    assertThat(adapter.uploadRules(CompanyFilePurpose.LOGO))
        .isEqualTo(new UploadRules(java.util.List.of("image/png", "image/jpeg"), 2 * MB));
    assertThat(adapter.uploadRules(CompanyFilePurpose.IMAGE).maxBytes()).isEqualTo(2 * MB);
    assertThat(adapter.uploadRules(CompanyFilePurpose.DOCUMENT))
        .isEqualTo(
            new UploadRules(
                java.util.List.of("application/pdf", "image/jpeg", "image/png"), 5 * MB));
  }

  @Test
  @DisplayName(
      "AC-BC05-18 AC-BC05-21 signedUrl passes the TTL and returns url + expiry; publicUrl and delete pass through")
  void urlsAndDelete() {
    DocumentId id = store(CompanyFilePurpose.DOCUMENT).value();

    SignedUrl signed = adapter.signedUrl(id, Duration.ofMinutes(5)).value();
    URI pub = adapter.publicUrl(id).value();

    assertThat(signed.url().toString()).contains(id.value().toString());
    assertThat(signed.expiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(5)));
    assertThat(dls.signedTtls()).containsExactly(Duration.ofMinutes(5));
    assertThat(pub.toString()).startsWith(FakeUpstreamDocumentStore.PUBLIC_BASE);
    assertThat(adapter.delete(id).isSuccess()).isTrue();
    assertThat(dls.deleted()).containsExactly(id);
  }
}
