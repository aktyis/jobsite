package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.applicationtracking.integration.support.FakeUpstreamJobPostingReader;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The REST controllers of package §12 with the real filter chain and stub security: T-BC13-I07
 * (apply), I08 (employer status) and the other endpoints of the slices S2 and S3.
 */
class RestEndpointsIT extends ApplicationTrackingIntegrationTest {

  private static final String API = "/api/v1";
  private static final String APPLICATIONS = API + "/job-seekers/me/applications";
  private static final String EMPLOYER_APPLICATIONS = API + "/employer-applications";

  private final EmployerId employer = newEmployer();
  private final JobSeekerId seeker = newSeeker();

  private MockHttpServletResponse call(MockHttpServletRequestBuilder request, String stub)
      throws Exception {
    if (stub != null) {
      request = request.header(STUB_HEADER, stub);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
    return request.contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private String seekerStub(JobSeekerId s) {
    return stubUser(s.value(), "JOB_SEEKER");
  }

  private String applyBody(JobPostingId job) {
    return "{\"jobPostingId\":\"" + job.value() + "\"}";
  }

  // ------------------------------------------------------------------ I07

  @Test
  @DisplayName(
      "T-BC13-I07 AC-BC13-02 AC-BC13-04 POST apply: 201 with Location /api/v1/job-seekers/me/applications/{id} and outcome SUBMITTED; the same call again 409 APPLICATION_TRACKING_ALREADY_APPLIED; a partner job 200 REDIRECT_TO_PARTNER with the backlink and no row")
  void applyEndpoint() throws Exception {
    JobPostingId job = givenJob(employer);
    givenProfile(seeker);
    JobPostingId partner = newJob();
    URI backlink = URI.create("https://partner.example/jobs/rest");
    jobsUpstream.put(
        FakeUpstreamJobPostingReader.view(partner, "ACTIVE", "PARTNER", null, backlink, "P", "EN"));

    MockHttpServletResponse created =
        call(json(post(APPLICATIONS), applyBody(job)), seekerStub(seeker));

    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    JsonNode createdBody = body(created);
    assertThat(createdBody.path("outcome").asText()).isEqualTo("SUBMITTED");
    String applicationId = createdBody.path("applicationId").asText();
    assertThat(created.getHeader("Location"))
        .endsWith("/api/v1/job-seekers/me/applications/" + applicationId);
    assertProblem(
        call(json(post(APPLICATIONS), applyBody(job)), seekerStub(seeker)),
        409,
        "APPLICATION_TRACKING_ALREADY_APPLIED");

    MockHttpServletResponse redirect =
        call(json(post(APPLICATIONS), applyBody(partner)), seekerStub(seeker));

    assertThat(redirect.getStatus()).isEqualTo(200);
    assertThat(body(redirect).path("outcome").asText()).isEqualTo("REDIRECT_TO_PARTNER");
    assertThat(body(redirect).path("redirectUrl").asText()).isEqualTo(backlink.toString());
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-I07 apply errors are problem+json with the package codes: no credentials 401 COMMON_UNAUTHENTICATED; an employer role 403 COMMON_FORBIDDEN; a missing jobPostingId 400 COMMON_VALIDATION_FAILED; an unknown job 404 APPLICATION_TRACKING_JOB_NOT_FOUND; a paused job 409 _JOB_NOT_OPEN; no profile 409 _PROFILE_NOT_FOUND; a BC-04 outage 503 _UPSTREAM_UNAVAILABLE")
  void applyErrors() throws Exception {
    JobPostingId job = givenJob(employer);
    JobPostingId paused = newJob();
    jobsUpstream.put(
        FakeUpstreamJobPostingReader.view(paused, "PAUSED", "EMPLOYER", employer, null, "P", "EN"));

    assertProblem(
        call(json(post(APPLICATIONS), applyBody(job)), null), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(
            json(post(APPLICATIONS), applyBody(job)),
            stubUser(member(employer, "OWNER"), "EMPLOYER_OWNER")),
        403,
        "COMMON_FORBIDDEN");
    assertProblem(
        call(json(post(APPLICATIONS), "{}"), seekerStub(seeker)), 400, "COMMON_VALIDATION_FAILED");
    assertProblem(
        call(json(post(APPLICATIONS), applyBody(newJob())), seekerStub(seeker)),
        404,
        "APPLICATION_TRACKING_JOB_NOT_FOUND");
    assertProblem(
        call(json(post(APPLICATIONS), applyBody(paused)), seekerStub(seeker)),
        409,
        "APPLICATION_TRACKING_JOB_NOT_OPEN");
    assertProblem(
        call(json(post(APPLICATIONS), applyBody(job)), seekerStub(seeker)),
        409,
        "APPLICATION_TRACKING_PROFILE_NOT_FOUND");
    givenProfile(seeker);
    profilesUpstream.outage(true);
    assertProblem(
        call(json(post(APPLICATIONS), applyBody(job)), seekerStub(seeker)),
        503,
        "APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE");
  }

  // ------------------------------------------------------------------ seeker endpoints (S2)

  @Test
  @DisplayName(
      "T-BC13-A16 T-BC13-A12 seeker endpoints: GET list 200 with items (job title, status, employer name) and totalItems; GET one 200 with the history; another seeker's application 404 APPLICATION_TRACKING_NOT_FOUND; POST withdrawal 204, then 409 APPLICATION_TRACKING_INVALID_TRANSITION; an employer role 403")
  void seekerEndpoints() throws Exception {
    JobPostingId job = givenJob(employer, "Dashboard job");
    givenProfile(seeker);
    ApplicationId id = apply(seeker, job);
    String stub = seekerStub(seeker);

    MockHttpServletResponse list = call(get(APPLICATIONS + "?page=0&size=10"), stub);
    assertThat(list.getStatus()).as(list.getContentAsString()).isEqualTo(200);
    JsonNode page = body(list);
    assertThat(page.path("items")).hasSize(1);
    assertThat(page.path("totalItems").asInt()).isEqualTo(1);
    JsonNode item = page.path("items").get(0);
    assertThat(item.path("applicationId").asText()).isEqualTo(id.value().toString());
    assertThat(item.path("jobTitle").asText()).isEqualTo("Dashboard job");
    assertThat(item.path("status").asText()).isEqualTo("SUBMITTED");
    assertThat(item.path("employerName").asText()).startsWith("Employer ");

    MockHttpServletResponse one = call(get(APPLICATIONS + "/" + id.value()), stub);
    assertThat(one.getStatus()).as(one.getContentAsString()).isEqualTo(200);
    assertThat(body(one).path("history")).hasSize(1);
    assertProblem(
        call(get(APPLICATIONS + "/" + id.value()), seekerStub(newSeeker())),
        404,
        "APPLICATION_TRACKING_NOT_FOUND");
    assertProblem(
        call(get(APPLICATIONS), stubUser(member(employer, "OWNER"), "EMPLOYER_OWNER")),
        403,
        "COMMON_FORBIDDEN");
    assertProblem(call(get(APPLICATIONS), null), 401, "COMMON_UNAUTHENTICATED");

    assertThat(call(post(APPLICATIONS + "/" + id.value() + "/withdrawal"), stub).getStatus())
        .isEqualTo(204);
    assertProblem(
        call(post(APPLICATIONS + "/" + id.value() + "/withdrawal"), stub),
        409,
        "APPLICATION_TRACKING_INVALID_TRANSITION");
    assertProblem(
        call(post(APPLICATIONS + "/" + newJob().value() + "/withdrawal"), stub),
        404,
        "APPLICATION_TRACKING_NOT_FOUND");
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND status ="
                    + " 'WITHDRAWN'",
                id.value()))
        .isOne();
  }

  // ------------------------------------------------------------------ employer endpoints (S3)

  @Test
  @DisplayName(
      "T-BC13-I08 AC-BC13-09 PUT status: 204 for SUBMITTED to REJECTED by a member; 409 APPLICATION_TRACKING_INVALID_TRANSITION from the terminal status; 400 APPLICATION_TRACKING_INVALID_TARGET_STATUS for CLOSED; 404 APPLICATION_TRACKING_NOT_FOUND for a member of another employer; wrong role 403 COMMON_FORBIDDEN; no credentials 401")
  void employerStatusEndpoint() throws Exception {
    JobPostingId job = givenJob(employer);
    givenProfile(seeker);
    ApplicationId id = apply(seeker, job);
    UserAccountId recruiter = member(employer, "RECRUITER");
    String recruiterStub = stubUser(recruiter, "EMPLOYER_RECRUITER");
    String other = stubUser(member(newEmployer(), "RECRUITER"), "EMPLOYER_RECRUITER");
    String url = EMPLOYER_APPLICATIONS + "/" + id.value() + "/status";

    assertProblem(
        call(json(put(url), "{\"status\":\"REJECTED\"}"), other),
        404,
        "APPLICATION_TRACKING_NOT_FOUND");
    assertProblem(
        call(json(put(url), "{\"status\":\"CLOSED\"}"), recruiterStub),
        400,
        "APPLICATION_TRACKING_INVALID_TARGET_STATUS");
    assertProblem(
        call(json(put(url), "{\"status\":\"REJECTED\"}"), seekerStub(seeker)),
        403,
        "COMMON_FORBIDDEN");
    assertProblem(
        call(json(put(url), "{\"status\":\"REJECTED\"}"), null), 401, "COMMON_UNAUTHENTICATED");
    assertThat(call(json(put(url), "{\"status\":\"REJECTED\"}"), recruiterStub).getStatus())
        .isEqualTo(204);
    assertProblem(
        call(json(put(url), "{\"status\":\"SHORTLISTED\"}"), recruiterStub),
        409,
        "APPLICATION_TRACKING_INVALID_TRANSITION");

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND status ="
                    + " 'REJECTED'",
                id.value()))
        .isOne();
    assertThat(outboxCount("ApplicationStatusChanged", id.value().toString()))
        .as("only the successful change is published")
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A19 T-BC13-A09 AC-BC13-14 POST open: 200 with the profile snapshot as a JSON object, a resumeUrl (CV link) and status VIEWED, and no name, email or mobile field anywhere in the response; another employer's member gets 404; a deleted CV gives 200 without resumeUrl")
  void employerOpenEndpoint() throws Exception {
    JobPostingId job = givenJob(employer);
    DocumentId cv = givenProfile(seeker);
    ApplicationId id = apply(seeker, job);
    String recruiterStub = stubUser(member(employer, "RECRUITER"), "EMPLOYER_RECRUITER");
    String other = stubUser(member(newEmployer(), "OWNER"), "EMPLOYER_OWNER");
    String url = EMPLOYER_APPLICATIONS + "/" + id.value() + "/open";

    assertProblem(call(post(url), other), 404, "APPLICATION_TRACKING_NOT_FOUND");
    MockHttpServletResponse ok = call(post(url), recruiterStub);

    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    JsonNode detail = body(ok);
    assertThat(detail.path("status").asText()).isEqualTo("VIEWED");
    assertThat(detail.path("profileSnapshot").isObject()).isTrue();
    assertThat(detail.path("resumeUrl").asText()).contains("/cv/" + cv.value());
    assertThat(allFieldNames(detail))
        .noneMatch(
            n -> List.of("name", "email", "mobile", "phone", "gender").contains(n.toLowerCase()));
    assertThat(documentsUpstream.calls().stream().map(c -> c.ttl().toMinutes()).distinct().toList())
        .containsExactly(5L);

    DocumentId deleted = newDocument();
    JobSeekerId second = newSeeker();
    profilesUpstream.put(
        org.jobsite.applicationtracking.integration.support.FakeUpstreamSeekerProfileReader.profile(
            second, "ACTIVE", 1L, deleted));
    ApplicationId secondApplication = apply(second, job);

    MockHttpServletResponse withoutCv =
        call(
            post(EMPLOYER_APPLICATIONS + "/" + secondApplication.value() + "/open"), recruiterStub);

    assertThat(withoutCv.getStatus()).isEqualTo(200);
    assertThat(body(withoutCv).path("status").asText()).isEqualTo("VIEWED");
    assertThat(body(withoutCv).hasNonNull("resumeUrl")).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC13-A17 GET employer-applications: 200 with the employer's applications (filter jobPostingId and status), no application of another employer; 403 APPLICATION_TRACKING_NOT_EMPLOYER_MEMBER without a membership; 400 for a bad status value; a seeker 403 COMMON_FORBIDDEN")
  void employerListEndpoint() throws Exception {
    JobPostingId job = givenJob(employer);
    JobPostingId otherJob = givenJob(newEmployer());
    givenProfile(seeker);
    ApplicationId mine = apply(seeker, job);
    JobSeekerId s2 = newSeeker();
    givenProfile(s2);
    apply(s2, otherJob);
    UserAccountId recruiter = member(employer, "RECRUITER");
    String stub = stubUser(recruiter, "EMPLOYER_RECRUITER");
    UserAccountId noMembership = new UserAccountId(java.util.UUID.randomUUID());

    MockHttpServletResponse all = call(get(EMPLOYER_APPLICATIONS + "?page=0&size=10"), stub);
    MockHttpServletResponse filtered =
        call(
            get(EMPLOYER_APPLICATIONS + "?jobPostingId=" + job.value() + "&status=SUBMITTED"),
            stub);
    MockHttpServletResponse none =
        call(get(EMPLOYER_APPLICATIONS + "?jobPostingId=" + job.value() + "&status=VIEWED"), stub);

    assertThat(all.getStatus()).as(all.getContentAsString()).isEqualTo(200);
    List<String> ids = new ArrayList<>();
    body(all).path("items").forEach(n -> ids.add(n.path("applicationId").asText()));
    assertThat(ids).containsExactly(mine.value().toString());
    assertThat(body(all).path("items").get(0).path("jobSeekerId").asText())
        .isEqualTo(seeker.value().toString());
    assertThat(body(filtered).path("items")).hasSize(1);
    assertThat(body(none).path("items")).isEmpty();
    assertProblem(
        call(get(EMPLOYER_APPLICATIONS), stubUser(noMembership, "EMPLOYER_RECRUITER")),
        403,
        "APPLICATION_TRACKING_NOT_EMPLOYER_MEMBER");
    assertThat(call(get(EMPLOYER_APPLICATIONS + "?status=BANANA"), stub).getStatus())
        .isEqualTo(400);
    assertProblem(call(get(EMPLOYER_APPLICATIONS), seekerStub(seeker)), 403, "COMMON_FORBIDDEN");
    assertProblem(call(get(EMPLOYER_APPLICATIONS), null), 401, "COMMON_UNAUTHENTICATED");
  }

  private static List<String> allFieldNames(JsonNode node) {
    List<String> names = new ArrayList<>();
    node.fieldNames().forEachRemaining(names::add);
    node.forEach(child -> names.addAll(allFieldNames(child)));
    return names;
  }
}
