package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.integration.support.AccountDeletionItSupport;
import org.jobsite.jobseekerprofile.integration.support.ItSections;
import org.jobsite.jobseekerprofile.integration.support.StubDocumentStore;
import org.jobsite.jobseekerprofile.integration.support.StubTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * REST endpoints of package §12 with the real security chain (stub mode): success statuses, the §12
 * error statuses with problem+json {@code code}, the problem extensions ({@code loginUrl}, {@code
 * recoveryUrl}, {@code missing}, {@code allowedTypes}, {@code maxBytes}, {@code errors[]}) and the
 * local 413/415/422 mappings (Q-BC04-PL-01, -09, -10, -14). HTTP parts of AC-BC04-01, 02, 04, 05,
 * 10, 15, 26, 33, 36, 41, 50, 55.
 */
class RestEndpointsIT extends AccountDeletionItSupport {

  @Autowired AccountDeletionReconciler reconciler;

  private static final String BASE = "/api/v1";

  private MockHttpServletResponse perform(
      MockHttpServletRequestBuilder request, String stubHeader, Object body) throws Exception {
    if (stubHeader != null) {
      request = request.header(STUB_HEADER, stubHeader);
    }
    if (body != null) {
      request =
          request
              .contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(body));
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private Map<String, Object> registrationBody(String email, String mobile) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("firstName", "Lina");
    body.put("lastName", "Haddad");
    body.put("email", email);
    body.put("mobile", mobile);
    body.put("password", PASSWORD);
    body.put("gender", "FEMALE");
    body.put("preferredLanguage", "AR");
    return body;
  }

  private static List<String> texts(JsonNode array, String field) {
    List<String> out = new ArrayList<>();
    array.forEach(n -> out.add(field == null ? n.asText() : n.path(field).asText()));
    return out;
  }

  // ---------------------------------------------------------------- registration

  @Test
  @DisplayName(
      "AC-BC04-04 POST /job-seekers (guest) → 201 {jobSeekerId, accountStatus=PENDING_ACTIVATION}")
  void register201() throws Exception {
    MockHttpServletResponse response =
        perform(post(BASE + "/job-seekers"), null, registrationBody(newEmail(), newMobile()));

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
    JsonNode body = body(response);
    assertThat(UUID.fromString(body.path("jobSeekerId").asText())).isNotNull();
    assertThat(body.path("accountStatus").asText()).isEqualTo("PENDING_ACTIVATION");
  }

  @Test
  @DisplayName(
      "AC-BC04-01 AC-BC04-26 Q-BC04-PL-09 missing lastName and gender plus an invalid email → 400 COMMON_VALIDATION_FAILED with errors[]{field, code, message}; messages follow Accept-Language (ar ≠ en)")
  void registerFieldErrors() throws Exception {
    Map<String, Object> body = registrationBody("not-an-email", newMobile());
    body.remove("lastName");
    body.remove("gender");

    MockHttpServletResponse en =
        perform(post(BASE + "/job-seekers").header(HttpHeaders.ACCEPT_LANGUAGE, "en"), null, body);
    MockHttpServletResponse ar =
        perform(post(BASE + "/job-seekers").header(HttpHeaders.ACCEPT_LANGUAGE, "ar"), null, body);

    assertProblem(en, 400, "COMMON_VALIDATION_FAILED");
    JsonNode errors = body(en).path("errors");
    assertThat(texts(errors, "field")).contains("lastName", "gender", "email");
    assertThat(errors)
        .filteredOn(e -> e.path("field").asText().equals("email"))
        .singleElement()
        .satisfies(
            e -> assertThat(e.path("code").asText()).isEqualTo("JOB_SEEKER_PROFILE_INVALID_EMAIL"));
    assertThat(errors).allSatisfy(e -> assertThat(e.path("message").asText()).isNotBlank());
    assertThat(texts(body(ar).path("errors"), "message"))
        .as("localised messages differ between ar and en")
        .isNotEqualTo(texts(errors, "message"));
  }

  @Test
  @DisplayName(
      "AC-BC04-02 registering with a taken email → 409 _EMAIL_TAKEN with loginUrl and recoveryUrl; a taken mobile → 409 _MOBILE_TAKEN")
  void registerConflict() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    givenRegistered(email, mobile);

