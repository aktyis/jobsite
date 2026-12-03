package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.URI;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** Slice S5 — GET /api/v1/public-documents/{documentId} as a guest (§12; INV-05; AC-11, AC-13). */
class PublicDocumentEndpointIT extends DocumentLanguageIntegrationTest {

  private static final String PUBLIC = "/api/v1/public-documents/";

  private MockHttpServletResponse guestGet(String path) throws Exception {
    return mvc.perform(get(path)).andReturn().getResponse();
  }

  @Test
  @DisplayName(
      "T-BC03-I08 AC-BC03-13 AC-BC03-11 guest GET logo → 200 image + cache headers; again with If-None-Match → 304; GET CV → 404; after deleting the logo → 404")
  void publicLogoLifecycle() throws Exception {
    UUID employer = newOwner();
    byte[] png = RealFiles.pngLogo();
    DocumentId logo =
        givenStored(OwnerType.EMPLOYER, employer, DocumentPurpose.COMPANY_LOGO, "acme.png", png);
    DocumentId cv =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.CV,
            "cv.pdf",
            RealFiles.textPdf("CV"));

    MockHttpServletResponse ok = guestGet(PUBLIC + logo.value());
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    assertThat(ok.getContentAsByteArray()).isEqualTo(png);
    assertThat(ok.getContentType()).startsWith("image/png");
    assertThat(ok.getHeader("Content-Disposition")).startsWith("inline");
    assertThat(
            java.util.Arrays.stream(ok.getHeader("Cache-Control").split(","))
                .map(String::trim)
                .toList())
        .containsExactlyInAnyOrder("public", "max-age=86400");
    String etag = ok.getHeader("ETag");
    assertThat(etag).isNotNull();
    assertThat(etag.replace("\"", "").replace("W/", "")).isEqualTo(RealFiles.sha256Hex(png));

    MockHttpServletResponse notModified =
        mvc.perform(get(PUBLIC + logo.value()).header("If-None-Match", etag))
            .andReturn()
            .getResponse();
    assertThat(notModified.getStatus()).isEqualTo(304);
    assertThat(notModified.getContentAsByteArray()).isEmpty();

    assertProblem(guestGet(PUBLIC + cv.value()), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");

    assertSuccess(documentStore.delete(logo));
    assertProblem(guestGet(PUBLIC + logo.value()), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "AC-BC03-13 INV-BC03-05 private purposes are never served publicly: SUPPLEMENTARY_DOCUMENT and COMPANY_DOCUMENT → 404; unknown id → 404")
  void privatePurposesAndUnknown() throws Exception {
    DocumentId supplementary =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            "id-card.png",
            RealFiles.pngLogo());
    DocumentId companyDoc =
        givenStored(
            OwnerType.EMPLOYER,
            newOwner(),
            DocumentPurpose.COMPANY_DOCUMENT,
            "registration.png",
            RealFiles.pngLogo());

    assertProblem(guestGet(PUBLIC + supplementary.value()), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");
    assertProblem(guestGet(PUBLIC + companyDoc.value()), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");
    assertProblem(guestGet(PUBLIC + UUID.randomUUID()), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC03-A15 AC-BC03-11 the real AppPublicUrlBuilder: publicUrl(logo) = ${public-base-url}/api/v1/public-documents/{id}; it serves the logo")
  void publicUrlFromConfiguredBase() throws Exception {
    DocumentId image =
        givenStored(
            OwnerType.EMPLOYER,
            newOwner(),
            DocumentPurpose.COMPANY_IMAGE,
            "office.png",
            RealFiles.pngLogo());

    URI url = assertSuccess(documentStore.publicUrl(image));

    assertThat(url).isEqualTo(URI.create(PUBLIC_BASE_URL + PUBLIC + image.value()));
    assertThat(guestGet(url.getRawPath()).getStatus()).isEqualTo(200);
  }
}
