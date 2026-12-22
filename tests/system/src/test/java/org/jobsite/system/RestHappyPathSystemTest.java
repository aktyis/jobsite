package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.system.support.SampleFiles;
import org.jobsite.system.support.SystemTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

/**
 * S4 — one happy path per built module over real HTTP through the host's full security filter chain
 * (stub authentication, profile {@code it}).
 */
class RestHappyPathSystemTest extends SystemTest {

  @Test
  @DisplayName(
      "T-SYS-30 BC-02 guest GET /api/v1/reference-lists/GOVERNORATE → 200 with the 16 seeded governorates; the ADMIN change-set endpoint answers 401 problem+json without credentials and 200 for a stub ADMIN with MFA")
  void taxonomyReferenceList() throws Exception {
    ResponseEntity<String> list = get("/api/v1/reference-lists/GOVERNORATE", null);
    assertThat(list.getStatusCode().value()).as(list.getBody()).isEqualTo(200);
    JsonNode body = body(list);
    assertThat(body.path("key").asText()).isEqualTo("GOVERNORATE");
    assertThat(body.path("items")).hasSize(16);

    ResponseEntity<String> anonymous = get("/api/v1/taxonomy-change-sets/current", null);
    assertThat(anonymous.getStatusCode().value()).isEqualTo(401);
    assertThat(anonymous.getHeaders().getContentType()).isNotNull();
    assertThat(anonymous.getHeaders().getContentType().toString())
        .startsWith("application/problem+json");

    ResponseEntity<String> admin =
        get("/api/v1/taxonomy-change-sets/current", bootstrapAdmin() + ";roles=ADMIN;mfa=true");
    assertThat(admin.getStatusCode().value()).as(admin.getBody()).isEqualTo(200);
  }

  @Test
  @DisplayName(
      "T-SYS-31 BC-03 a company logo stored through DocumentStore (S3 on MinIO) is served to a guest by GET /api/v1/public-documents/{id} with its bytes; GET /api/v1/document-upload-policies/CV → 200 policy metadata")
  void documentUploadAndMetadata() throws Exception {
    byte[] png = SampleFiles.pngLogo();
    DocumentId logo =
        givenStored(
            OwnerType.EMPLOYER, UUID.randomUUID(), DocumentPurpose.COMPANY_LOGO, "acme.png", png);

    ResponseEntity<byte[]> served = getBytes("/api/v1/public-documents/" + logo.value());
    assertThat(served.getStatusCode().value()).isEqualTo(200);
    assertThat(served.getBody()).isEqualTo(png);
    assertThat(served.getHeaders().getContentType().toString()).startsWith("image/png");

    ResponseEntity<String> policy = get("/api/v1/document-upload-policies/CV", null);
    assertThat(policy.getStatusCode().value()).as(policy.getBody()).isEqualTo(200);
    assertThat(policy.getBody()).contains("CV");
  }

  @Test
  @DisplayName(
      "T-SYS-32 BC-01 a seeker provisioned through IdentityProvider and activated over REST logs in: POST /api/v1/sessions → 201 with an access token")
  void seekerLogsIn() throws Exception {
    Login seeker = givenActiveSeeker();

    ResponseEntity<String> session = logIn(seeker.email(), PASSWORD);

    assertThat(session.getStatusCode().value()).as(session.getBody()).isEqualTo(201);
    JsonNode body = body(session);
    assertThat(body.path("accessToken").asText()).isNotBlank();
    assertThat(body.path("mfaRequired").asBoolean()).isFalse();
  }

  @Test
  @DisplayName(
      "T-SYS-33 BC-04 → BC-03 an active seeker uploads a PDF CV over REST (POST /api/v1/job-seekers/me/resume): 201, the CV is stored by DLS (S3 on MinIO) as a JOB_SEEKER CV document and BC-04 holds it as the current resume")
  void seekerUploadsResume() throws Exception {
    Login seeker = givenActiveSeeker();

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    headers.set(STUB_HEADER, seekerHeader(seeker));
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.APPLICATION_PDF);
    fileHeaders.setContentDispositionFormData("file", "cv.pdf");
    LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
    form.add("file", new HttpEntity<>(SampleFiles.pdf("cv"), fileHeaders));
    ResponseEntity<String> uploaded =
        http.exchange(
            "/api/v1/job-seekers/me/resume",
            HttpMethod.POST,
            new HttpEntity<>(form, headers),
            String.class);

    assertThat(uploaded.getStatusCode().value()).as(uploaded.getBody()).isEqualTo(201);
    assertThat(
            count(
                "SELECT count(*) FROM document_language.document WHERE owner_id = ?"
                    + " AND owner_type = 'JOB_SEEKER' AND purpose = 'CV' AND deleted_at IS NULL",
                seeker.id().value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.resume WHERE job_seeker_id = ?"
                    + " AND is_current",
                seeker.id().value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-SYS-34 BC-06 guest GET /api/v1/help-articles → 200 from the bundled stub content reader")
  void helpArticles() {
    ResponseEntity<String> articles = get("/api/v1/help-articles", null);
    assertThat(articles.getStatusCode().value()).as(articles.getBody()).isEqualTo(200);
  }

  private String bootstrapAdmin() {
    return jdbc.sql("SELECT user_account_id FROM identity_access.user_account WHERE email = :e")
        .param("e", "admin@jobsite.local")
        .query(UUID.class)
        .single()
        .toString();
  }
}