    MockHttpServletResponse emailTaken =
        perform(post(BASE + "/job-seekers"), null, registrationBody(email, newMobile()));
    MockHttpServletResponse mobileTaken =
        perform(post(BASE + "/job-seekers"), null, registrationBody(newEmail(), mobile));

    assertProblem(emailTaken, 409, "JOB_SEEKER_PROFILE_EMAIL_TAKEN");
    assertThat(body(emailTaken).path("loginUrl").asText())
        .isEqualTo("https://jobsite.example/login");
    assertThat(body(emailTaken).path("recoveryUrl").asText())
        .isEqualTo("https://jobsite.example/recover");
    assertProblem(mobileTaken, 409, "JOB_SEEKER_PROFILE_MOBILE_TAKEN");
  }

  @Test
  @DisplayName(
      "AC-BC04-05 Q-BC04-PL-10 GET /job-seekers/me exposes gender as a labelled code {code, label}; another role → 403")
  void myProfileGenderLabelled() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    MockHttpServletResponse response =
        perform(
            get(BASE + "/job-seekers/me").header(HttpHeaders.ACCEPT_LANGUAGE, "en"),
            seekerHeader(id),
            null);

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode gender = body(response).path("gender");
    assertThat(gender.path("code").asText()).isEqualTo("FEMALE");
    assertThat(gender.path("label").asText()).isNotBlank();
    assertThat(perform(get(BASE + "/job-seekers/me"), employerHeader(), null).getStatus())
        .isEqualTo(403);
  }

  // ---------------------------------------------------------------- onboarding

  @Test
  @DisplayName(
      "AC-BC04-10 POST /me/onboarding-levels/2/completion without skills → 422 _LEVEL2_INCOMPLETE with missing=[SKILLS]; complete → 200 {level 2, eligibleForMatching true}")
  void level2() throws Exception {
    JobSeekerId id = givenActiveSeeker();
    givenSection(id, ProfileSection.EDUCATION, ItSections.education("Birzeit University"));
    givenSection(id, ProfileSection.ADDRESSES, ItSections.addresses("RAMALLAH"));

    MockHttpServletResponse incomplete =
        perform(
            post(BASE + "/job-seekers/me/onboarding-levels/2/completion"), seekerHeader(id), null);

    assertProblem(incomplete, 422, "JOB_SEEKER_PROFILE_LEVEL2_INCOMPLETE");
    assertThat(texts(body(incomplete).path("missing"), null)).containsExactly("SKILLS");

    givenSection(id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.JAVA));
    MockHttpServletResponse done =
        perform(
            post(BASE + "/job-seekers/me/onboarding-levels/2/completion"), seekerHeader(id), null);
    assertThat(done.getStatus()).as(done.getContentAsString()).isEqualTo(200);
    assertThat(body(done).path("level").asInt()).isEqualTo(2);
    assertThat(body(done).path("eligibleForMatching").asBoolean()).isTrue();
  }

  // ---------------------------------------------------------------- documents

  @Test
  @DisplayName(
      "AC-BC04-15 a PNG CV → 415 _UNSUPPORTED_FILE_TYPE, a 5 MB + 1 byte PDF → 413 _FILE_TOO_LARGE, both with allowedTypes and maxBytes from BC-03; a PDF → 201")
  void resumeUpload() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    MockHttpServletResponse png =
        mvc.perform(
                multipart(BASE + "/job-seekers/me/resume")
                    .file(
                        new MockMultipartFile(
                            "file", "cv.png", StubDocumentStore.PNG, new byte[64]))
                    .header(STUB_HEADER, seekerHeader(id)))
            .andReturn()
            .getResponse();
    MockHttpServletResponse big =
        mvc.perform(
                multipart(BASE + "/job-seekers/me/resume")
                    .file(
                        new MockMultipartFile(
                            "file",
                            "cv.pdf",
                            StubDocumentStore.PDF,
                            new byte[(int) StubDocumentStore.FIVE_MB + 1]))
                    .header(STUB_HEADER, seekerHeader(id)))
            .andReturn()
            .getResponse();
    MockHttpServletResponse ok =
        mvc.perform(
                multipart(BASE + "/job-seekers/me/resume")
                    .file(
                        new MockMultipartFile(
                            "file", "cv.pdf", StubDocumentStore.PDF, "%PDF-1.4 cv".getBytes()))
                    .header(STUB_HEADER, seekerHeader(id)))
            .andReturn()
            .getResponse();

    assertProblem(png, 415, "JOB_SEEKER_PROFILE_UNSUPPORTED_FILE_TYPE");
    assertThat(texts(body(png).path("allowedTypes"), null))
        .containsExactlyInAnyOrder(
            StubDocumentStore.PDF, StubDocumentStore.DOCX, StubDocumentStore.TXT);
    assertThat(body(png).path("maxBytes").asLong()).isEqualTo(StubDocumentStore.FIVE_MB);
    assertProblem(big, 413, "JOB_SEEKER_PROFILE_FILE_TOO_LARGE");
    assertThat(body(big).path("maxBytes").asLong()).isEqualTo(StubDocumentStore.FIVE_MB);
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(201);
    assertThat(body(ok).path("fileType").asText()).isEqualTo("PDF");
  }

  @Test
  @DisplayName("AC-BC04-41 GET /me/upload-rules returns the BC-03 types and limits per purpose")
  void uploadRules() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    MockHttpServletResponse response =
        perform(get(BASE + "/job-seekers/me/upload-rules"), seekerHeader(id), null);

    assertThat(response.getStatus()).isEqualTo(200);
    JsonNode body = body(response);
    assertThat(texts(body.path("resume").path("allowedTypes"), null))
        .containsExactlyInAnyOrder(
            StubDocumentStore.PDF, StubDocumentStore.DOCX, StubDocumentStore.TXT);
    assertThat(body.path("resume").path("maxBytes").asLong()).isEqualTo(StubDocumentStore.FIVE_MB);
    assertThat(texts(body.path("supplementary").path("allowedTypes"), null))
        .containsExactlyInAnyOrder(
            StubDocumentStore.PDF, StubDocumentStore.JPEG, StubDocumentStore.PNG);
  }

  // ---------------------------------------------------------------- privacy

  @Test
  @DisplayName(
      "AC-BC04-37 AC-BC04-50 PUT /me/public-link {enabled:true} → url and qrPayload; GET /public-profiles/{token} as guest → 200; unknown token → 404 _PUBLIC_LINK_NOT_FOUND; GET /candidate-profiles of a PRIVATE seeker → 404 _PROFILE_NOT_VISIBLE; as JOB_SEEKER → 403")
  void publicAndCandidateProfiles() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    MockHttpServletResponse link =
        perform(
            put(BASE + "/job-seekers/me/public-link"),
            seekerHeader(id),
            Map.of("enabled", true, "publicFields", List.of("NAME")));
    assertThat(link.getStatus()).as(link.getContentAsString()).isEqualTo(200);
    String url = body(link).path("url").asText();
    assertThat(url).startsWith(PUBLIC_BASE_URL + "/public-profiles/");
    assertThat(body(link).path("qrPayload").asText()).isEqualTo(url);
    String token = url.substring(url.lastIndexOf('/') + 1);

    MockHttpServletResponse page = perform(get(BASE + "/public-profiles/" + token), null, null);
    assertThat(page.getStatus()).as(page.getContentAsString()).isEqualTo(200);
    assertThat(page.getContentAsString()).doesNotContain("@example.ps").doesNotContain("FEMALE");
    assertProblem(
        perform(get(BASE + "/public-profiles/unknown-token"), null, null),
        404,
        "JOB_SEEKER_PROFILE_PUBLIC_LINK_NOT_FOUND");

    perform(
        put(BASE + "/job-seekers/me/visibility"),
        seekerHeader(id),
        Map.of("visibility", "PRIVATE"));
    assertProblem(
        perform(get(BASE + "/candidate-profiles/" + id.value()), employerHeader(), null),
        404,
        "JOB_SEEKER_PROFILE_PROFILE_NOT_VISIBLE");
    assertThat(
            perform(get(BASE + "/candidate-profiles/" + id.value()), seekerHeader(id), null)
                .getStatus())
        .isEqualTo(403);
  }

  // ---------------------------------------------------------------- lifecycle

  @Test
  @DisplayName(
      "AC-BC04-33 Q-BC04-PL-14 POST /me/deletion-request {confirmed:false} → 400 _NOT_CONFIRMED; {confirmed:true} → 202 {state: REQUESTED, acknowledgedContexts: []}; again → 409 _INVALID_TRANSITION")
  void deletionRequest() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    assertProblem(
        perform(
            post(BASE + "/job-seekers/me/deletion-request"),
            seekerHeader(id),
            Map.of("confirmed", false)),
        400,
        "JOB_SEEKER_PROFILE_NOT_CONFIRMED");
    MockHttpServletResponse accepted =
        perform(
            post(BASE + "/job-seekers/me/deletion-request"),
            seekerHeader(id),
            Map.of("confirmed", true));
    assertThat(accepted.getStatus()).as(accepted.getContentAsString()).isEqualTo(202);
    assertThat(body(accepted).path("state").asText()).isEqualTo("REQUESTED");
    assertThat(body(accepted).path("acknowledgedContexts").size()).isZero();
    assertProblem(
        perform(
            post(BASE + "/job-seekers/me/deletion-request"),
            seekerHeader(id),
            Map.of("confirmed", true)),
        409,
        "JOB_SEEKER_PROFILE_INVALID_TRANSITION");
  }

  @Test
  @DisplayName("AC-BC04-36 GET /me/data-export → 200 JSON attachment with the seeker's own data")
  void dataExport() throws Exception {
    String email = newEmail();
    JobSeekerId id = givenActiveSeeker(email, newMobile());

    MockHttpServletResponse response =
        perform(get(BASE + "/job-seekers/me/data-export"), seekerHeader(id), null);

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    assertThat(response.getContentType()).startsWith("application/json");
    assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("attachment");
    assertThat(response.getContentAsString()).contains(email).contains(id.value().toString());
  }

  @Test
  @DisplayName(
      "AC-BC04-55 GET /admin/account-deletions (package §12 path, not the Saga Catalog's /account-deletions): a STALLED deletion as ADMIN+MFA → 200 row with jobSeekerId, state, legalDeadlineAt, acknowledgedContexts, missingContexts, retryCount, lastRetryAt, escalatedAt and no personal-data keys; ADMIN without MFA → 403 COMMON_MFA_REQUIRED; JOB_SEEKER → 403 COMMON_FORBIDDEN; size=101 → 400 COMMON_VALIDATION_FAILED")
  void adminDeletions() throws Exception {
    String email = newEmail();
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker(email, newMobile()));
    givenAcks(id, EnumSet.of(PurgeContext.CVA));
    clock.advance(Duration.ofHours(72).plusMinutes(1));
    reconciler.run();
    String path = BASE + "/admin/account-deletions?state=STALLED&page=0&size=100";

    MockHttpServletResponse ok = perform(get(path), adminHeader(true), null);

    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    JsonNode row = null;
    for (JsonNode item : body(ok).path("items")) {
      if (item.path("jobSeekerId").asText().equals(id.value().toString())) {
        row = item;
      }
    }
    assertThat(row).as("STALLED row of %s in %s", id, ok.getContentAsString()).isNotNull();
    assertThat(row.path("state").asText()).isEqualTo("STALLED");
    assertThat(row.has("legalDeadlineAt")).isTrue();
    assertThat(row.has("deadlineAt")).isTrue();
    assertThat(row.has("escalatedAt")).isTrue();
    assertThat(row.path("lastRetryAt").isNull()).isFalse();
    assertThat(row.path("retryCount").asInt()).isEqualTo(1);
    assertThat(texts(row.path("acknowledgedContexts"), null)).containsExactly("CVA");
    assertThat(texts(row.path("missingContexts"), null))
        .containsExactlyInAnyOrder("MR", "JD", "ACT", "APP", "IAM", "DLS");
    assertThat(row.has("email")).isFalse();
    assertThat(row.has("firstName")).isFalse();
    assertThat(row.has("mobile")).isFalse();
    assertThat(ok.getContentAsString()).doesNotContain(email);
    assertProblem(perform(get(path), adminHeader(false), null), 403, "COMMON_MFA_REQUIRED");
    assertProblem(
        perform(get(path), seekerHeader(givenActiveSeeker()), null), 403, "COMMON_FORBIDDEN");
    assertProblem(
        perform(get(BASE + "/admin/account-deletions?page=0&size=101"), adminHeader(true), null),
        400,
        "COMMON_VALIDATION_FAILED");
  }
}
