package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.security.ActorAuthentication;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.contracts.api.RecommendedJobView;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The facades of {@code contracts.api} on the real infrastructure: T-BC11-A36 (mapping), A37, A47
 * (200 / 201 ids), A48 (INV-BC11-32: only MATCHING_POLICY_OWNER, changedBy = caller).
 */
class FacadeIT extends MatchingIntegrationTest {

  @Autowired RankedResultsReader reader;
  @Autowired MatchingPolicyAdminApi adminApi;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  private static AdminId policyOwnerAdmin() {
    return new AdminId(TestActors.ADMIN_ACCOUNT.value());
  }

  private static Map<String, BigDecimal> weights(String skills, String experience) {
    Map<String, BigDecimal> m = new HashMap<>();
    m.put("SKILLS", new BigDecimal(skills));
    m.put("EXPERIENCE", new BigDecimal(experience));
    m.put("EDUCATION", new BigDecimal("0.15"));
    m.put("LOCATION", new BigDecimal("0.10"));
    m.put("SALARY", new BigDecimal("0.10"));
    m.put("TRAINING", new BigDecimal("0.05"));
    return m;
  }

  private void act(org.jobsite.buildingblocks.sharedkernel.Actor actor) {
    SecurityContextHolder.getContext().setAuthentication(new ActorAuthentication(actor));
  }

  @Test
  @DisplayName(
      "T-BC11-A36 RankedResultsReader maps the internal ranking to RecommendedJobView (percentage, band, reason type, top criteria in the criterion vocabulary) and matchPercentages answers the seeker's known jobs only")
  void rankedResultsReaderMapping() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();

    List<RecommendedJobView> jobs = reader.recommendedJobs(seeker, 10);
    Map<JobPostingId, Integer> percentages =
        reader.matchPercentages(seeker, List.of(job, newJob()));

    assertThat(jobs).hasSize(1);
    assertThat(jobs.get(0).jobPostingId()).isEqualTo(job);
    assertThat(jobs.get(0).matchPercentage()).isEqualTo(100);
    assertThat(jobs.get(0).overallFit()).isEqualTo("STRONG");
    assertThat(jobs.get(0).reasonType()).isEqualTo("CONTENT_BASED");
    assertThat(jobs.get(0).topCriteria()).contains("EXPERIENCE");
    assertThat(percentages).containsOnlyKeys(job).containsEntry(job, 100);
    assertThat(reader.recommendedJobs(newSeeker(), 10)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A47 G-XQ-31 matchPercentages accepts 200 ids and rejects 201 with IllegalArgumentException")
  void matchPercentagesBound() {
    JobSeekerId seeker = newSeeker();
    List<JobPostingId> ids = new ArrayList<>();
    for (int i = 0; i < 201; i++) {
      ids.add(newJob());
    }

    assertThat(reader.matchPercentages(seeker, ids.subList(0, 200))).isEmpty();
    assertThatThrownBy(() -> reader.matchPercentages(seeker, ids))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName(
      "T-BC11-A37 AC-BC11-46 a MATCHING_POLICY_OWNER adjusts through the facade: the answer is the new version, activePolicy and history show it with the author, and #18 is in the outbox; the seed values are restored by the test afterwards")
  void adminApiAsPolicyOwner() {
    act(TestActors.matchingPolicyOwner(true));
    MatchingPolicyView before = adminApi.activePolicy();
    long outboxBefore = outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM);

    markPolicyChanged();
    Result<Integer> r =
        adminApi.adjust(weights("0.30", "0.30"), 70, "it facade", policyOwnerAdmin());

    assertThat(r.isSuccess()).as(r.isSuccess() ? "" : r.error().code()).isTrue();
    assertThat(r.value()).isEqualTo(before.version() + 1);
    MatchingPolicyView active = adminApi.activePolicy();
    assertThat(active.version()).isEqualTo(before.version() + 1);
    assertThat(active.status()).isEqualTo("ACTIVE");
    assertThat(active.threshold()).isEqualTo(70);
    assertThat(active.reason()).isEqualTo("it facade");
    assertThat(active.changedBy()).isEqualTo(policyOwnerAdmin());
    assertThat(adminApi.history().get(0).version())
        .as("newest first")
        .isEqualTo(before.version() + 1);
    assertThat(outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM))
        .isEqualTo(outboxBefore + 1);
  }

  @Test
  @DisplayName(
      "T-BC11-A48 AC-BC11-46 INV-BC11-32 an actor without MATCHING_POLICY_OWNER, and a caller whose changedBy is another admin, get COMMON_FORBIDDEN: the policy is unchanged and no #18 is written")
  void adminApiRejectsOthers() {
    MatchingPolicyView before = adminApi.activePolicy();
    long outboxBefore = outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM);

    act(
        TestActors.employerOwner(
            new org.jobsite.buildingblocks.sharedkernel.UserAccountId(newId())));
    Result<Integer> notOwner =
        adminApi.adjust(weights("0.30", "0.30"), 70, "it", policyOwnerAdmin());
    Result<Integer> notOwnerRollback = adminApi.rollBack(1, "it", policyOwnerAdmin());
    act(TestActors.matchingPolicyOwner(true));
    Result<Integer> impersonated =
        adminApi.adjust(weights("0.30", "0.30"), 70, "it", new AdminId(newId()));

