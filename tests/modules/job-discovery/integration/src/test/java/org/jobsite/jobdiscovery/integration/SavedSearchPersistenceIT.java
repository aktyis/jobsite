package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeeker;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeeker;
import org.jobsite.jobdiscovery.application.query.ListSavedSearches;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/** T-BC12-I03, T-BC12-I11 and the saved-search REST contract (package 12). */
class SavedSearchPersistenceIT extends JobDiscoveryIntegrationTest {

  private final JobSeekerId seeker = newSeeker();
  private static final String BODY =
      "{\"name\":\"%s\",\"criteria\":{\"governorates\":[\"PS-RBH\"],\"contractTypes\":[\"FULL_TIME\"]},"
          + "\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}";

  private SearchCriteria simple() {
    return new SearchCriteria(
        null,
        Set.of(new Location("PS-RBH", null)),
        null,
        Set.of(ContractType.FULL_TIME),
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private List<SavedSearchView> list(JobSeekerId owner) {
    return assertSuccess(queries.ask(new ListSavedSearches(owner)));
  }

  @Test
  @DisplayName(
      "package 11.1 / P3-JDBC: every criterion survives the jsonb round trip (versioned mapper) and is"
          + " stored as {\"schema\":1,...}")
  void criteriaRoundTrip() {
    SearchCriteria all =
        new SearchCriteria(
            "accountant",
            Set.of(new Location("PS-RBH", "RBH-CITY"), new Location("PS-NBS", null)),
            new SalaryRange(
                new BigDecimal("1000"),
                new BigDecimal("2000"),
                java.util.Currency.getInstance("USD")),
            Set.of(ContractType.FULL_TIME, ContractType.PART_TIME),
            PostedWithin.LAST_7_DAYS,
            LocalDate.of(2027, 2, 1),
            Set.of(new SkillCode("S1"), new SkillCode("S2")),
            new EducationLevel("BACHELOR", 3),
            Set.of(new TrainingProgramCode("TP1")),
            new ExperienceRange(2, 5),
            Set.of("IT"));

    assertSuccess(
        commands.send(new SaveSearch(seeker, "Everything", all, true, AlertDelivery.DIGEST)));

    SavedSearchView v = list(seeker).get(0);
    SearchCriteria c = v.criteria();
    assertThat(c.keywords()).isEqualTo("accountant");
    assertThat(c.locations()).isEqualTo(all.locations());
    assertThat(c.salaryRange().min()).isEqualByComparingTo("1000");
    assertThat(c.salaryRange().max()).isEqualByComparingTo("2000");
    assertThat(c.salaryRange().currency().getCurrencyCode()).isEqualTo("USD");
    assertThat(c.contractTypes()).isEqualTo(all.contractTypes());
    assertThat(c.postedWithin()).isEqualTo(PostedWithin.LAST_7_DAYS);
    assertThat(c.deadlineBefore()).isEqualTo(LocalDate.of(2027, 2, 1));
    assertThat(c.skills()).isEqualTo(all.skills());
    assertThat(c.educationLevel()).isEqualTo(new EducationLevel("BACHELOR", 3));
    assertThat(c.trainings()).isEqualTo(all.trainings());
    assertThat(c.experienceRange()).isEqualTo(new ExperienceRange(2, 5));
    assertThat(c.sectors()).isEqualTo(all.sectors());
    assertThat(v.alertDelivery()).isEqualTo(AlertDelivery.DIGEST);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE (criteria->>'schema')::int = 1"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC12-I03 / T-BC12-A13: a duplicate normalized name for the same owner hits the unique key and"
          + " maps to SAVED_SEARCH_NAME_TAKEN, also when two saves race")
  void duplicateNameIsRejectedByTheDatabase() throws Exception {
    assertSuccess(
        commands.send(
            new SaveSearch(seeker, "Accounting", simple(), true, AlertDelivery.IMMEDIATE)));

    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO job_discovery.saved_search (id, owner_id, name, name_normalized,"
                        + " criteria, alert_enabled, alert_delivery, created_at, updated_at,"
                        + " version) VALUES (?, ?, 'x', 'accounting', '{}'::jsonb, true,"
                        + " 'IMMEDIATE', now(), now(), 0)")
                .param(1, UUID.randomUUID())
                .param(2, seeker.value())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);

    JobSeekerId racer = newSeeker();
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      CountDownLatch start = new CountDownLatch(1);
      List<Future<Result<SavedSearchId>>> results = new java.util.ArrayList<>();
      for (int i = 0; i < 2; i++) {
        results.add(
            pool.submit(() -> {
              start.await();
              return commands.send(
                  new SaveSearch(racer, "Race", simple(), true, AlertDelivery.IMMEDIATE));
            }));
      }
      start.countDown();
      long ok = 0;
      long taken = 0;
      for (Future<Result<SavedSearchId>> f : results) {
        Result<SavedSearchId> r = f.get();
        if (r.isSuccess()) {
          ok++;
        } else if (r.error().code().equals("JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN")) {
          taken++;
        }
      }
      assertThat(ok).isEqualTo(1);
      assertThat(taken).isEqualTo(1);
    } finally {
      pool.shutdownNow();
    }
    assertThat(list(racer)).hasSize(1);
  }

