package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The REST controllers of package §12 with the real filter chain and stub security: T-BC11-I05,
 * I11, I12, I13, I16 and the adapter case T-BC11-A44 (BC-05 membership mapping, seen through the
 * endpoints).
 */
class RestEndpointsIT extends MatchingIntegrationTest {

  private static final String API = "/api/v1";

  private final EmployerId employer = newEmployer();
  private final JobPostingId job = newJob();
  private final JobSeekerId seeker = newSeeker();
  private UserAccountId owner;
  private String ownerStub;

  private void givenCandidate() {
    owner = member(employer, "OWNER");
    ownerStub = stubUser(owner, "EMPLOYER_OWNER");
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
  }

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

  @Test
  @DisplayName(
      "T-BC11-I11 GET candidates: the owner gets 200 and the ranked card (no name or contact fields); a member of another employer gets 403 MATCHING_NOT_JOB_OWNER; no user 401 COMMON_UNAUTHENTICATED; a job seeker 403 COMMON_FORBIDDEN; an unknown job 404 MATCHING_JOB_NOT_FOUND; every error is problem+json with a code")
  void candidatesEndpoint() throws Exception {
    givenCandidate();
    String url = API + "/job-postings/" + job.value() + "/candidates?page=0&size=20";
    String other = stubUser(member(newEmployer(), "OWNER"), "EMPLOYER_OWNER");

    MockHttpServletResponse ok = call(get(url), ownerStub);

    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    JsonNode page = body(ok);
    assertThat(page.path("items")).hasSize(1);
    JsonNode card = page.path("items").get(0);
    assertThat(card.path("jobSeekerId").asText()).isEqualTo(seeker.value().toString());
    assertThat(card.path("matchPercentage").asInt()).isEqualTo(100);
    assertThat(card.fieldNames())
        .toIterable()
        .noneMatch(n ->
            n.toLowerCase().contains("name")
                || n.toLowerCase().contains("email")
                || n.toLowerCase().contains("phone"));
    assertProblem(call(get(url), other), 403, "MATCHING_NOT_JOB_OWNER");
    assertProblem(call(get(url), null), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(get(url), stubUser(seeker.value(), "JOB_SEEKER", false)), 403, "COMMON_FORBIDDEN");
    assertProblem(
        call(get(API + "/job-postings/" + newJob().value() + "/candidates"), ownerStub),
        404,
        "MATCHING_JOB_NOT_FOUND");
    MockHttpServletResponse fit =
        call(
            get(API + "/job-postings/" + job.value() + "/candidates/" + seeker.value()), ownerStub);
    assertThat(fit.getStatus()).isEqualTo(200);
    assertThat(body(fit).path("jobSeekerId").asText()).isEqualTo(seeker.value().toString());
  }

