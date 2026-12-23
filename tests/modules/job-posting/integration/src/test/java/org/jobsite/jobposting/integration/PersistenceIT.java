package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.query.FlaggedCodeView;
import org.jobsite.jobposting.application.query.GetJobPostingQuery;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader;
import org.jobsite.jobposting.integration.support.Form;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slices S1, S4, S5, S8 — JDBC persistence of the aggregate (P3-JDBC). */
class PersistenceIT extends JobPostingIntegrationTest {

  private static final String TAXONOMY_HANDLER = "job-posting.TaxonomyUpdatedSubscriber";

  @Test
  @DisplayName(
      "T-BC07-I02 AC-BC07-01 save + load with skills, languages, history and flags: every field comes back equal (JobPostingView and GetJobPosting), education_level_rank stored, retired code flags persisted")
  void roundTrip() {
    Emp e = newEmployer();
    Form f = form();
    JobPostingId id = createActive(e, f);
    assertSuccess(commands.send(new PauseJobPostingCommand(e.actor(), id)));

    JobPostingView v = reader.findById(id).orElseThrow();
    assertThat(v.jobPostingId()).isEqualTo(id);
    assertThat(v.status()).isEqualTo("PAUSED");
    assertThat(v.sourceType()).isEqualTo("EMPLOYER");
    assertThat(v.employerId()).isEqualTo(e.employerId());
    assertThat(v.title()).isEqualTo(f.title);
    assertThat(v.titleLanguage()).isEqualTo("EN");
    assertThat(v.summary()).isEqualTo(f.summary);
    assertThat(v.occupationCode()).isEqualTo(FakeUpstreamTaxonomyReader.DEVELOPER);
    assertThat(v.requiredSkills())
        .extracting(RequiredSkillView::skillCode, RequiredSkillView::importance)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(FakeUpstreamTaxonomyReader.JAVA, "REQUIRED"),
            org.assertj.core.groups.Tuple.tuple(FakeUpstreamTaxonomyReader.SQL, "PREFERRED"));
    assertThat(v.languageRequirements())
        .extracting(LanguageRequirementView::language, LanguageRequirementView::levelCode)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple("AR", "NATIVE"),
            org.assertj.core.groups.Tuple.tuple("EN", "FLUENT"));
    assertThat(v.contractType()).isEqualTo("FULL_TIME");
    assertThat(v.educationLevel()).isEqualTo(FakeUpstreamTaxonomyReader.BACHELOR);
    assertThat(v.experienceMin()).isEqualTo(1);
    assertThat(v.experienceMax()).isEqualTo(4);
    assertThat(v.workArrangement()).isEqualTo("PHYSICAL");
    assertThat(v.governorate()).isEqualTo(FakeUpstreamTaxonomyReader.RAMALLAH);
    assertThat(v.locality()).isEqualTo(FakeUpstreamTaxonomyReader.AL_BIREH);
    assertThat(v.genderRequirement()).isEqualTo("ANY");
    assertThat(v.headcount()).isEqualTo(3);
    assertThat(v.salaryMin()).isEqualByComparingTo("3500");
    assertThat(v.salaryMax()).isEqualByComparingTo("5500");
    assertThat(v.salaryCurrency()).isEqualTo("ILS");
    assertThat(v.deadline()).isEqualTo(f.deadline);
    assertThat(v.autoClose()).isTrue();
    assertThat(v.visibility()).isEqualTo("PUBLIC");
    assertThat(v.externalLink().toString()).isEqualTo("https://careers.example.test/jobs/1");
    assertThat(v.publishedAt()).isNotNull();
    assertThat(((Number) postingColumn(id, "education_level_rank")).intValue()).isEqualTo(4);
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting_status_history WHERE job_posting_id = ?",
                id.value()))
        .isEqualTo(3);

    var envelope =
        envelopes.envelope(
            new TaxonomyUpdated(
                new TaxonomyVersion(900_001),
                List.of(
                    new TaxonomyChange(
                        TaxonomyItemType.SKILL,
                        FakeUpstreamTaxonomyReader.SQL,
                        ChangeType.RETIRED))));
    deliver(new org.jobsite.buildingblocks.application.ModuleId("taxonomy"), envelope);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope, TAXONOMY_HANDLER)));
    flagWorker.runOnce();

    JobPostingDetailsView details =
        assertSuccess(queries.ask(new GetJobPostingQuery(e.actor(), id)));
    assertThat(details.flaggedCodes())
        .extracting(
            FlaggedCodeView::codeType, FlaggedCodeView::code, FlaggedCodeView::retiredInVersion)
        .contains(
            org.assertj.core.groups.Tuple.tuple("SKILL", FakeUpstreamTaxonomyReader.SQL, 900_001L));
    assertThat(reader.findById(id).orElseThrow().requiredSkills())
        .extracting(RequiredSkillView::skillCode)
        .contains(FakeUpstreamTaxonomyReader.SQL);
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting_flagged_code WHERE job_posting_id = ?",
                id.value()))
        .isGreaterThanOrEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC07-I04 INV-BC07-09 a second job_posting row with the same (partner_id, external_job_ref) fails on uq_job_posting_partner_ref; an employer row copy is not affected by the partial index")
  void partnerRefUnique() {
    PartnerId partner = new PartnerId(UUID.randomUUID());
    var envelope = imported(partner, "I04-1", canonical("I04-1"));
    deliver(PARTNER_INTEGRATION, envelope);
    await(Duration.ofSeconds(20)).until(() -> partnerPostingId(partner, "I04-1") != null);
    UUID source = partnerPostingId(partner, "I04-1");
    String copy =
        "INSERT INTO job_posting.job_posting SELECT (jsonb_populate_record(null::job_posting.job_posting,"
            + " to_jsonb(p) || jsonb_build_object('id', ?::text))).* FROM job_posting.job_posting p"
            + " WHERE p.id = ?";

    assertThatThrownBy(
            () -> jdbc.sql(copy).param(1, UUID.randomUUID().toString()).param(2, source).update())
        .hasMessageContaining("uq_job_posting_partner_ref");

    JobPostingId employerPosting = createDraft(newEmployer(), form());
    UUID employerCopy = UUID.randomUUID();
    try {
      assertThat(
              jdbc.sql(copy)
                  .param(1, employerCopy.toString())
                  .param(2, employerPosting.value())
                  .update())
          .isOne();
    } finally {
      // a copy without history, skills or languages must not stay for later tests
      jdbc.sql("DELETE FROM job_posting.job_posting WHERE id = :id")
          .param("id", employerCopy)
          .update();
    }
  }

  @Test
  @DisplayName(
      "T-BC07-I06 Q-BC07-P07 two concurrent edits with the same expected version: exactly one Success, the other JOB_POSTING_CONCURRENT_MODIFICATION; the version advanced by one")
  void concurrentEdits() throws Exception {
    Emp e = newEmployer();
    JobPostingId id = createActive(e);
    long version = assertSuccess(queries.ask(new GetJobPostingQuery(e.actor(), id))).version();
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    List<Future<Result<Void>>> futures = new ArrayList<>();
    try {
      for (String title : List.of("Edit A", "Edit B")) {
        Callable<Result<Void>> edit =
            () -> {
              start.await();
              return commands.send(
                  new EditJobPostingCommand(e.actor(), id, form().title(title).details(), version));
            };
        futures.add(pool.submit(edit));
      }
      start.countDown();
      List<Result<Void>> results = new ArrayList<>();
      for (Future<Result<Void>> f : futures) {
        results.add(f.get(60, TimeUnit.SECONDS));
      }

      assertThat(results.stream().filter(Result::isSuccess)).hasSize(1);
      Result<Void> loser = results.stream().filter(Result::isFailure).findFirst().orElseThrow();
      assertThat(loser.error().code()).isEqualTo("JOB_POSTING_CONCURRENT_MODIFICATION");
    } finally {
      pool.shutdownNow();
    }
    assertThat(assertSuccess(queries.ask(new GetJobPostingQuery(e.actor(), id))).version())
        .isEqualTo(version + 1);
    assertThat(outboxCount("JobUpdated", id)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC07-I07 AC-BC07-11 findExpiryDue returns only ACTIVE + autoClose postings whose deadline has passed (deadline < today), and the expiry query is served by ix_job_posting_expiry")
  void expiryDue() {
    Emp e = newEmployer();
    LocalDate d = today().plusDays(1);
    JobPostingId due = createActive(e, form().deadline(d, true));
    JobPostingId manual = createActive(e, form().deadline(d, false));
    JobPostingId paused = createActive(e, form().deadline(d, true));
    assertSuccess(commands.send(new PauseJobPostingCommand(e.actor(), paused)));
    JobPostingId draft = createDraft(e, form().deadline(d, true));
    JobPostingId later = createActive(e, form().deadline(d.plusDays(10), true));

    assertThat(repository.findExpiryDue(d, 100_000)).doesNotContain(due);
    List<JobPostingId> result = repository.findExpiryDue(d.plusDays(1), 100_000);
    assertThat(result).contains(due).doesNotContain(manual, paused, draft, later);
    assertThat(repository.findExpiryDue(d.plusDays(1), 1)).hasSize(1);

    jdbc.sql("ANALYZE job_posting.job_posting").update();
    List<String> plan =
        tx.execute(status -> {
          jdbc.sql("SET LOCAL enable_seqscan = off").update();
          return jdbc.sql(
                  "EXPLAIN SELECT id FROM job_posting.job_posting WHERE status = 'ACTIVE'"
                      + " AND auto_close = true AND deadline_date < DATE '2030-01-01'"
                      + " ORDER BY deadline_date LIMIT 100")
              .query(String.class)
              .list();
        });
    assertThat(String.join("\n", plan)).contains("ix_job_posting_expiry");
  }
}