  @Test
  @DisplayName(
      "package 12 / AC-BC12-26 / AC-BC12-29: POST 201, GET, PUT with If-Match (plain version number), DELETE"
          + " 204; 400 / 403 / 404 / 409 with their codes")
  void restCrud() throws Exception {
    String stub = seekerStub(seeker);
    MockHttpServletResponse created =
        call(
            post(API + "/saved-searches")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY.formatted("Mine")),
            stub);
    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    JsonNode saved = body(created);
    String id = saved.path("id").asText();
    long version = saved.path("version").asLong();
    assertThat(saved.path("name").asText()).isEqualTo("Mine");
    assertThat(saved.path("alertEnabled").asBoolean()).isTrue();
    assertThat(saved.path("alertDelivery").asText()).isEqualTo("IMMEDIATE");
    assertThat(saved.path("alertsSuspended").asBoolean()).isFalse();
    assertThat(outboxCount("SearchSaved", seeker.toString())).isEqualTo(1);

    assertProblem(
        call(
            post(API + "/saved-searches")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY.formatted(" mine ")),
            stub),
        409,
        "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN");
    assertProblem(
        call(
            post(API + "/saved-searches")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"E\",\"criteria\":{},\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}"),
            stub),
        400,
        "JOB_DISCOVERY_EMPTY_CRITERIA");
    assertProblem(
        call(
            post(API + "/saved-searches")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"U\",\"criteria\":{\"skills\":[\"NOPE\"]},\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}"),
            stub),
        400,
        "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE");
    assertThat(body(call(get(API + "/saved-searches"), stub))).hasSize(1);

    String url = API + "/saved-searches/" + id;
    MockHttpServletResponse updated =
        call(
            put(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", String.valueOf(version))
                .content(BODY.formatted("Renamed")),
            stub);
    assertThat(updated.getStatus()).as(updated.getContentAsString()).isEqualTo(200);
    assertThat(body(updated).path("name").asText()).isEqualTo("Renamed");
    assertThat(body(updated).path("version").asLong()).isEqualTo(version + 1);
    assertProblem(
        call(
            put(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", String.valueOf(version))
                .content(BODY.formatted("Stale")),
            stub),
        409,
        "JOB_DISCOVERY_CONCURRENT_MODIFICATION");
    assertProblem(
        call(
            put(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", String.valueOf(version + 1))
                .content(BODY.formatted("Hijack")),
            seekerStub(newSeeker())),
        403,
        "JOB_DISCOVERY_NOT_OWNER");
    String missing = API + "/saved-searches/" + UUID.randomUUID();
    assertProblem(
        call(
            put(missing)
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", "0")
                .content(BODY.formatted("X")),
            stub),
        404,
        "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND");
    assertProblem(call(delete(missing), stub), 404, "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND");
    assertProblem(call(delete(url), seekerStub(newSeeker())), 403, "JOB_DISCOVERY_NOT_OWNER");

    assertThat(call(delete(url), stub).getStatus()).isEqualTo(204);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ?",
                seeker.value()))
        .isZero();
    await(Duration.ofSeconds(20))
        .untilAsserted(
            () -> assertThat(osCount("saved_search_queries", "{\"match_all\":{}}")).isZero());
  }

  @Test
  @DisplayName(
      "package 11.2: after commit the percolator document (id = saved search id) carries savedSearchId,"
          + " ownerId, alertEnabled and alertsSuspended")
  void percolatorDocumentIsWrittenAfterCommit() throws Exception {
    SavedSearchId id =
        assertSuccess(
            commands.send(new SaveSearch(seeker, "Perc", simple(), true, AlertDelivery.IMMEDIATE)));

    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          JsonNode doc = osDocument("saved_search_queries", id.value().toString());
          assertThat(doc.path("savedSearchId").asText()).isEqualTo(id.value().toString());
          assertThat(doc.path("ownerId").asText()).isEqualTo(seeker.value().toString());
          assertThat(doc.path("alertEnabled").asBoolean()).isTrue();
          assertThat(doc.path("alertsSuspended").asBoolean()).isFalse();
          assertThat(doc.has("query")).isTrue();
        });
  }

  @Test
  @DisplayName(
      "T-BC12-I11: suspending a seeker with 3 saved searches updates the state row and the 3 rows in one"
          + " transaction, then the 3 percolator documents after commit; resuming reverts both")
  void suspendAndResume() throws Exception {
    List<SavedSearchId> ids = new java.util.ArrayList<>();
    for (int i = 0; i < 3; i++) {
      ids.add(
          assertSuccess(
              commands.send(
                  new SaveSearch(seeker, "S" + i, simple(), true, AlertDelivery.IMMEDIATE))));
    }

    assertThat(assertSuccess(commands.send(new SuspendAlertsForSeeker(seeker, clock.instant()))))
        .isEqualTo(3);

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.seeker_alert_state WHERE job_seeker_id = ? AND suspended",
                seeker.value()))
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ? AND alerts_suspended",
                seeker.value()))
        .isEqualTo(3);
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          for (SavedSearchId id : ids) {
            assertThat(
                    osDocument("saved_search_queries", id.value().toString())
                        .path("alertsSuspended")
                        .asBoolean())
                .isTrue();
          }
        });

    assertThat(
            assertSuccess(
                commands.send(new ResumeAlertsForSeeker(seeker, clock.instant().plusSeconds(60)))))
        .isEqualTo(3);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ? AND alerts_suspended",
                seeker.value()))
        .isZero();
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          for (SavedSearchId id : ids) {
            assertThat(
                    osDocument("saved_search_queries", id.value().toString())
                        .path("alertsSuspended")
                        .asBoolean())
                .isFalse();
          }
        });
  }
}