    for (Result<Integer> r : List.of(notOwner, notOwnerRollback, impersonated)) {
      assertThat(r.isSuccess()).isFalse();
      assertThat(r.error().code()).isEqualTo("COMMON_FORBIDDEN");
      assertThat(r.error().kind()).isEqualTo(ErrorKind.FORBIDDEN);
    }
    assertThat(adminApi.activePolicy().version()).isEqualTo(before.version());
    assertThat(outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM))
        .isEqualTo(outboxBefore);
  }

  private void assertFailure(Result<Integer> r, String code, ErrorKind kind) {
    assertThat(r.isSuccess()).as("%s", code).isFalse();
    assertThat(r.error().code()).isEqualTo(code);
    assertThat(r.error().kind()).isEqualTo(kind);
  }

  @Test
  @DisplayName(
      "T-BC11-A37 AC-BC11-46 through the facade as MATCHING_POLICY_OWNER: an unknown weight key AGE, five weights, a sum of 0.9999 -> MATCHING_INVALID_WEIGHTS (VALIDATION); threshold 101 -> MATCHING_INVALID_THRESHOLD; a blank reason -> MATCHING_REASON_REQUIRED; each leaves the policy unchanged and writes no #18")
  void adminApiAdjustFailures() {
    act(TestActors.matchingPolicyOwner(true));
    MatchingPolicyView before = adminApi.activePolicy();
    long outboxBefore = outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM);
    Map<String, BigDecimal> withAge = weights("0.30", "0.30");
    withAge.remove("TRAINING");
    withAge.put("AGE", new BigDecimal("0.05"));
    Map<String, BigDecimal> five = weights("0.35", "0.30");
    five.remove("TRAINING");
    Map<String, BigDecimal> short9999 = weights("0.30", "0.2999");

    assertFailure(
        adminApi.adjust(withAge, 70, "it", policyOwnerAdmin()),
        "MATCHING_INVALID_WEIGHTS",
        ErrorKind.VALIDATION);
    assertFailure(
        adminApi.adjust(five, 70, "it", policyOwnerAdmin()),
        "MATCHING_INVALID_WEIGHTS",
        ErrorKind.VALIDATION);
    assertFailure(
        adminApi.adjust(short9999, 70, "it", policyOwnerAdmin()),
        "MATCHING_INVALID_WEIGHTS",
        ErrorKind.VALIDATION);
    assertFailure(
        adminApi.adjust(weights("0.30", "0.30"), 101, "it", policyOwnerAdmin()),
        "MATCHING_INVALID_THRESHOLD",
        ErrorKind.VALIDATION);
    assertFailure(
        adminApi.adjust(weights("0.30", "0.30"), 70, "  ", policyOwnerAdmin()),
        "MATCHING_REASON_REQUIRED",
        ErrorKind.VALIDATION);

    assertThat(adminApi.activePolicy().version()).isEqualTo(before.version());
    assertThat(outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM))
        .isEqualTo(outboxBefore);
  }

  @Test
  @DisplayName(
      "T-BC11-A37 AC-BC11-46 rollBack through the facade: to an unknown version -> MATCHING_POLICY_VERSION_NOT_FOUND (NOT_FOUND); to the active version -> MATCHING_ROLLBACK_TARGET_ACTIVE (CONFLICT); to an earlier version -> the number of the new active version, whose threshold is the earlier one's; the seed values are restored by the test afterwards")
  void adminApiRollBack() {
    act(TestActors.matchingPolicyOwner(true));
    markPolicyChanged();
    MatchingPolicyView seed = adminApi.activePolicy();
    Result<Integer> adjusted =
        adminApi.adjust(weights("0.30", "0.30"), 70, "it facade", policyOwnerAdmin());
    assertThat(adjusted.isSuccess()).isTrue();
    long outboxAfterAdjust = outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM);

    assertFailure(
        adminApi.rollBack(seed.version() + 1000, "it", policyOwnerAdmin()),
        "MATCHING_POLICY_VERSION_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        adminApi.rollBack(adjusted.value(), "it", policyOwnerAdmin()),
        "MATCHING_ROLLBACK_TARGET_ACTIVE",
        ErrorKind.CONFLICT);
    assertThat(outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM))
        .as("the failed roll-backs wrote no #18")
        .isEqualTo(outboxAfterAdjust);

    Result<Integer> rolledBack = adminApi.rollBack(seed.version(), "it back", policyOwnerAdmin());

    assertThat(rolledBack.isSuccess())
        .as(rolledBack.isSuccess() ? "" : rolledBack.error().code())
        .isTrue();
    assertThat(rolledBack.value()).isGreaterThan(adjusted.value());
    MatchingPolicyView active = adminApi.activePolicy();
    assertThat(active.version()).isEqualTo(rolledBack.value());
    assertThat(active.threshold()).isEqualTo(seed.threshold());
    assertThat(outboxCount("MatchingWeightsChanged", MatchingWeightsChanged.PLATFORM))
        .isEqualTo(outboxAfterAdjust + 1);
  }
}
