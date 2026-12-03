package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.NOT_FOUND;
import static org.jobsite.documentlanguage.acceptance.support.Codes.NOT_PUBLIC;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.EMPLOYER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.FakePublicUrlBuilder;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Slice S5 — GetPublicUrl through {@code DocumentStore.publicUrl} (INV-05, INV-10; AC-11). */
@Tag("BC-03")
class PublicUrlAcceptanceTest {

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  @Test
  @DisplayName(
      "T-BC03-A15 AC-BC03-11 store COMPANY_LOGO, then publicUrl(id) = https://<base>/api/v1/public-documents/{id} (no token, no filename), stable")
  void logoPublicUrl() {
    DocumentId logo = dls.givenLogo("acme-logo.png", Fixtures.png("logo"));

    URI url = assertSuccess(dls.store.publicUrl(logo));

    assertThat(url)
        .isEqualTo(
            URI.create(FakePublicUrlBuilder.BASE + "/api/v1/public-documents/" + logo.value()));
    assertThat(url.toString()).doesNotContain("acme-logo").doesNotContain("?");
    dls.clock.advance(java.time.Duration.ofDays(30));
    assertThat(assertSuccess(dls.store.publicUrl(logo))).isEqualTo(url);
  }

  @Test
  @DisplayName("T-BC03-A15 AC-BC03-11 a COMPANY_IMAGE also has a public URL")
  void companyImagePublicUrl() {
    DocumentId image =
        dls.givenStored(
            OwnerType.EMPLOYER,
            EMPLOYER,
            DocumentPurpose.COMPANY_IMAGE,
            "office.jpg",
            Fixtures.jpeg("office"));

    assertThat(assertSuccess(dls.store.publicUrl(image)).toString())
        .endsWith("/api/v1/public-documents/" + image.value());
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(
      value = DocumentPurpose.class,
      names = {"CV", "SUPPLEMENTARY_DOCUMENT", "COMPANY_DOCUMENT"})
  @DisplayName(
      "T-BC03-A16 AC-BC03-11 INV-BC03-10 publicUrl for a private purpose fails with NOT_PUBLIC (kind FORBIDDEN), no URL")
  void privatePurposeNotPublic(DocumentPurpose purpose) {
    OwnerType owner =
        purpose == DocumentPurpose.COMPANY_DOCUMENT ? OwnerType.EMPLOYER : OwnerType.JOB_SEEKER;
    UUID ownerId = owner == OwnerType.EMPLOYER ? EMPLOYER : SEEKER;
    DocumentId id =
        dls.givenStored(owner, ownerId, purpose, "private.pdf", Fixtures.pdf("private"));

    Result<URI> result = dls.store.publicUrl(id);

    assertFailure(result, NOT_PUBLIC, ErrorKind.FORBIDDEN);
  }

  @Test
  @DisplayName("AC-BC03-11 publicUrl of an unknown document fails with NOT_FOUND")
  void unknown() {
    assertFailure(
        dls.store.publicUrl(
            new DocumentId(UUID.fromString("00000000-0000-4000-8000-0000000fffff"))),
        NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }
}
