package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.domain.model.CompanyDocumentType;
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

  private DocumentId givenDocument(Registered r) {
    return assertSuccess(
        commands.send(
            new UploadCompanyDocumentCommand(
                r.employerId(),
                CompanyDocumentType.REGISTRATION_CERTIFICATE,
                "Certificate",
                "application/pdf",
                64,
                new ByteArrayInputStream(new byte[64]),
                r.ownerActor())));
  }

  private static MockMultipartFile pdf() {
    return new MockMultipartFile("file", "c.pdf", "application/pdf", new byte[64]);
  }

  @Test
  @DisplayName(
      "AC-BC05-21 AC-BC05-02 OWNER on the document paths: multipart POST with type + displayName -> 201 CompanyDocumentView; GET …/url -> 200 {url, expiresAt}; DELETE -> 204")
  void ownerDocumentPaths() throws Exception {
    Registered r = registerActive(newCompanyId());
    String base = BASE + "/" + r.employerId().value() + "/documents";

    MockHttpServletResponse created =
        call(
            multipart(base)
                .file(pdf())
                .param("type", "VAT_CERTIFICATE")
                .param("displayName", "VAT certificate")
                .header(STUB_HEADER, owner(r)));
    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    assertThat(body(created).path("type").asText()).isEqualTo("VAT_CERTIFICATE");
    assertThat(body(created).path("displayName").asText()).isEqualTo("VAT certificate");
    String id = body(created).path("documentId").asText();

    MockHttpServletResponse url = call(get(base + "/" + id + "/url").header(STUB_HEADER, owner(r)));
    assertThat(url.getStatus()).as(url.getContentAsString()).isEqualTo(200);
    assertThat(body(url).path("url").asText()).contains(id);
    assertThat(body(url).path("expiresAt").asText()).isNotBlank();

    assertThat(call(delete(base + "/" + id).header(STUB_HEADER, owner(r))).getStatus())
        .isEqualTo(204);
  }

  @Test
  @DisplayName(
      "AC-BC05-22 Q-BC05-P14 every /documents path refuses RECRUITER and JOB_SEEKER with 403 (GET …/url _FORBIDDEN; POST/PUT/DELETE _NOT_OWNER for the RECRUITER) and the guest with 401; nothing is stored or deleted")
  void documentPathsRefuseNonOwners() throws Exception {
    Registered r = registerActive(newCompanyId());
    DocumentId doc = givenDocument(r);
    String recruiter = stubUser(recruiterOf(r), "EMPLOYER_RECRUITER", false);
    String seeker = stubUser(new UserAccountId(UUID.randomUUID()), "JOB_SEEKER", false);
    String base = BASE + "/" + r.employerId().value() + "/documents";
    String one = base + "/" + doc.value();
    dls.reset();

    assertProblem(
        call(get(one + "/url").header(STUB_HEADER, recruiter)), 403, "EMPLOYER_FORBIDDEN");
    assertProblem(
        call(
            multipart(base)
                .file(pdf())
                .param("type", "OTHER")
                .param("displayName", "x")
                .header(STUB_HEADER, recruiter)),
        403,
        "EMPLOYER_NOT_OWNER");
    assertProblem(
        call(multipart(HttpMethod.PUT, one).file(pdf()).header(STUB_HEADER, recruiter)),
        403,
        "EMPLOYER_NOT_OWNER");
    assertProblem(call(delete(one).header(STUB_HEADER, recruiter)), 403, "EMPLOYER_NOT_OWNER");

    assertThat(call(get(one + "/url").header(STUB_HEADER, seeker)).getStatus()).isEqualTo(403);
    assertThat(
            call(multipart(base)
                    .file(pdf())
                    .param("type", "OTHER")
                    .param("displayName", "x")
                    .header(STUB_HEADER, seeker))
                .getStatus())
        .isEqualTo(403);
    assertThat(
            call(multipart(HttpMethod.PUT, one).file(pdf()).header(STUB_HEADER, seeker))
                .getStatus())
        .isEqualTo(403);
    assertThat(call(delete(one).header(STUB_HEADER, seeker)).getStatus()).isEqualTo(403);

    assertThat(call(get(one + "/url")).getStatus()).isEqualTo(401);
    assertThat(
            call(multipart(base).file(pdf()).param("type", "OTHER").param("displayName", "x"))
                .getStatus())
        .isEqualTo(401);
    assertThat(call(multipart(HttpMethod.PUT, one).file(pdf())).getStatus()).isEqualTo(401);
    assertThat(call(delete(one)).getStatus()).isEqualTo(401);

    assertThat(dls.requests()).isEmpty();
    assertThat(dls.deleted()).isEmpty();
    assertThat(dls.signedTtls()).isEmpty();
  }

  @Test
  @DisplayName(
      "B-1 INV-04 INV-12 the OWNER of employer B on employer A over REST: PUT profile, PUT step-2, PUT logo, POST images, POST documents, DELETE document, POST members, DELETE member, POST verification-requests -> 403 EMPLOYER_NOT_OWNER; A unchanged")
  void ownerOfAnotherEmployerRefused() throws Exception {
    Registered a = registerActive(newCompanyId());
    DocumentId doc = givenDocument(a);
    UserAccountId recruiter = recruiterOf(a);
    Registered b = registerActive(newCompanyId());
    String other = owner(b);
    String base = BASE + "/" + a.employerId().value();
    String profile =
        "{\"name\":\"Hijacked\",\"industryCode\":\""
            + FakeUpstreamTaxonomyReader.INDUSTRY
            + "\",\"companySizeCode\":\""
            + FakeUpstreamTaxonomyReader.SIZE
            + "\"}";
    String step2 =
        "{\"website\":\"https://evil.test\",\"industryCode\":\""
            + FakeUpstreamTaxonomyReader.INDUSTRY
            + "\",\"companySizeCode\":\""
            + FakeUpstreamTaxonomyReader.SIZE
            + "\",\"address\":{\"governorate\":\"Gaza\",\"locality\":\"Rimal\",\"line\":\"1\"},"
            + "\"description\":{\"text\":\"x\",\"language\":\"en\"}}";
    long outboxBefore =
        count(
            "SELECT count(*) FROM employer.outbox WHERE aggregate_id = ?",
            a.employerId().value().toString());
    dls.reset();
    iam.reset();

    List<RequestBuilder> writes =
        List.of(
            put(base + "/profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content(profile)
                .header(STUB_HEADER, other),
            put(base + "/registration/step-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(step2)
                .header(STUB_HEADER, other),
            multipart(HttpMethod.PUT, base + "/logo")
                .file(new MockMultipartFile("file", "l.png", "image/png", new byte[64]))
                .header(STUB_HEADER, other),
            multipart(base + "/images")
                .file(new MockMultipartFile("file", "i.png", "image/png", new byte[64]))
                .header(STUB_HEADER, other),
            multipart(base + "/documents")
                .file(pdf())
                .param("type", "OTHER")
                .param("displayName", "x")
                .header(STUB_HEADER, other),
            delete(base + "/documents/" + doc.value()).header(STUB_HEADER, other),
            post(base + "/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userAccountId\":\"" + UUID.randomUUID() + "\",\"role\":\"OWNER\"}")
                .header(STUB_HEADER, other),
            delete(base + "/members/" + recruiter.value()).header(STUB_HEADER, other),
            post(base + "/verification-requests").header(STUB_HEADER, other));
    for (RequestBuilder w : writes) {
      assertProblem(call(w), 403, "EMPLOYER_NOT_OWNER");
    }

    assertThat(employerColumn(a.employerId(), "name")).isEqualTo("Acme " + a.companyId());
    assertThat(employerColumn(a.employerId(), "logo_document_id")).isNull();
    assertThat(
            count(
                "SELECT count(*) FROM employer.employer_membership WHERE employer_id = ?",
                a.employerId().value()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM employer.company_document WHERE employer_id = ?",
                a.employerId().value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM employer.outbox WHERE aggregate_id = ?",
                a.employerId().value().toString()))
        .isEqualTo(outboxBefore);
    assertThat(dls.requests()).isEmpty();
    assertThat(dls.deleted()).isEmpty();
    assertThat(iam.calls()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §12 POST verification-requests by the OWNER of an UNVERIFIED employer -> 202 {verificationStatus PENDING, requestState AUTO_CHECK_PENDING}; DELETE members: the only OWNER -> 409 EMPLOYER_LAST_OWNER, a non-member -> 404 EMPLOYER_NOT_MEMBER")
  void reverificationAndMemberDeleteStatuses() throws Exception {
    Registered r = registerManualReview(newCompanyId());
    assertSuccess(
        officer.reject(r.employerId(), new UserAccountId(UUID.randomUUID()), "docs invalid"));
    String base = BASE + "/" + r.employerId().value();

    MockHttpServletResponse accepted =
        call(post(base + "/verification-requests").header(STUB_HEADER, owner(r)));
    assertThat(accepted.getStatus()).as(accepted.getContentAsString()).isEqualTo(202);
    assertThat(body(accepted).path("verificationStatus").asText()).isEqualTo("PENDING");
    assertThat(body(accepted).path("requestState").asText()).isEqualTo("AUTO_CHECK_PENDING");

    assertProblem(
        call(delete(base + "/members/" + r.owner().value()).header(STUB_HEADER, owner(r))),
        409,
        "EMPLOYER_LAST_OWNER");
    assertProblem(
        call(delete(base + "/members/" + UUID.randomUUID()).header(STUB_HEADER, owner(r))),
        404,
        "EMPLOYER_NOT_MEMBER");
  }
}
