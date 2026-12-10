package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.jobsite.employer.integration.support.FakeUpstreamTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;

/** Package §12 REST endpoints with the real filter chain (stub security, Foundations §8.2). */
class RestEndpointsIT extends EmployerIntegrationTest {

  private static final String BASE = "/api/v1/employers";

  private MockHttpServletResponse call(RequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  private String registrationJson(String companyId, String companyName) {
    return "{"
        + (companyName == null ? "" : "\"companyName\":\"" + companyName + "\",")
        + "\"email\":\""
        + companyId.toLowerCase(Locale.ROOT)
        + "@rest.test\","
        + "\"mobile\":\""
        + newMobile()
        + "\","
        + "\"companyId\":\""
        + companyId
        + "\","
        + "\"registrationNumber\":\"R"
        + companyId
        + "\","
        + "\"password\":\""
        + PASSWORD
        + "\","
        + "\"preferredLanguage\":\"en\"}";
  }

  private String owner(Registered r) {
    return stubUser(r.owner(), "EMPLOYER_OWNER", false);
  }

  private UserAccountId recruiterOf(Registered r) {
    UserAccountId u = new UserAccountId(UUID.randomUUID());
    assertSuccess(
        commands.send(
            new AddMemberCommand(r.employerId(), u, MembershipRole.RECRUITER, r.ownerActor())));
    return u;
  }

  @Test
  @DisplayName(
      "AC-BC05-01 AC-BC05-03 POST /employers: 201 {employerId, status, registrationStep}; duplicate company ID -> 409 EMPLOYER_COMPANY_ID_TAKEN with contactUrl and recoveryUrl (Q-BC05-P20); missing companyName -> 400")
  void register() throws Exception {
    String companyId = newCompanyId();

    MockHttpServletResponse created =
        call(
            post(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(companyId, "Rest Co")));

    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    JsonNode body = body(created);
    assertThat(UUID.fromString(body.path("employerId").asText())).isNotNull();
    assertThat(body.path("status").asText()).isEqualTo("PENDING_ACTIVATION");
    assertThat(body.path("registrationStep").asText()).isEqualTo("STEP_1_DONE");

    MockHttpServletResponse duplicate =
        call(
            post(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(companyId, "Copy Co")));
    assertProblem(duplicate, 409, "EMPLOYER_COMPANY_ID_TAKEN");
    assertThat(body(duplicate).path("contactUrl").asText()).isNotBlank();
    assertThat(body(duplicate).path("recoveryUrl").asText()).isNotBlank();

    MockHttpServletResponse missing =
        call(
            post(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(newCompanyId(), null)));
    assertThat(missing.getStatus()).as(missing.getContentAsString()).isEqualTo(400);
  }

  @Test
  @DisplayName(
      "AC-BC05-02 AC-BC05-10 AC-BC05-32 PUT step-2 by the OWNER -> 200; GET /me 200 for members, 404 EMPLOYER_NOT_MEMBER otherwise; GET verification -> {PENDING, AUTO_CHECK_PENDING, ...}; a RECRUITER PUT profile -> 403 EMPLOYER_NOT_OWNER")
  void profileAndVerification() throws Exception {
    Registered r = registerActive(newCompanyId());
    String step2 =
        "{\"website\":\"https://rest.test\",\"industryCode\":\""
            + FakeUpstreamTaxonomyReader.INDUSTRY
            + "\",\"companySizeCode\":\""
            + FakeUpstreamTaxonomyReader.SIZE
            + "\",\"address\":{\"governorate\":\"Hebron\",\"locality\":\"Dura\",\"line\":\"Main 3\"},"
            + "\"description\":{\"text\":\"About us\",\"language\":\"en\"}}";

    MockHttpServletResponse saved =
        call(
            put(BASE + "/" + r.employerId().value() + "/registration/step-2")
                .header(STUB_HEADER, owner(r))
                .contentType(MediaType.APPLICATION_JSON)
                .content(step2));
    assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);

    assertThat(call(get(BASE + "/me").header(STUB_HEADER, owner(r))).getStatus()).isEqualTo(200);
    assertProblem(
        call(
            get(BASE + "/me")
                .header(
                    STUB_HEADER,
                    stubUser(new UserAccountId(UUID.randomUUID()), "EMPLOYER_OWNER", false))),
        404,
        "EMPLOYER_NOT_MEMBER");

    MockHttpServletResponse verification =
        call(
            get(BASE + "/" + r.employerId().value() + "/verification")
                .header(STUB_HEADER, owner(r)));
    assertThat(verification.getStatus()).as(verification.getContentAsString()).isEqualTo(200);
    assertThat(body(verification).path("verificationStatus").asText()).isEqualTo("PENDING");
    assertThat(body(verification).path("requestState").asText()).isEqualTo("AUTO_CHECK_PENDING");
    assertThat(body(verification).path("nextStepMessageKey").asText())
        .isEqualTo("verification.auto-check");
    assertProblem(
        call(
            get(BASE + "/" + r.employerId().value() + "/verification")
                .header(
                    STUB_HEADER,
                    stubUser(new UserAccountId(UUID.randomUUID()), "EMPLOYER_OWNER", false))),
        403,
        "EMPLOYER_NOT_MEMBER");

    MockHttpServletResponse reopen =
        call(
            post(BASE + "/" + r.employerId().value() + "/verification-requests")
                .header(STUB_HEADER, owner(r)));
    assertProblem(reopen, 409, "EMPLOYER_VERIFICATION_OPEN_EXISTS");

    UserAccountId recruiter = recruiterOf(r);
    String update =
        "{\"name\":\"Hacked\",\"industryCode\":\""
            + FakeUpstreamTaxonomyReader.INDUSTRY
            + "\",\"companySizeCode\":\""
            + FakeUpstreamTaxonomyReader.SIZE
            + "\"}";
    assertProblem(
        call(
            put(BASE + "/" + r.employerId().value() + "/profile")
                .header(STUB_HEADER, stubUser(recruiter, "EMPLOYER_RECRUITER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(update)),
        403,
        "EMPLOYER_NOT_OWNER");

    MockHttpServletResponse profile = call(get(BASE + "/" + r.employerId().value() + "/profile"));
    assertThat(profile.getStatus()).as(profile.getContentAsString()).isEqualTo(200);
    assertThat(body(profile).path("verifiedBadge").asBoolean(true)).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC05-19 P3-HTTP-STATUS logo upload: GIF -> 415 EMPLOYER_UNSUPPORTED_FILE_TYPE, 3 MB PNG -> 413 EMPLOYER_FILE_TOO_LARGE, both with allowedTypes and maxBytes from BC-03; GET /employers/upload-rules exposes the BC-03 values + image maxCount 10")
  void uploadRulesAndErrors() throws Exception {
    Registered r = registerActive(newCompanyId());
    String logo = BASE + "/" + r.employerId().value() + "/logo";

    MockHttpServletResponse gif =
        call(
            multipart(HttpMethod.PUT, logo)
                .file(new MockMultipartFile("file", "logo.gif", "image/gif", new byte[64]))
                .header(STUB_HEADER, owner(r)));
    assertProblem(gif, 415, "EMPLOYER_UNSUPPORTED_FILE_TYPE");
    assertThat(body(gif).path("allowedTypes").toString()).contains("image/png");
    assertThat(body(gif).path("maxBytes").asLong()).isEqualTo(2L * 1024 * 1024);

    MockHttpServletResponse large =
        call(
            multipart(HttpMethod.PUT, logo)
                .file(
                    new MockMultipartFile(
                        "file", "logo.png", "image/png", new byte[3 * 1024 * 1024]))
                .header(STUB_HEADER, owner(r)));
    assertProblem(large, 413, "EMPLOYER_FILE_TOO_LARGE");
    assertThat(body(large).path("maxBytes").asLong()).isEqualTo(2L * 1024 * 1024);

    MockHttpServletResponse rules = call(get(BASE + "/upload-rules"));
    assertThat(rules.getStatus()).as(rules.getContentAsString()).isEqualTo(200);
    JsonNode json = body(rules);
    assertThat(json.path("logo").path("maxBytes").asLong()).isEqualTo(2L * 1024 * 1024);
    assertThat(json.path("image").path("maxCount").asInt()).isEqualTo(10);
    assertThat(json.path("document").path("maxBytes").asLong()).isEqualTo(5L * 1024 * 1024);
    assertThat(json.path("document").path("allowedTypes").toString()).contains("application/pdf");
  }

  @Test
  @DisplayName(
      "AC-BC05-22 Q-BC05-P14 GET /documents: OWNER, ADMIN (MFA) and VERIFICATION_OFFICER (MFA) -> 200; RECRUITER -> 403 EMPLOYER_FORBIDDEN; JOB_SEEKER -> 403; guest -> 401")
  void documentRoleMatrix() throws Exception {
    Registered r = registerActive(newCompanyId());
    UserAccountId recruiter = recruiterOf(r);
    String path = BASE + "/" + r.employerId().value() + "/documents";
    UserAccountId staff = new UserAccountId(UUID.randomUUID());

    assertThat(call(get(path).header(STUB_HEADER, owner(r))).getStatus()).isEqualTo(200);
    assertThat(call(get(path).header(STUB_HEADER, stubUser(staff, "ADMIN", true))).getStatus())
        .isEqualTo(200);
    assertThat(
            call(get(path).header(STUB_HEADER, stubUser(staff, "VERIFICATION_OFFICER", true)))
                .getStatus())
        .isEqualTo(200);
    assertProblem(
        call(get(path).header(STUB_HEADER, stubUser(recruiter, "EMPLOYER_RECRUITER", false))),
        403,
        "EMPLOYER_FORBIDDEN");
    assertThat(
            call(get(path)
                    .header(
                        STUB_HEADER,
                        stubUser(new UserAccountId(UUID.randomUUID()), "JOB_SEEKER", false)))
                .getStatus())
        .isEqualTo(403);
    assertThat(call(get(path)).getStatus()).isEqualTo(401);
  }

  @Test
  @DisplayName(
      "package §12 P3-HTTP-STATUS POST /members: IAM ROLE_NOT_ASSIGNABLE -> 422 EMPLOYER_MEMBER_NOT_ELIGIBLE; success -> 201")
  void addMemberStatuses() throws Exception {
    Registered r = registerActive(newCompanyId());
    String path = BASE + "/" + r.employerId().value() + "/members";
    iam.failGrant(Error.validation("IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE", "seeker account"));

    assertProblem(
        call(
            post(path)
                .header(STUB_HEADER, owner(r))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"userAccountId\":\"" + UUID.randomUUID() + "\",\"role\":\"RECRUITER\"}")),
        422,
        "EMPLOYER_MEMBER_NOT_ELIGIBLE");

    iam.failGrant(null);
    MockHttpServletResponse ok =
        call(
            post(path)
                .header(STUB_HEADER, owner(r))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"userAccountId\":\"" + UUID.randomUUID() + "\",\"role\":\"RECRUITER\"}"));
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(201);
  }
}