  @Test
  @DisplayName(
      "T-BC11-I11 shortlist: GET 200; POST entries 201 with a Location, again 409 MATCHING_ALREADY_ON_SHORTLIST; a missing jobSeekerId is 400 COMMON_VALIDATION_FAILED; DELETE 204, again 404 MATCHING_NOT_ON_SHORTLIST")
  void shortlistEndpoints() throws Exception {
    givenCandidate();
    String base = API + "/job-postings/" + job.value() + "/shortlist";

    MockHttpServletResponse list = call(get(base), ownerStub);
    assertThat(list.getStatus()).isEqualTo(200);
    assertThat(body(list).path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(body(list).path("entries")).hasSize(1);
    assertThat(body(list).path("activeView").asBoolean()).isTrue();

    MockHttpServletResponse added =
        call(
            json(post(base + "/entries"), "{\"jobSeekerId\":\"" + seeker.value() + "\"}"),
            ownerStub);
    assertThat(added.getStatus()).as(added.getContentAsString()).isEqualTo(201);
    assertThat(added.getHeader("Location")).endsWith("/entries/" + seeker.value());
    assertProblem(
        call(
            json(post(base + "/entries"), "{\"jobSeekerId\":\"" + seeker.value() + "\"}"),
            ownerStub),
        409,
        "MATCHING_ALREADY_ON_SHORTLIST");
    assertProblem(
        call(json(post(base + "/entries"), "{}"), ownerStub), 400, "COMMON_VALIDATION_FAILED");
    assertProblem(
        call(
            json(post(base + "/entries"), "{\"jobSeekerId\":\"" + newSeeker().value() + "\"}"),
            ownerStub),
        404,
        "MATCHING_CANDIDATE_NOT_FOUND");

    assertThat(call(delete(base + "/entries/" + seeker.value()), ownerStub).getStatus())
        .isEqualTo(204);
    assertProblem(
        call(delete(base + "/entries/" + seeker.value()), ownerStub),
        404,
        "MATCHING_NOT_ON_SHORTLIST");
  }

  @Test
  @DisplayName(
      "T-BC11-A44 XR-19 the BC-05 membership mapped by the adapter: RECRUITER can shortlist (201), a member whose role is VIEWER and a user without any membership get 403 MATCHING_NOT_EMPLOYER_MEMBER")
  void membershipAdapterMapping() throws Exception {
    givenCandidate();
    String url = API + "/job-postings/" + job.value() + "/shortlist/entries";
    String body = "{\"jobSeekerId\":\"" + seeker.value() + "\"}";
    UserAccountId recruiter = member(employer, "RECRUITER");
    UserAccountId viewer = member(employer, "VIEWER");

    assertProblem(
        call(json(post(url), body), stubUser(viewer, "EMPLOYER_RECRUITER")),
        403,
        "MATCHING_NOT_EMPLOYER_MEMBER");
    assertProblem(
        call(json(post(url), body), stubUser(new UserAccountId(newId()), "EMPLOYER_RECRUITER")),
        403,
        "MATCHING_NOT_EMPLOYER_MEMBER");
    assertThat(call(json(post(url), body), stubUser(recruiter, "EMPLOYER_RECRUITER")).getStatus())
        .isEqualTo(201);
  }

  @Test
  @DisplayName(
      "T-BC11-I12 POST /candidate-searches with availability is 400 MATCHING_AVAILABILITY_NOT_SUPPORTED and writes no outbox row")
  void searchWithAvailabilityIsRejected() throws Exception {
    givenCandidate();
    long before = outboxCount("CandidateSearchPerformed", employer.value().toString());

    MockHttpServletResponse r =
        call(
            json(
                post(API + "/candidate-searches"),
                "{\"skillCodes\":[\"S1\"],\"availability\":\"IMMEDIATE\"}"),
            ownerStub);

    assertProblem(r, 400, "MATCHING_AVAILABILITY_NOT_SUPPORTED");
    assertThat(outboxCount("CandidateSearchPerformed", employer.value().toString()))
        .isEqualTo(before);
  }

  @Test
  @DisplayName(
      "T-BC11-I16 INV-BC11-34 a valid POST /candidate-searches is 200 and commits one CandidateSearchPerformed outbox row (aggregate_type CandidateSearch, aggregate_id = employer) with the request; its payload has the result count and no seeker id")
  void searchWritesOneActivityRow() throws Exception {
    givenCandidate();
    long before = outboxCount("CandidateSearchPerformed", employer.value().toString());

    MockHttpServletResponse r =
        call(
            json(post(API + "/candidate-searches?page=0&size=10"), "{\"minYearsExperience\":5}"),
            ownerStub);

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    assertThat(body(r).path("items")).hasSize(1);
    assertThat(outboxCount("CandidateSearchPerformed", employer.value().toString()))
        .isEqualTo(before + 1);
    assertThat(
            jdbc.sql(
                    "SELECT aggregate_type FROM matching.outbox WHERE event_type ="
                        + " 'CandidateSearchPerformed' AND aggregate_id = ? ORDER BY position DESC LIMIT 1")
                .param(1, employer.value().toString())
                .query(String.class)
                .single())
        .isEqualTo("CandidateSearch");
    JsonNode payload = latestOutboxPayload("CandidateSearchPerformed", employer.value().toString());
    assertThat(payload.path("resultCount").asInt()).isEqualTo(1);
    assertThat(payload.toString()).doesNotContain(seeker.value().toString());
  }

  @Test
  @DisplayName(
      "T-BC11-I13 GET job-recommendations: a JOB_SEEKER gets 200 with the recommended job, an EMPLOYER_OWNER 403 COMMON_FORBIDDEN, no user 401; view and dismissal are 204, an unknown job 404 MATCHING_JOB_NOT_FOUND")
  void seekerEndpoints() throws Exception {
    givenCandidate();
    String url = API + "/job-seekers/me/job-recommendations";
    String seekerStub = stubUser(seeker.value(), "JOB_SEEKER", false);

    MockHttpServletResponse ok = call(get(url + "?page=0&size=10"), seekerStub);

    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    JsonNode first = body(ok).path("items").get(0);
    assertThat(first.path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(first.path("matchPercentage").asInt()).isEqualTo(100);
    assertProblem(call(get(url), ownerStub), 403, "COMMON_FORBIDDEN");
    assertProblem(call(get(url), null), 401, "COMMON_UNAUTHENTICATED");
    assertThat(call(post(url + "/" + job.value() + "/view"), seekerStub).getStatus())
        .isEqualTo(204);
    assertProblem(
        call(post(url + "/" + newJob().value() + "/view"), seekerStub),
        404,
        "MATCHING_JOB_NOT_FOUND");
    assertThat(call(post(url + "/" + job.value() + "/dismissal"), seekerStub).getStatus())
        .isEqualTo(204);
    assertThat(body(call(get(url + "?page=0&size=10"), seekerStub)).path("items")).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-I05 AC-BC11-32 POST talent-pool/members is 201 and the member row and the CandidateAddedToTalentPool outbox row are committed together; a duplicate is 409 and adds no second outbox row; GET lists the member")
  void talentPoolEndpoints() throws Exception {
    givenCandidate();
    String base = API + "/employers/me/talent-pool";
    long outboxBefore = outboxCount("CandidateAddedToTalentPool", employer.value().toString());

    MockHttpServletResponse created =
        call(
            json(post(base + "/members"), "{\"jobSeekerId\":\"" + seeker.value() + "\"}"),
            ownerStub);

    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    assertThat(created.getHeader("Location")).isNotBlank();
    assertThat(
            count(
                "SELECT count(*) FROM matching.talent_pool_member WHERE employer_id = ? AND job_seeker_id = ?",
                employer.value(),
                seeker.value()))
        .isOne();
    assertThat(outboxCount("CandidateAddedToTalentPool", employer.value().toString()))
        .isEqualTo(outboxBefore + 1);
    assertProblem(
        call(
            json(post(base + "/members"), "{\"jobSeekerId\":\"" + seeker.value() + "\"}"),
            ownerStub),
        409,
        "MATCHING_ALREADY_IN_TALENT_POOL");
    assertThat(outboxCount("CandidateAddedToTalentPool", employer.value().toString()))
        .isEqualTo(outboxBefore + 1);
    assertThat(body(call(get(base + "?page=0&size=10"), ownerStub)).path("items")).hasSize(1);
    assertThat(call(delete(base + "/members/" + seeker.value()), ownerStub).getStatus())
        .isEqualTo(204);
    assertProblem(
        call(delete(base + "/members/" + seeker.value()), ownerStub),
        404,
        "MATCHING_NOT_IN_TALENT_POOL");
  }

  @Test
  @DisplayName(
      "T-BC11-I05 the member row and the outbox row are one transaction: when the outbox insert fails the member row is not there either")
  void talentPoolMemberAndOutboxAreAtomic() {
    givenCandidate();
    Runnable cleanup = failOutboxInsert("CandidateAddedToTalentPool", employer.value().toString());
    try {
      try {
        commands.send(new AddCandidateToTalentPool(ownerActor(owner), seeker));
      } catch (RuntimeException expectedOrNot) {
        // the bus may throw or answer a failure; only the committed state is asserted
      }
    } finally {
      cleanup.run();
    }

    assertThat(
            count(
                "SELECT count(*) FROM matching.talent_pool_member WHERE employer_id = ?",
                employer.value()))
        .isZero();
    assertThat(outboxCount("CandidateAddedToTalentPool", employer.value().toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-I02 AC-BC11-26 the qualification requirement round-trips through PUT and GET (education code, years, skills); a retired skill code is 400 MATCHING_INACTIVE_SKILL_CODE; the job summaries list the job")
  void qualificationAndSummaries() throws Exception {
    givenCandidate();
    String url = API + "/job-postings/" + job.value() + "/qualification-requirement";

    MockHttpServletResponse put =
        call(
            json(
                put(url),
                "{\"minEducationLevel\":\"BACHELOR\",\"minYearsExperience\":5,\"mandatorySkillCodes\":[\"S1\",\"S2\"]}"),
            ownerStub);

    assertThat(put.getStatus()).as(put.getContentAsString()).isEqualTo(200);
    JsonNode got = body(call(get(url), ownerStub));
    assertThat(got.path("minEducationLevel").asText()).isEqualTo("BACHELOR");
    assertThat(got.path("minYearsExperience").asInt()).isEqualTo(5);
    assertThat(got.path("mandatorySkillCodes")).hasSize(2);
    assertProblem(
        call(
            json(put(url), "{\"minYearsExperience\":5,\"mandatorySkillCodes\":[\"S9\"]}"),
            ownerStub),
        400,
        "MATCHING_INACTIVE_SKILL_CODE");
    assertThat(
            count(
                "SELECT count(*) FROM matching.jqr_mandatory_skill WHERE job_posting_id = ? AND skill_code = 'S9'",
                job.value()))
        .isZero();

    JsonNode summaries = body(call(get(API + "/employers/me/job-match-summaries"), ownerStub));
    assertThat(summaries).hasSize(1);
    assertThat(summaries.get(0).path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(summaries.get(0).path("recommendable").asBoolean()).isTrue();
  }
}
