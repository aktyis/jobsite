package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.integration.support.JobSeekerProfileIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — concurrent registrations with the same email: the partial unique index decides, the
 * violation is mapped by constraint name to {@code _EMAIL_TAKEN} and the IAM account of the loser
 * is compensated (T-BC04-I03; AC-BC04-02; plan S1 step 5).
 */
class RegistrationConcurrencyIT extends JobSeekerProfileIntegrationTest {

  private long waitingOnSeekerTable() {
    return count(
        "SELECT count(*) FROM pg_locks WHERE NOT granted"
            + " AND relation = 'job_seeker_profile.job_seeker'::regclass");
  }

  private List<Result<JobSeekerId>> registerConcurrently(
      String email1, String mobile1, String email2, String mobile2) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try (Connection blocker = dataSource.getConnection()) {
      blocker.setAutoCommit(false);
      // Hold back every INSERT into job_seeker (reads stay possible) so both registrations pass the
      // existence check before either can insert; then release the lock.
      try (Statement st = blocker.createStatement()) {
        st.execute("LOCK TABLE job_seeker_profile.job_seeker IN EXCLUSIVE MODE");
      }
      Future<Result<JobSeekerId>> first = pool.submit(() -> register(email1, mobile1));
      Future<Result<JobSeekerId>> second = pool.submit(() -> register(email2, mobile2));
      try {
        await(Duration.ofSeconds(15)).until(() -> waitingOnSeekerTable() >= 2);
      } finally {
        blocker.rollback();
      }
      return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  @DisplayName(
      "T-BC04-I03 AC-BC04-02 two concurrent registrations with the same email: one succeeds, the other fails on uq_job_seeker_email → _EMAIL_TAKEN; its IAM account is deleted; one row")
  void sameEmail() throws Exception {
    String email = newEmail();
    List<UserAccountId> createdBefore = identityProvider.created();
    List<UserAccountId> deletedBefore = identityProvider.deleted();

    List<Result<JobSeekerId>> results =
        registerConcurrently(email, newMobile(), email, newMobile());

    assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
    Result<JobSeekerId> loser =
        results.stream().filter(Result::isFailure).findFirst().orElseThrow();
    assertThat(loser.error().code()).isEqualTo("JOB_SEEKER_PROFILE_EMAIL_TAKEN");
    assertThat(count("SELECT count(*) FROM job_seeker_profile.job_seeker WHERE email = ?", email))
        .isOne();
    JobSeekerId winner =
        results.stream().filter(Result::isSuccess).findFirst().orElseThrow().value();
    List<UserAccountId> newlyCreated = new ArrayList<>(identityProvider.created());
    newlyCreated.removeAll(createdBefore);
    List<UserAccountId> newlyDeleted = new ArrayList<>(identityProvider.deleted());
    newlyDeleted.removeAll(deletedBefore);
    assertThat(newlyCreated).as("both registrations provisioned an IAM account").hasSize(2);
    UserAccountId loserAccount =
        newlyCreated.stream()
            .filter(a -> !a.equals(new UserAccountId(winner.value())))
            .findFirst()
            .orElseThrow();
    assertThat(newlyDeleted)
        .as("exactly the loser's unactivated IAM account is compensated")
        .containsExactly(loserAccount);
  }

  @Test
  @DisplayName(
      "T-BC04-I03 AC-BC04-02 the same race on the mobile number → _MOBILE_TAKEN (constraint uq_job_seeker_mobile)")
  void sameMobile() throws Exception {
    String mobile = newMobile();

    List<Result<JobSeekerId>> results =
        registerConcurrently(newEmail(), mobile, newEmail(), mobile);

    assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
    assertThat(results.stream().filter(Result::isFailure).findFirst().orElseThrow().error().code())
        .isEqualTo("JOB_SEEKER_PROFILE_MOBILE_TAKEN");
    assertThat(count("SELECT count(*) FROM job_seeker_profile.job_seeker WHERE mobile = ?", mobile))
        .isOne();
  }
}
