package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.CompleteOnboardingLevelCommand;
import org.jobsite.jobseekerprofile.application.command.EditProfileSectionCommand;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.integration.support.ItSections;
import org.jobsite.jobseekerprofile.integration.support.JobSeekerProfileIntegrationTest;
import org.jobsite.jobseekerprofile.integration.support.StubTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — the §14.1 worked slice on PostgreSQL: {@code job_seeker} and the outbox rows #2 and #4
 * commit or roll back together (K-41), and concurrent edits of one seeker never lose an update
 * (optimistic lock on {@code version}) (T-BC04-I04, I08; AC-BC04-10).
 */
class OutboxTransactionIT extends JobSeekerProfileIntegrationTest {

  private JobSeekerId level2Ready() {
    JobSeekerId id = givenActiveSeeker();
    givenSection(id, ProfileSection.EDUCATION, ItSections.education("Birzeit University"));
    givenSection(id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.JAVA));
    givenSection(id, ProfileSection.ADDRESSES, ItSections.addresses("RAMALLAH"));
    return id;
  }

  private int onboardingLevel(JobSeekerId id) {
    return jdbc.sql("SELECT onboarding_level FROM job_seeker_profile.job_seeker WHERE id = :id")
        .param("id", id.value())
        .query(Integer.class)
        .single();
  }

  private long version(JobSeekerId id) {
    return jdbc.sql("SELECT version FROM job_seeker_profile.job_seeker WHERE id = :id")
        .param("id", id.value())
        .query(Long.class)
        .single();
  }

  @Test
  @DisplayName(
      "T-BC04-I04 AC-BC04-10 CompleteOnboardingLevel(LEVEL_2) commits job_seeker.onboarding_level = 2 with exactly the outbox rows OnboardingLevelCompleted and ProfileUpdated(ONBOARDING_LEVEL), keyed by the seeker, same correlation")
  void commitsTogether() {
    JobSeekerId id = level2Ready();
    int before = outbox(id).size();

    assertSuccess(commandBus.send(new CompleteOnboardingLevelCommand(id, OnboardingLevel.LEVEL_2)));

    assertThat(onboardingLevel(id)).isEqualTo(2);
    List<Map<String, Object>> rows = outbox(id).subList(before, outbox(id).size());
    assertThat(rows)
        .extracting(r -> r.get("event_type"))
        .containsExactly("OnboardingLevelCompleted", "ProfileUpdated");
    assertThat(rows)
        .allSatisfy(r -> {
          assertThat(r.get("aggregate_type")).isEqualTo("JobSeeker");
          assertThat(r.get("aggregate_id")).isEqualTo(id.value().toString());
        });
    assertThat(rows.get(0).get("correlation_id")).isEqualTo(rows.get(1).get("correlation_id"));
    assertThat((String) rows.get(0).get("payload")).contains("\"level\": 2");
    assertThat((String) rows.get(1).get("payload")).contains("ONBOARDING_LEVEL");
  }

  @Test
  @DisplayName(
      "T-BC04-I04 K-41 a forced failure of the outbox insert rolls back the level change: onboarding_level stays 1 and no outbox row exists; afterwards the same command succeeds")
  void rollsBackTogether() throws Exception {
    JobSeekerId id = level2Ready();
    int before = outbox(id).size();

    try (AutoCloseable trigger = failingOutbox("i04_fail")) {
      Result<?> outcome;
      try {
        outcome = commandBus.send(new CompleteOnboardingLevelCommand(id, OnboardingLevel.LEVEL_2));
      } catch (RuntimeException expected) {
        outcome = null;
      }
      assertThat(outcome == null || outcome.isFailure())
          .as("must not succeed while the outbox insert fails: %s", outcome)
          .isTrue();
    }

    assertThat(onboardingLevel(id)).isEqualTo(1);
    assertThat(outbox(id)).hasSize(before);
    assertSuccess(commandBus.send(new CompleteOnboardingLevelCommand(id, OnboardingLevel.LEVEL_2)));
    assertThat(onboardingLevel(id)).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC04-I08 two concurrent edits of the same seeker (different sections) both read version v and both queue behind a row lock: the loser hits the optimistic lock and the handler retries, so both succeed, both sections are persisted, version = v + 2 and 2 new ProfileUpdated rows (no lost update)")
  void optimisticLock() throws Exception {
    JobSeekerId id = givenActiveSeeker();
    long v = version(id);
    int updatesBefore = outbox(id, "ProfileUpdated").size();
    List<Result<Void>> results = new ArrayList<>();
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try (Connection blocker = dataSource.getConnection()) {
      blocker.setAutoCommit(false);
      // Row lock: both handlers can load the seeker (plain SELECT) but block on their UPDATE ...
      // WHERE version = v until the blocker rolls back; then one wins and the other must notice.
      try (PreparedStatement st =
          blocker.prepareStatement(
              "SELECT 1 FROM job_seeker_profile.job_seeker WHERE id = ? FOR UPDATE")) {
        st.setObject(1, id.value());
        st.executeQuery().close();
      }
      Future<Result<Void>> education =
          pool.submit(() ->
              commandBus.send(
                  new EditProfileSectionCommand(
                      id, ProfileSection.EDUCATION, ItSections.education("An-Najah"))));
      Future<Result<Void>> skills =
          pool.submit(() ->
              commandBus.send(
                  new EditProfileSectionCommand(
                      id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.SQL))));
      try {
        // Both UPDATEs must be queued behind the row lock (first on the transaction id, second on
        // the tuple) so that both handlers really read version v before either can write.
        await(Duration.ofSeconds(15))
            .until(() ->
                count(
                        "SELECT count(*) FROM pg_locks"
                            + " WHERE NOT granted AND locktype IN ('transactionid', 'tuple')")
                    >= 2);
      } finally {
        blocker.rollback();
      }
      results.add(education.get(30, TimeUnit.SECONDS));
      results.add(skills.get(30, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }

    assertSuccess(results.get(0));
    assertSuccess(results.get(1));
    MyProfileDto p = assertSuccess(queryBus.ask(new GetMyProfileQuery(id)));
    assertThat(p.education()).extracting(e -> e.institution()).containsExactly("An-Najah");
    assertThat(p.skills()).extracting(s -> s.skillCode()).containsExactly(StubTaxonomyReader.SQL);
    assertThat(version(id)).isEqualTo(v + 2);
    assertThat(outbox(id, "ProfileUpdated")).hasSize(updatesBefore + 2);
  }
}
