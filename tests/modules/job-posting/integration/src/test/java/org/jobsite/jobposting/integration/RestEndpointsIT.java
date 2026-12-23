package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.RequestBuilder;

/** Package §12 REST endpoints with the real filter chain (stub security, Foundations §8.2). */
class RestEndpointsIT extends JobPostingIntegrationTest {

  private static final String BASE = "/api/v1/job-postings";

  private MockHttpServletResponse call(RequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  private static String path(JobPostingId id) {
    return BASE + "/" + id.value();
  }

  private static List<String> texts(JsonNode array, String field) {
    List<String> out = new ArrayList<>();
    array.forEach(n -> out.add(n.path(field).asText()));
    return out;
  }

  @Test
  @DisplayName(
      "AC-BC07-01 AC-BC07-02 POST /job-postings as OWNER -> 201 + Location, body {id, status DRAFT, version, sourceType EMPLOYER}; GET returns every field and ETag; a missing title -> 400 JOB_POSTING_VALIDATION_FAILED with errors[{field: title}]; without auth -> 401 COMMON_UNAUTHENTICATED; a non-member -> 403 JOB_POSTING_NOT_EMPLOYER_MEMBER")
  void createAndGet() throws Exception {
    Emp e = newEmployer();

    MockHttpServletResponse created =
        call(
            post(BASE)
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().json()));

    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    JsonNode c = body(created);
    String id = c.path("id").asText();
    assertThat(UUID.fromString(id)).isNotNull();
    assertThat(created.getHeader("Location")).endsWith(id);
    assertThat(c.path("status").asText()).isEqualTo("DRAFT");
    assertThat(c.path("sourceType").asText()).isEqualTo("EMPLOYER");

    MockHttpServletResponse fetched = call(get(BASE + "/" + id).header(STUB_HEADER, owner(e)));
    assertThat(fetched.getStatus()).as(fetched.getContentAsString()).isEqualTo(200);
    JsonNode g = body(fetched);
    assertThat(fetched.getHeader("ETag")).contains(g.path("version").asText());
    assertThat(g.path("title").asText()).isEqualTo(form().title);
    assertThat(g.path("governorate").asText()).isEqualTo(form().governorate);
    assertThat(g.path("deadline").asText()).isEqualTo(form().deadline.toString());
    assertThat(texts(g.path("requiredSkills"), "skillCode"))
        .containsExactlyInAnyOrder("S-JAVA", "S-SQL");
    assertThat(texts(g.path("languageRequirements"), "levelCode"))
        .containsExactlyInAnyOrder("NATIVE", "FLUENT");
    assertThat(g.path("salaryMin").decimalValue()).isEqualByComparingTo("3500");
    assertThat(g.path("flaggedCodes").isArray()).isTrue();

    MockHttpServletResponse invalid =
        call(
            post(BASE)
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().title(" ").json()));
    assertProblem(invalid, 400, "JOB_POSTING_VALIDATION_FAILED");
    assertThat(texts(body(invalid).path("errors"), "field")).contains("title");

