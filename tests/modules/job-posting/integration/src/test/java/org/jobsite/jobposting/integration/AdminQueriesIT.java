package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.GroupCountView;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S7 — admin read side on PostgreSQL (I10, XR-17, G-XQ-10, Q-BC07-P18). */
class AdminQueriesIT extends JobPostingIntegrationTest {

  /** A window no other test publishes in. */
  private static final Instant FROM = Instant.parse("2001-03-01T00:00:00Z");

  @Test
  @DisplayName(
      "T-BC07-I10 AC-BC07-31 countPublished on 1 000 rows: 999 in [from, to) split evenly over GAZA, HEBRON, RAMALLAH -> 333 each (count desc, then key); REGION -> WEST_BANK 666, GAZA 333; the published-window query is served by ix_job_posting_status_published")
  void countPublishedOnThousandRows() {
    Emp e = newEmployer();
    JobPostingId source = createActive(e);
    jdbc.sql(
            "INSERT INTO job_posting.job_posting SELECT (jsonb_populate_record(null::job_posting.job_posting,"
                + " to_jsonb(p) || jsonb_build_object("
                + " 'id', gen_random_uuid()::text,"
                + " 'published_at', to_jsonb(timestamptz '2001-03-01 00:00:00+00' + g * interval '1 minute'),"
                + " 'location_governorate', CASE g % 3 WHEN 0 THEN 'GAZA' WHEN 1 THEN 'RAMALLAH' ELSE 'HEBRON' END,"
                + " 'location_locality', NULL))).*"
                + " FROM job_posting.job_posting p, generate_series(1, 1000) g WHERE p.id = :src")
        .param("src", source.value())
        .update();
    try {
      Instant to = FROM.plus(Duration.ofMinutes(1000));

      List<GroupCountView> byGovernorate =
          assertSuccess(adminReader.countPublished("GOVERNORATE", FROM, to));
      assertThat(byGovernorate)
          .containsExactly(
              new GroupCountView(FakeUpstreamTaxonomyReader.GAZA, 333),
              new GroupCountView(FakeUpstreamTaxonomyReader.HEBRON, 333),
              new GroupCountView(FakeUpstreamTaxonomyReader.RAMALLAH, 333));
      assertThat(assertSuccess(adminReader.countPublished("REGION", FROM, to)))
          .containsExactly(new GroupCountView("WEST_BANK", 666), new GroupCountView("GAZA", 333));
      assertThat(assertSuccess(adminReader.countPublished("POSTING_SOURCE", FROM, to)))
          .containsExactly(new GroupCountView("EMPLOYER", 999));
      assertThat(assertSuccess(adminReader.countPublished("CONTRACT_TYPE", FROM, to)))
          .containsExactly(new GroupCountView("FULL_TIME", 999));
      assertThat(
              assertSuccess(
                  adminReader.countPublished(
                      "OCCUPATION", FROM, FROM.plus(Duration.ofMinutes(11)))))
          .containsExactly(new GroupCountView(FakeUpstreamTaxonomyReader.DEVELOPER, 10));

      jdbc.sql("ANALYZE job_posting.job_posting").update();
      List<String> plan =
          tx.execute(status -> {
            jdbc.sql("SET LOCAL enable_seqscan = off").update();
            return jdbc.sql(
                    "EXPLAIN SELECT location_governorate, count(*) FROM job_posting.job_posting"
                        + " WHERE status IN ('ACTIVE', 'PAUSED', 'EXPIRED', 'ARCHIVED', 'SUSPENDED')"
                        + " AND published_at >= timestamptz '2001-03-01 00:00:00+00'"
                        + " AND published_at < timestamptz '2001-03-01 16:40:00+00'"
                        + " GROUP BY location_governorate")
                .query(String.class)
                .list();
          });
      assertThat(String.join("\n", plan)).contains("ix_job_posting_status_published");
    } finally {
      // the copies carry no history, skill or language rows: do not leave them for other tests
      jdbc.sql(
              "DELETE FROM job_posting.job_posting WHERE published_at >= timestamptz '2001-03-01 00:00:00+00' AND published_at < timestamptz '2001-03-02 00:00:00+00'")
          .update();
    }
  }

  @Test
  @DisplayName(
      "T-BC07-A23 AC-BC07-22 JobPostingAdminReader.list on PostgreSQL: status filter and paging (page, size, totalItems)")
  void adminList() {
    Emp e = newEmployer();
    JobPostingId a = createActive(e);
    JobPostingId b = createActive(e);
    moderation.suspend(
        a,
        new org.jobsite.buildingblocks.sharedkernel.AdminId(java.util.UUID.randomUUID()),
        org.jobsite.jobposting.contracts.events.JobSuspensionReason.POLICY_VIOLATION,
        null);

    Page<JobPostingAdminSummary> page = adminReader.list(Set.of("SUSPENDED"), 0, 100);

    assertThat(page.items())
        .extracting(JobPostingAdminSummary::jobPostingId)
        .contains(a)
        .doesNotContain(b);
    assertThat(page.items()).allSatisfy(s -> assertThat(s.status()).isEqualTo("SUSPENDED"));
    assertThat(page.size()).isEqualTo(100);
    assertThat(page.totalItems()).isGreaterThanOrEqualTo(1);
    Page<JobPostingAdminSummary> one = adminReader.list(Set.of("SUSPENDED"), 0, 1);
    assertThat(one.items()).hasSize(1);
    assertThat(one.totalItems()).isEqualTo(page.totalItems());
  }
}