    assertProblem(
        call(post(BASE).contentType(MediaType.APPLICATION_JSON).content(form().json())),
        401,
        "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(
            post(BASE)
                .header(
                    STUB_HEADER,
                    stubUser(
                        new org.jobsite.buildingblocks.sharedkernel.UserAccountId(
                            UUID.randomUUID()),
                        "EMPLOYER_OWNER",
                        false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().json())),
        403,
        "JOB_POSTING_NOT_EMPLOYER_MEMBER");
  }

  @Test
  @DisplayName(
      "T-BC07-I08 AC-BC07-03 AC-BC07-05 POST /{id}/publish: 200 for the owner (status ACTIVE); 403 JOB_POSTING_NOT_OWNER for another employer; 401 COMMON_UNAUTHENTICATED without auth; 422 JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT with violations[{field: employmentType}] for a stored draft without contract type; 409 JOB_POSTING_INVALID_TRANSITION when already ACTIVE")
  void publish() throws Exception {
    Emp e = newEmployer();
    Emp other = newEmployer();
    JobPostingId id = createDraft(e, form());

    assertProblem(call(post(path(id) + "/publish")), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(post(path(id) + "/publish").header(STUB_HEADER, owner(other))),
        403,
        "JOB_POSTING_NOT_OWNER");

    MockHttpServletResponse ok = call(post(path(id) + "/publish").header(STUB_HEADER, owner(e)));
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    assertThat(body(ok).path("status").asText()).isEqualTo("ACTIVE");
    assertThat(body(ok).path("publishedAt").asText()).isNotBlank();
    assertProblem(
        call(post(path(id) + "/publish").header(STUB_HEADER, owner(e))),
        409,
        "JOB_POSTING_INVALID_TRANSITION");

    // A draft whose stored data lost its contract type (only reachable by a crafted row: the form
    // validation is a superset of the compliance rules for employer postings).
    JobPostingId broken = createDraft(e, form());
    jdbc.sql("UPDATE job_posting.job_posting SET contract_type = NULL WHERE id = :id")
        .param("id", broken.value())
        .update();
    MockHttpServletResponse noncompliant =
        call(post(path(broken) + "/publish").header(STUB_HEADER, owner(e)));
    assertProblem(noncompliant, 422, "JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT");
    assertThat(texts(body(noncompliant).path("violations"), "field")).contains("employmentType");
    assertThat(status(broken)).isEqualTo("DRAFT");
    assertProblem(
        call(post(BASE + "/" + UUID.randomUUID() + "/publish").header(STUB_HEADER, owner(e))),
        404,
        "JOB_POSTING_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "AC-BC07-07 AC-BC07-10 Q-BC07-P07 PUT /{id}: If-Match with the current version -> 200 and a new ETag; stale If-Match -> 409 JOB_POSTING_CONCURRENT_MODIFICATION; no If-Match -> 400 JOB_POSTING_VALIDATION_FAILED; another employer -> 403 JOB_POSTING_NOT_OWNER")
  void edit() throws Exception {
    Emp e = newEmployer();
    Emp other = newEmployer();
    JobPostingId id = createActive(e);
    String etag = call(get(path(id)).header(STUB_HEADER, owner(e))).getHeader("ETag");
    assertThat(etag).isNotBlank();

    assertProblem(
        call(
            put(path(id))
                .header(STUB_HEADER, owner(other))
                .header("If-Match", etag)
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().title("Hijack").json())),
        403,
        "JOB_POSTING_NOT_OWNER");
    assertProblem(
        call(
            put(path(id))
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().title("No version").json())),
        400,
        "JOB_POSTING_VALIDATION_FAILED");

    MockHttpServletResponse ok =
        call(
            put(path(id))
                .header(STUB_HEADER, owner(e))
                .header("If-Match", etag)
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().title("Edited over REST").json()));
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    assertThat(body(ok).path("title").asText()).isEqualTo("Edited over REST");
    assertThat(ok.getHeader("ETag")).isNotEqualTo(etag);

    assertProblem(
        call(
            put(path(id))
                .header(STUB_HEADER, owner(e))
                .header("If-Match", etag)
                .contentType(MediaType.APPLICATION_JSON)
                .content(form().title("Stale").json())),
        409,
        "JOB_POSTING_CONCURRENT_MODIFICATION");
    assertThat(outboxCount("JobUpdated", id)).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC07-08 AC-BC07-09 PUT /{id}/visibility PRIVATE / TARGETED(audience) / PUBLIC -> 200; TARGETED without audience -> 400 JOB_POSTING_VALIDATION_FAILED; PUT /{id}/deadline with an earlier date -> 422 JOB_POSTING_DEADLINE_NOT_LATER, later -> 200")
  void visibilityAndDeadline() throws Exception {
    Emp e = newEmployer();
    JobPostingId id = createActive(e);

    for (String body :
        List.of(
            "{\"type\":\"PRIVATE\",\"audience\":null}",
            "{\"type\":\"TARGETED\",\"audience\":\"alumni\"}",
            "{\"type\":\"PUBLIC\",\"audience\":null}")) {
      MockHttpServletResponse r =
          call(
              put(path(id) + "/visibility")
                  .header(STUB_HEADER, owner(e))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body));
      assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
      assertThat(body(r).path("visibility").asText())
          .isEqualTo(objectMapper.readTree(body).path("type").asText());
    }
    assertProblem(
        call(
            put(path(id) + "/visibility")
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"TARGETED\",\"audience\":null}")),
        400,
        "JOB_POSTING_VALIDATION_FAILED");
    assertThat(outboxCount("JobUpdated", id)).isEqualTo(3);

    assertProblem(
        call(
            put(path(id) + "/deadline")
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDeadline\":\"" + form().deadline.minusDays(1) + "\"}")),
        422,
        "JOB_POSTING_DEADLINE_NOT_LATER");
    MockHttpServletResponse later =
        call(
            put(path(id) + "/deadline")
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDeadline\":\"" + form().deadline.plusDays(7) + "\"}"));
    assertThat(later.getStatus()).as(later.getContentAsString()).isEqualTo(200);
    assertThat(body(later).path("deadline").asText())
        .isEqualTo(form().deadline.plusDays(7).toString());
    assertThat(outboxCount("JobDeadlineExtended", id)).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC07-15 AC-BC07-17 POST /{id}/pause on a DRAFT -> 409 JOB_POSTING_INVALID_TRANSITION with a message; on a SUSPENDED posting resume, archive and PUT /deadline -> 409 JOB_POSTING_SUSPENDED_LOCKED; pause/resume/archive of an own ACTIVE posting -> 200")
  void transitions() throws Exception {
    Emp e = newEmployer();
    JobPostingId draft = createDraft(e, form());
    MockHttpServletResponse invalid =
        call(post(path(draft) + "/pause").header(STUB_HEADER, owner(e)));
    assertProblem(invalid, 409, "JOB_POSTING_INVALID_TRANSITION");
    JsonNode problem = body(invalid);
    assertThat(problem.path("detail").asText() + problem.path("title").asText()).isNotBlank();

    JobPostingId suspended = createActive(e);
    assertSuccess(
        moderation.suspend(
            suspended, new AdminId(UUID.randomUUID()), JobSuspensionReason.POLICY_VIOLATION, null));
    assertProblem(
        call(post(path(suspended) + "/resume").header(STUB_HEADER, owner(e))),
        409,
        "JOB_POSTING_SUSPENDED_LOCKED");
    assertProblem(
        call(post(path(suspended) + "/archive").header(STUB_HEADER, owner(e))),
        409,
        "JOB_POSTING_SUSPENDED_LOCKED");
    assertProblem(
        call(
            put(path(suspended) + "/deadline")
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDeadline\":\"" + form().deadline.plusDays(7) + "\"}")),
        409,
        "JOB_POSTING_SUSPENDED_LOCKED");

    JobPostingId active = createActive(e);
    for (String action : List.of("pause", "resume", "archive")) {
      MockHttpServletResponse r =
          call(post(path(active) + "/" + action).header(STUB_HEADER, owner(e)));
      assertThat(r.getStatus()).as(action + " " + r.getContentAsString()).isEqualTo(200);
    }
    assertThat(status(active)).isEqualTo("ARCHIVED");
  }

  @Test
  @DisplayName(
      "AC-BC07-05 INV-BC07-03 POST /{id}/resume on a PAUSED posting and POST /{id}/renew on an EXPIRED posting whose stored contract type is missing (crafted rows; loading a persisted row must not re-run form validation) -> 422 JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT with violations[{field: employmentType}]; the status does not change")
  void resumeAndRenewReCheckCompliance() throws Exception {
    Emp e = newEmployer();

    JobPostingId paused = createActive(e);
    assertThat(call(post(path(paused) + "/pause").header(STUB_HEADER, owner(e))).getStatus())
        .isEqualTo(200);
    jdbc.sql("UPDATE job_posting.job_posting SET contract_type = NULL WHERE id = :id")
        .param("id", paused.value())
        .update();
    MockHttpServletResponse resume =
        call(post(path(paused) + "/resume").header(STUB_HEADER, owner(e)));
    assertProblem(resume, 422, "JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT");
    assertThat(texts(body(resume).path("violations"), "field")).contains("employmentType");
    assertThat(status(paused)).isEqualTo("PAUSED");

    JobPostingId expired = createActive(e);
    jdbc.sql(
            "UPDATE job_posting.job_posting SET status = 'EXPIRED', contract_type = NULL WHERE id = :id")
        .param("id", expired.value())
        .update();
    MockHttpServletResponse renew =
        call(
            post(path(expired) + "/renew")
                .header(STUB_HEADER, owner(e))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDeadline\":\"" + today().plusDays(60) + "\",\"autoClose\":true}"));
    assertProblem(renew, 422, "JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT");
    assertThat(texts(body(renew).path("violations"), "field")).contains("employmentType");
    assertThat(status(expired)).isEqualTo("EXPIRED");
  }

  @Test
  @DisplayName(
      "AC-BC07-19 AC-BC07-25 P3-BC07-C28 GET /{id}/status-history: owner and ADMIN (MFA) -> 200 ordered entries; the moderator note is in the ADMIN response only; another employer -> 403; PUT, POST and DELETE on it -> 405 (no write endpoint)")
  void statusHistory() throws Exception {
    Emp e = newEmployer();
    Emp other = newEmployer();
    JobPostingId id = createActive(e);
    assertSuccess(
        moderation.suspend(
            id,
            new AdminId(UUID.randomUUID()),
            JobSuspensionReason.MISLEADING_OR_FRAUDULENT,
            "note for admins only"));

    MockHttpServletResponse own =
        call(get(path(id) + "/status-history").header(STUB_HEADER, owner(e)));
    assertThat(own.getStatus()).as(own.getContentAsString()).isEqualTo(200);
    assertThat(texts(body(own), "to")).containsExactly("DRAFT", "ACTIVE", "SUSPENDED");
    assertThat(texts(body(own), "reason")).contains("MISLEADING_OR_FRAUDULENT");
    assertThat(own.getContentAsString()).doesNotContain("note for admins only");
    assertThat(call(get(path(id)).header(STUB_HEADER, owner(e))).getContentAsString())
        .doesNotContain("note for admins only");

    MockHttpServletResponse adminView =
        call(get(path(id) + "/status-history").header(STUB_HEADER, admin()));
    assertThat(adminView.getStatus()).as(adminView.getContentAsString()).isEqualTo(200);
    assertThat(texts(body(adminView), "moderatorNote")).contains("note for admins only");

    assertProblem(
        call(get(path(id) + "/status-history").header(STUB_HEADER, owner(other))),
        403,
        "JOB_POSTING_NOT_OWNER");
    assertThat(call(put(path(id) + "/status-history").header(STUB_HEADER, owner(e))).getStatus())
        .isEqualTo(405);
    assertThat(call(post(path(id) + "/status-history").header(STUB_HEADER, owner(e))).getStatus())
        .isEqualTo(405);
    assertThat(call(delete(path(id) + "/status-history").header(STUB_HEADER, owner(e))).getStatus())
        .isEqualTo(405);
  }

  @Test
  @DisplayName(
      "AC-BC07-22 AC-BC07-26 Q-BC07-P16 GET /job-postings: the owner sees only own postings with status; ADMIN with MFA sees any employer's posting (status filter); ADMIN without MFA -> 403 COMMON_MFA_REQUIRED; a non-member -> 403 JOB_POSTING_NOT_EMPLOYER_MEMBER")
  void list() throws Exception {
    Emp a = newEmployer();
    Emp b = newEmployer();
    JobPostingId mine = createActive(a);
    JobPostingId draft = createDraft(a, form());
    JobPostingId theirs = createActive(b);

    MockHttpServletResponse own = call(get(BASE).param("size", "50").header(STUB_HEADER, owner(a)));
    assertThat(own.getStatus()).as(own.getContentAsString()).isEqualTo(200);
    assertThat(texts(body(own).path("items"), "id"))
        .containsExactlyInAnyOrder(mine.value().toString(), draft.value().toString());
    assertThat(body(own).path("totalItems").asLong()).isEqualTo(2);

    MockHttpServletResponse filtered =
        call(get(BASE).param("status", "DRAFT").header(STUB_HEADER, owner(a)));
    assertThat(texts(body(filtered).path("items"), "id")).containsExactly(draft.value().toString());

    MockHttpServletResponse adminList =
        call(get(BASE).param("status", "ACTIVE").param("size", "100").header(STUB_HEADER, admin()));
    assertThat(adminList.getStatus()).as(adminList.getContentAsString()).isEqualTo(200);
    assertThat(body(adminList).path("totalItems").asLong()).isGreaterThanOrEqualTo(2);
    MockHttpServletResponse adminGet = call(get(path(theirs)).header(STUB_HEADER, admin()));
    assertThat(adminGet.getStatus()).isEqualTo(200);

    assertProblem(
        call(
            get(BASE)
                .header(
                    STUB_HEADER,
                    stubUser(
                        new org.jobsite.buildingblocks.sharedkernel.UserAccountId(
                            UUID.randomUUID()),
                        "ADMIN",
                        false))),
        403,
        "COMMON_MFA_REQUIRED");
    assertProblem(
        call(
            get(BASE)
                .header(
                    STUB_HEADER,
                    stubUser(
                        new org.jobsite.buildingblocks.sharedkernel.UserAccountId(
                            UUID.randomUUID()),
                        "EMPLOYER_RECRUITER",
                        false))),
        403,
        "JOB_POSTING_NOT_EMPLOYER_MEMBER");
  }
}
